"""Build the offline snapshot from the public Exiles Wiki.

Run python3 tools/import-wiki-items.py from the repository root. It caches
responses in a temporary directory by default. Pass --cache DIR to reuse an
existing snapshot of the public responses. The script never executes site JS.
Review the resulting items.json and update the resource digest separately.
"""
import argparse
import json
import re
from pathlib import Path
import tempfile
import time
import subprocess

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--cache", type=Path)
parser.add_argument("--output", type=Path, default=Path("src/main/resources/assets/exiles_plus/data/items.json"))
args = parser.parse_args()
temporary = tempfile.TemporaryDirectory() if args.cache is None else None
cache = args.cache or Path(temporary.name)
origin = "https://minebounds.com"


def fetch(path, filename, optional=False):
    target = cache / filename
    if not target.exists():
        target.parent.mkdir(parents=True, exist_ok=True)
        result = subprocess.run(
            ["curl", "--fail", "--silent", "--show-error", "--connect-timeout", "5",
             "--max-time", "20", "--user-agent", "ExilesPlus-WikiSnapshot/1.0", origin + path],
            check=False, capture_output=True, timeout=25)
        if optional and result.returncode == 22 and result.stderr.rstrip().endswith(b"404"):
            print(f"Unavailable topic {path}")
            return ""
        result.check_returncode()
        body = result.stdout.decode("utf-8")
        if not body.strip():
            raise ValueError(f"Empty wiki response for {path}")
        target.write_text(body, encoding="utf-8")
        time.sleep(0.25)
    return target.read_text(encoding="utf-8")


html = fetch("/wiki/items", "items")
for path in re.findall(r'href="(/_nuxt/[A-Za-z0-9_-]+\.js)"', html):
    bundle = fetch(path, Path(path).name)
    if "advanced_spellslinger" in bundle and "basic_thread" in bundle:
        break
else:
    raise ValueError("Could not identify the wiki index")
index_date = re.search(r'const \w+="(\d{4}-\d{2}-\d{2})"', bundle)[1]

items = json.loads(re.search(r"U=JSON.parse\(`(.*?)`\)", bundle)[1])
mobs = json.loads(re.search(r"JSON.parse\('(.*?)'\)", bundle)[1])
names = {k: v["n"] for k, v in {**items, **mobs}.items()}
bosses = dict(re.findall(r'"?([\w#-]+)"?:\{n:"([^"]+)",s:"Boss"', bundle))
names.update(bosses)
subtitles = dict(re.findall(r'"?([\w#-]+)"?:\{n:"[^"]+",s:"([^"]+)",[ip]:\d+[,}]', bundle))
npcs = dict(re.findall(r'\b(\w+):\{n:"([^"]+)",(?:s:"[^"]+",)?p:\d+[,}]', bundle))
indexed_names = dict(re.findall(r'\b(\w+):\{n:"([^"]+)",s:"[^"]+",i:\d+,(?:r:\d+,)?g:', bundle))
mines = dict(re.findall(r'\b(\w+):\{n:"([^"]+)",s:"[^"]+",[ip]:[0-9e]+,g:\["(?:Mine |PvP Mine|Delve|Elder|Special Mine|Shimmer Mine)', bundle))
letters = {name: key.upper() for key, name in mines.items() if len(key) == 1}
assert len(letters) == 26
# Keep only referenced topics. The wiki sidebar supplies guide titles, while
# the search index supplies entity names. Fragments use their page's title.
guides = dict(re.findall(r'<a href="(/wiki/[^"]+)"[^>]*>([^<]+)</a>', html))
guides.update(re.findall(r'<a href="(/wiki/[^"]+)" class="wiki-menu-single"[^>]*>'
                         r'<span[^>]*></span><span[^>]*>([^<]+)</span>', html))
entries = []


def link_name(path):
    page = path.split("#", 1)[0]
    slug = page.rsplit("/", 1)[-1]
    if path.startswith("/wiki/items/"):
        name = items.get(slug, {}).get("n")
    elif path.startswith("/wiki/mobs/"):
        name = mobs.get(slug, {}).get("n")
    elif path.startswith("/wiki/npcs/"):
        name = npcs.get(slug)
    elif path.startswith(("/wiki/pets/", "/wiki/enchants/")):
        name = indexed_names.get(slug)
    else:
        name = bosses.get(path.removeprefix("/wiki/")) or guides.get(page)
    return name or re.sub(r"[-_]+", " ", slug).title()


def spans(text):
    """Retain exact wording and route, resolving empty labels from the index."""
    result = []
    start = 0
    for match in re.finditer(r"\[([^]]*)\]\(([^)]*)\)", text):
        if match.start() > start:
            result.append(dict(text=text[start:match.start()], path=""))
        label, path = match.groups()
        # The store is outside the wiki.
        if path == "/shop":
            path = ""
        if path and not re.fullmatch(r"/wiki/[a-z0-9_-]+(?:/[a-z0-9_-]+)*(?:#[a-z0-9_-]+)?", path):
            raise ValueError(f"Unexpected wiki link: {path}")
        result.append(dict(text=label or link_name(path), path=path))
        start = match.end()
    if start < len(text):
        result.append(dict(text=text[start:], path=""))
    return result


def plain(parts):
    return "".join(part["text"] for part in parts)


def npc_recipe(source):
    """Parse only complete, timed NPC builds with linked ingredients."""
    ingredient = r"[1-9]\d* \[[^\]]*\]\(/wiki/items/[a-z0-9_-]+\)"
    duration = r"(?:[1-9]\d* hours?(?: and [1-9]\d* minutes?)?|[1-9]\d* minutes?)"
    match = re.match(
        rf"\[[^\]]*\]\((/wiki/npcs/[a-z0-9_-]+)\) (?:builds|crafts) it in ({duration}) from "
        rf"({ingredient}(?:, {ingredient})*(?:,? and {ingredient})?)\.", source)
    if not match:
        return None
    npc, time_needed, materials = match.groups()
    parts = re.findall(r"(\d+) \[[^\]]*\]\(/wiki/items/([a-z0-9_-]+)\)", materials)
    if any(key not in items for _, key in parts):
        return None
    ingredients = [dict(name=items[key]["n"], quantity=int(count)) for count, key in parts]
    return dict(quantity=1, ingredients=ingredients, station=link_name(npc) + " · " + time_needed, fee="")


def facts(tip, category):
    # The tooltip contains hard wraps for the website's fixed pixel width. Keep
    # stat rows separate and merge prose fragments before filtering redundant lore.
    lines = []
    for line in tip.splitlines()[1:]:
        if line.startswith(("Run /craft", "→ Right-click a Runed Crafting Table")):
            continue
        for part in re.split(r" (?=Collector:|Rogue Banker:)", line):
            if part:
                lines.append(part)
    static = re.compile(r"^(?:Req\.|Collector:|Rogue Banker:|Special:|Ammo:|Tags:|Ability |Incubation |Use \d|Duration:|Type:|Multiplier:|Cards:|Bonus:|Set:|MB\d|consumed |[Uu]ntradeable|unsellable|Helmet |Boosters |☠|[A-Za-z]+ (?:Armor|Pierce Rating)$)")
    numeric = re.compile(r"^(?:[+\d∞][\d.,+x%-]*s? [A-Z]|\+\d+%? [a-z]+ (?:XP|gain))")
    rows = []
    for line in lines:
        start = static.match(line) or numeric.match(line) or line.startswith("→")
        previous = rows[-1] if rows else ""
        continuation = not static.match(previous) and not numeric.match(previous)
        if line[0].islower() and previous.startswith(("consumed ", "+")):
            continuation = True
        if previous and not start and continuation and not previous.endswith((".", "!", "?", ":")):
            rows[-1] += " " + line
        else:
            rows.append(line)
    result = []
    for row in rows:
        if row.startswith(("A material used in crafting.", "0 Charges", "0 Shards", "Rarity:")):
            continue
        if category.endswith("Weapon") and not (static.match(row) or numeric.match(row) or row.startswith("→")):
            continue
        if category in ("Trading Card", "Trader's Goods", "Material", "Healing", "Objective", "Pet") and not re.search(r"\d|^[☠→]|^consumed|^compounding|^unsellable|^Ability |^[Uu]ntradeable", row):
            continue
        if category == "Trading Card" and not row.startswith(("Cards:", "Bonus:", "MB", "Set:", "Rogue Banker:", "→")):
            continue
        if category == "Booster" and not static.match(row) and not row.startswith("→"):
            continue
        if category == "Healing" and row.startswith(("Consume this", "You can't eat")):
            continue
        result.append(row.replace("A- Z mines", "A–Z mines"))
    return result

def summary(slug, category, description, item):
    if category == "Trading Card":
        return "Open for trading cards." if slug.startswith("trading_pack_") else "Store in the Trading Cards binder via /profile."
    if category == "Outfit":
        return "Cosmetic equipment. Switch via /cosmetics."
    if category == "Plating":
        return "Armor reinforcement for one plating slot."
    if category == "Weave":
        return "One weave per tag on each piece of armor."
    if category == "Booster":
        return "Activate by drinking."
    if category == "Trader's Goods":
        if slug.startswith("relic_"):
            return "Exchange with Silas for a random reward."
        if slug == "delve_treasure":
            return "Exchange with the Smiling Merchant for a random reward."
        value = re.search(r"from ([\d,]+ to [\d,]+) gems", description)
        if value:
            return "Value per find: " + value[1] + " Gems. Sell to the Collector."
    if category == "Healing":
        healing = re.match(r"Heals ([\d.]+) health at once", description)
        if healing:
            return "Restores " + healing[1] + " health. Food cooldown: 8s."
    if category == "Material":
        if slug.startswith("raw_") and "Runed Campfire" in description:
            return "Cook with a Runed Campfire or Pocket Flame."
        if slug.endswith("_wing"):
            return "Extends brew duration."
        if item.get("makes"):
            return "Crafting material"
    if category == "Pet" and slug.startswith("pet_egg_"):
        return "Hatch in a Pet Incubator with a Pet Pod."
    if category.endswith("Weapon"):
        if description.startswith("A plain melee weapon"):
            return "Swing time: 2s. Reach: 3 blocks."
        if description.startswith("A plain ranged weapon"):
            return "Draw time: 2s." if "draw" in description else "Load time: 2.5s."
        return description
    if slug.startswith("fruit_"):
        effect = item["tip"]["text"].splitlines()[1].removeprefix("Grants ")
        if "peach" in slug:
            return effect
        return effect + " Reusing the same fruit refreshes its timer."
    if category == "Buff":
        lines = facts(item["tip"]["text"], category)
        if lines[0].startswith("Lasts "):
            duration = lines[0].split(",")[0]
            effect = next(line for line in lines[1:] if "Vulnerable" not in line)
            return effect + " · " + duration + "."
        return lines[0]
    return description

for slug, meta in items.items():
    if not re.fullmatch(r"[a-z0-9_-]+", slug):
        raise ValueError(f"Invalid slug {slug}")
    item = json.loads(fetch("/api/wiki/items/" + slug, "pages/" + slug))
    assert item["name"] == meta["n"]
    rarity, category = meta["s"].split(" · ")
    does = spans(item.get("does", ""))
    acquisition = spans(item.get("get", ""))
    other_sources = []
    treasure = []
    recipes = []
    for shop in item.get("shops", []):
        fee = f'{shop["price"]:,} {shop["currency"]}'
        cost = f'{shop["shop"]} · {shop["amount"]} for {fee}'
        if needs := shop.get("needs"):
            cost += " + " + needs
            ingredients = []
            for part in needs.split(", "):
                count, name = part.split(" ", 1)
                ingredients.append(dict(name=name, quantity=int(count)))
            recipes.append(dict(quantity=shop["amount"], ingredients=ingredients,
                                station=shop["shop"], fee=fee))
        other_sources.append(dict(text=cost, path="/wiki/npcs/" + shop["npc"]))
    for key in ("bosses", "drops"):
        for enemy, odds, *_ in item.get(key, []):
            route = "/wiki/" if key == "bosses" else "/wiki/mobs/"
            other_sources.append(dict(text=f'{names[enemy]} · {odds}', path=route + enemy))
    for key, *tier in item.get("treasure", []):
        treasure.append(dict(id=key, tier=tier[0] if tier else ""))
    for mob in item.get("trapped", []):
        other_sources.append(dict(text="Trap " + names[mob], path="/wiki/mobs/" + mob))
    sources = [part["text"] for part in other_sources]
    sources.extend(" · ".join(filter(None, (names[part["id"]], part["tier"]))) for part in treasure)
    if acquisition:
        source = plain(acquisition)
        if slug.startswith("setone-"):
            source = "Card Pack · Treasure or Battle Pass"
            if rarity == "Rare":
                source += " · Guaranteed in a Rare Card Pack"
        sources.append(source)
    if recipe := item.get("recipe"):
        ingredients = [dict(name=names[k], quantity=n) for k, n in recipe["from"]]
        recipes.append(dict(quantity=recipe["makes"], ingredients=ingredients, station="Runed Crafting Table", fee=""))
    if build := npc_recipe(item.get("get", "")):
        recipes.append(build)
    description = plain(does)
    if slug == "chicken" or sources and sources[0].startswith("Cook Raw "):
        ingredient = names["raw_" + slug]
        assert slug == "chicken" or sources[0].startswith("Cook " + ingredient + " at a Runed Campfire")
        recipes.append(dict(quantity=1, ingredients=[dict(name=ingredient,quantity=1)], station="Runed Campfire or Pocket Flame", fee=""))
    if slug.startswith("shimmer_crystal_"):
        color = slug.split("_")[-1]
        if color in ["red", "blue", "yellow"]:
            locations = [mines[color + "_shimmer_mine"]]
        else:
            locations = []
    elif item.get("get") and "/wiki/enigma-mine" in item["get"]:
        locations = ["Enigma Mine"]
    elif item.get("get") and "/wiki/millennium-mine" in item["get"]:
        locations = ["Millennium Mine"]
    elif item.get("get") and "/wiki/delve" in item["get"] and "Every block" in item["get"]:
        locations = [mines["delve_level_" + str(level)] for level in range(1,8)]
    else:
        locations = []
    description = summary(slug, category, description, item)
    if slug == "magma_heart":
        description = "Collector material"
    if not does and slug.endswith("_thread"):
        description = item["tip"]["text"].split("\nRun /craft", 1)[0].split("\n", 1)[1].replace("\n", " ")
    if slug.startswith("bomb_"):
        description = description.replace(" See mine bombs.", "")
    details = facts(item["tip"]["text"], category)
    if slug.startswith("fruit_") or category == "Buff" and description == details[0]:
        details = details[1:]
    entries.append(dict(id=slug, name=item["name"], category=category, rarity=rarity,
        description=description, sources=sources, mines=locations, recipes=recipes,
        facts=details, uses=[names[k] for k in item.get("makes", [])],
        does=does, get=acquisition, treasure=treasure, otherSources=other_sources,
        family=item.get("family", "")))

# Cross-check the charged ingredients and fee against the two shop tables.
by_id = {x["id"]: x for x in entries}
verified = set()
for page in ("hunting", "utility-locker"):
    for row in re.findall(r"(?s)<tr.*?</tr>", fetch("/wiki/" + page, page)):
        keys = re.findall(r'href="/wiki/items/([^"]+)"', row)
        if len(keys) < 2 or "gems" not in row:
            continue
        counts = re.findall(r'(\d+)\s*<a href="/wiki/items/', row)
        assert len(counts) == len(keys) - 1
        materials = [dict(name=names[k], quantity=int(n)) for k, n in zip(keys[1:], counts)]
        fee = re.search(r"([\d,]+) gems", row)[1] + " Gems"
        recipe = by_id[keys[0]]["recipes"][0]
        assert recipe["fee"] == fee and recipe["ingredients"] == materials
        verified.add(keys[0])
assert verified == {entry["id"] for entry in entries for recipe in entry["recipes"] if recipe["fee"]}
for entry in entries:
    for recipe in entry["recipes"]:
        for ingredient in recipe["ingredients"]:
            material = next(x for x in entries if x["name"] == ingredient["name"])
            if entry["name"] not in material["uses"]:
                material["uses"].append(entry["name"])
for slug, name, low, high, places in re.findall(r'\b(\w+):\{n:"([^"]+)",i:\d+,price:\[(\d+),(\d+)\],m:(\[[^]]+\])', bundle):
    entries.append(dict(id=slug, name=name, category="Mine Block", rarity="",
        description=f"{low}–{high} Gems per block", sources=[], recipes=[], facts=[], uses=[],
        mines=[mines[k] for k in json.loads(places)]))
assert len(entries) == len(items) + 41
for entry in entries:
    for part in entry.get("does", []) + entry.get("get", []) + entry.get("otherSources", []):
        if part["path"].startswith("/wiki/items/"):
            assert part["path"].split("/")[-1].split("#")[0] in by_id, part
    assert all(part["id"] in by_id for part in entry.get("treasure", []))
assert len({entry["id"] for entry in entries}) == len(entries)
assert all(entry["sources"] or entry["recipes"] or entry["mines"] for entry in entries)
topics = {}
topic_subtitles = {}
for entry in entries:
    for part in entry.get("does", []) + entry.get("get", []) + entry.get("otherSources", []):
        path = part["path"]
        if not path or path.startswith("/wiki/items/"):
            continue
        topics[path] = part["text"] if path.startswith("/wiki/regions/") else link_name(path)
        slug = path.rsplit("/", 1)[-1]
        if path.startswith("/wiki/mobs/"):
            topic_subtitles[path] = mobs[slug]["s"]
        elif (path.startswith(("/wiki/npcs/", "/wiki/enchants/", "/wiki/pets/", "/wiki/regions/"))
              or path.removeprefix("/wiki/") in bosses) and slug in subtitles:
            topic_subtitles[path] = subtitles[slug]


def topic_facts(path, page):
    facts = []
    if path.startswith("/wiki/npcs/"):
        for location in page.get("at") or []:
            region = location.get("region", "")
            position = location.get("at") or []
            if len(position) == 3 and all(type(coord) is int for coord in position):
                coords = ", ".join(map(str, position))
                facts.append(f"{region} · {coords}" if region else coords)
            elif region:
                facts.append(region)
    else:
        facts.extend(page.get("regions") or [])
        if page.get("level") is not None:
            facts.append(f'Level {page["level"]}')
        if page.get("health") is not None:
            facts.append(f'{page["health"]} Health')
        if page.get("xp") is not None:
            facts.append(f'{page["xp"]:,} XP')
        if page.get("temper"):
            facts.append(page["temper"])
    return facts


# Only fetch entities directly referenced by the item index. Keep just the
# overview and selected facts, without following links to additional pages.
topic_details = {}
for path in sorted(topics):
    if not re.fullmatch(r"/wiki/(?:npcs|mobs)/[a-z0-9_-]+", path):
        continue
    raw = fetch("/api" + path, path.removeprefix("/wiki/"), optional=True)
    if not raw:
        continue
    page = json.loads(raw)
    assert page["name"] == topics[path]
    intro = spans(page.get("text") or "")
    for part in intro:
        target = part["path"]
        if target and not target.startswith("/wiki/items/"):
            topics.setdefault(target, link_name(target))
    topic_details[path] = dict(intro=intro, facts=topic_facts(path, page))
print(len(entries), sum(len(x["recipes"]) for x in entries))
with args.output.open("w", encoding="utf-8") as out:
    out.write('{"wiki":"https://minebounds.com/wiki/items","indexDate":"' + index_date + '","sources":["/api/wiki/items/{slug}","/api/wiki/npcs/{slug}","/api/wiki/mobs/{slug}","/wiki/mines#all-blocks","/wiki/hunting","/wiki/utility-locker","/wiki/crafting"],"letters":')
    out.write(json.dumps(letters, ensure_ascii=False))
    out.write(',"topics":')
    out.write(json.dumps(topics, ensure_ascii=False, sort_keys=True))
    out.write(',"topicSubtitles":')
    out.write(json.dumps(topic_subtitles, ensure_ascii=False, sort_keys=True))
    out.write(',"topicDetails":')
    out.write(json.dumps(topic_details, ensure_ascii=False, sort_keys=True, separators=(",", ":")))
    out.write(',\n"entries":[\n')
    out.write(',\n'.join(json.dumps(x,ensure_ascii=False,separators=(',',':')) for x in entries))
    out.write('\n]}\n')
