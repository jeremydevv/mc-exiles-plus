package dev.jeremydevv.exilesplus.items;

import com.google.gson.Gson;
import dev.jeremydevv.exilesplus.mines.MineEvent;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Offline Exiles Wiki snapshot. The index at https://minebounds.com/wiki/items
 * supplies names and categories. Each /api/wiki/items/{slug} supplies effects,
 * tooltip lines, acquisition and recipes. Block prices and mine membership come
 * from /wiki/mines#all-blocks. The client never requests pages during search.
 */
public final class ItemCatalog {
    private static final String WIKI = "https://minebounds.com/wiki/";
    private static final Pattern SLUG = Pattern.compile("[a-z0-9_-]+");
    private static final Pattern PUNCTUATION = Pattern.compile("[^a-z0-9]+");
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");

    /** Plain text has an empty path. Links are restricted to relative wiki pages. */
    public record Span(String text, String path) {
        private static final Pattern WIKI_PATH = Pattern.compile("/wiki/[a-z0-9_-]+(?:/[a-z0-9_-]+)*(?:#[a-z0-9_-]+)?");

        public Span {
            if (!path.isEmpty() && !WIKI_PATH.matcher(path).matches()) {
                throw new IllegalArgumentException("Invalid wiki link");
            }
        }
    }

    public record Treasure(String id, String tier) { }

    public record Ingredient(String name, int quantity) { }

    public record Recipe(int quantity, List<Ingredient> ingredients, String station, String fee) {
        public Recipe {
            ingredients = List.copyOf(ingredients);
        }
    }

    public record Entry(String id, String name, String category, String rarity, String description,
                        List<String> sources, List<String> mines, List<Recipe> recipes,
                        List<String> facts, List<String> uses, List<Span> does, List<Span> get,
                        List<Treasure> treasure, List<Span> otherSources, String family) {
        public Entry(String id, String name, String category, String rarity, String description,
                     List<String> sources, List<String> mines, List<Recipe> recipes,
                     List<String> facts, List<String> uses) {
            this(id, name, category, rarity, description, sources, mines, recipes, facts, uses,
                    List.of(), List.of(), List.of(), sources.stream().map(text -> new Span(text, "")).toList(), "");
        }

        public Entry {
            if (!SLUG.matcher(id).matches()) throw new IllegalArgumentException("Invalid item slug");
            sources = List.copyOf(sources);
            mines = List.copyOf(mines);
            recipes = List.copyOf(recipes);
            facts = List.copyOf(facts);
            uses = List.copyOf(uses);
            does = does == null ? List.of() : List.copyOf(does);
            get = get == null ? List.of() : List.copyOf(get);
            treasure = treasure == null ? List.of() : List.copyOf(treasure);
            otherSources = otherSources == null ? sources.stream().map(text -> new Span(text, "")).toList()
                    : List.copyOf(otherSources);
            family = Objects.requireNonNullElse(family, "");
        }

        public String wikiUrl() {
            return category.equals("Mine Block") ? WIKI + "mines#all-blocks" : WIKI + "items/" + id;
        }

        /** The wiki uses sprite indices. Custom items use representative vanilla icons. */
        public String minecraftId() {
            if (category.equals("Mine Block")) return id.equals("cobalt") ? "lapis_block" : id;
            if (id.startsWith("bomb_")) return "tnt";
            if (id.startsWith("fruit_")) return id.contains("golden") ? "golden_apple" : "apple";
            if (id.startsWith("raw_")) return switch (id) {
                case "raw_cod", "raw_salmon", "raw_chicken", "raw_pufferfish", "raw_tropical_fish" -> id.substring(4);
                case "raw_nectar" -> "honey_bottle";
                default -> "beef";
            };
            if (id.endsWith("_potion")) return "potion";
            if (id.endsWith("_thread")) return "string";
            if (id.contains("shimmer_crystal")) return "amethyst_shard";
            if (id.endsWith("_egg") || id.startsWith("pet_egg_")) return "egg";
            return switch (id) {
                case "iron_sword", "glass_bottle", "tropical_fish", "pufferfish", "charcoal", "flint",
                     "blaze_rod", "breeze_rod", "arrow" -> id;
                case "chicken", "cod", "salmon" -> "cooked_" + id;
                case "runed_crafting_table" -> "crafting_table";
                case "backpack" -> "bundle";
                case "depth_marker" -> "lodestone";
                case "pocket_flame" -> "flint_and_steel";
                case "snap_trap", "pit_fall", "drop_cage" -> "iron_bars";
                case "fish_pot" -> "barrel";
                case "bug_net", "hanging_net" -> "cobweb";
                default -> switch (category) {
                    case "Melee Weapon" -> id.contains("hatchet") ? "iron_axe" : "iron_sword";
                    case "Ranged Weapon" -> id.contains("crossbow") ? "crossbow" : "bow";
                    case "Magic Weapon" -> "blaze_rod";
                    case "Ammunition" -> id.endsWith("_ash") ? "gunpowder" : "arrow";
                    case "Outfit" -> "leather_" + id.substring(id.lastIndexOf('_') + 1);
                    case "Plating" -> "iron_chestplate";
                    case "Weave" -> "string";
                    case "Healing" -> id.endsWith("_brew") ? "potion" : "cooked_beef";
                    case "Buff" -> "potion";
                    case "Booster" -> "experience_bottle";
                    case "Trader's Goods" -> "gold_nugget";
                    case "Market Goods" -> "emerald";
                    case "Trading Card", "Single Use" -> "paper";
                    case "Objective" -> "map";
                    case "Utility" -> "compass";
                    case "Pet" -> "bone";
                    case "Material" -> materialIcon(id);
                    default -> "iron_ingot";
                };
            };
        }
    }

    private static String materialIcon(String id) {
        if (id.endsWith("_steel") || id.endsWith("_metal")) return "iron_ingot";
        if (id.endsWith("_string") || id.endsWith("_silk")) return "string";
        if (id.endsWith("_bone") || id.endsWith("_bones")) return "bone";
        if (id.endsWith("_fur") || id.endsWith("_hide") || id.endsWith("_pelt")) return "leather";
        if (id.endsWith("_wing") || id.endsWith("_feather")) return "feather";
        if (id.endsWith("_branch") || id.endsWith("_wood")) return "stick";
        if (id.endsWith("_scraps")) return "iron_nugget";
        if (id.endsWith("_shard")) return "amethyst_shard";
        if (id.endsWith("_reagent")) return "blaze_powder";
        if (id.endsWith("_jelly")) return "slime_ball";
        return "prismarine_shard";
    }

    private record TopicDetails(List<Span> intro, List<String> facts) {
        private TopicDetails {
            intro = List.copyOf(intro);
            facts = List.copyOf(facts);
        }
    }

    private record Snapshot(Map<String, String> letters, Map<String, String> topics,
                            Map<String, String> topicSubtitles, Map<String, TopicDetails> topicDetails,
                            List<Entry> entries) { }

    private static final Snapshot DATA = load();
    private static final Map<String, Entry> BY_ID = new HashMap<>();
    private static final Map<String, Entry> BY_NAME = new HashMap<>();
    private static final Map<String, List<Treasure>> REWARDS = new HashMap<>();
    private static final Map<String, String> SEARCH = new HashMap<>();

    static {
        for (Entry entry : DATA.entries()) {
            BY_ID.put(entry.id(), entry);
            for (var treasure : entry.treasure()) {
                REWARDS.computeIfAbsent(treasure.id(), id -> new ArrayList<>())
                        .add(new Treasure(entry.id(), treasure.tier()));
            }
            BY_NAME.putIfAbsent(normalize(entry.name()), entry);
            String terms = entry.name() + " " + entry.id() + " " + entry.category() + " " + entry.rarity();
            SEARCH.put(entry.id(), normalize(terms));
        }
        REWARDS.replaceAll((id, rewards) -> List.copyOf(rewards));
    }

    private ItemCatalog() { }

    private static Snapshot load() {
        var stream = Objects.requireNonNull(ItemCatalog.class.getResourceAsStream("/assets/exiles_plus/data/items.json"));
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var data = new Gson().fromJson(reader, Snapshot.class);
            var entries = data.entries().stream().sorted(Comparator.comparing(Entry::name)
                    .thenComparing(Entry::id)).toList();
            return new Snapshot(Map.copyOf(data.letters()),
                    data.topics() == null ? Map.of() : Map.copyOf(data.topics()),
                    data.topicSubtitles() == null ? Map.of() : Map.copyOf(data.topicSubtitles()),
                    data.topicDetails() == null ? Map.of() : Map.copyOf(data.topicDetails()), entries);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Unable to read the Exiles Wiki snapshot", e);
        }
    }

    public static List<Entry> all() {
        return DATA.entries();
    }

    public static String topicName(String path) {
        String prefix = "/wiki/items/";
        if (path.startsWith(prefix)) {
            Entry item = BY_ID.get(path.substring(prefix.length()).split("#")[0]);
            return item == null ? "" : item.name();
        }
        return DATA.topics().getOrDefault(path, "");
    }

    public static String topicSubtitle(String path) {
        return DATA.topicSubtitles().getOrDefault(path, "");
    }

    static List<Treasure> rewardsFrom(String itemId) {
        return REWARDS.getOrDefault(itemId, List.of());
    }

    public static List<Span> topicIntro(String path) {
        TopicDetails details = DATA.topicDetails().get(path);
        return details == null ? List.of() : details.intro();
    }

    public static List<String> topicFacts(String path) {
        TopicDetails details = DATA.topicDetails().get(path);
        return details == null ? List.of() : details.facts();
    }

    public static String mineLetter(String fullName) {
        return DATA.letters().getOrDefault(fullName, "");
    }

    /** Only return point IDs verified against the Exiles Wiki world map. */
    public static String minePointId(String fullName) {
        String letter = mineLetter(fullName);
        if (!letter.isEmpty()) return "waystone:" + letter.toLowerCase(Locale.ROOT);
        for (MineEvent event : MineEvent.values()) {
            if (event.elder() && event.title().equals(fullName)) return event.mapId();
        }
        return switch (fullName) {
            case "Enigma Mine" -> "config:mine-enigma";
            case "Mutation Mine" -> "config:mine-mutation";
            case "Red Shimmer Mine", "Blue Shimmer Mine", "Yellow Shimmer Mine" -> "config:mine-shimmer";
            case "Delve Level 1", "Delve Level 2", "Delve Level 3", "Delve Level 4",
                 "Delve Level 5", "Delve Level 6", "Delve Level 7" -> "waystone:delve";
            default -> null;
        };
    }

    public static Entry find(String value) {
        Entry byId = BY_ID.get(value.strip().toLowerCase(Locale.ROOT));
        return byId != null ? byId : BY_NAME.get(normalize(value));
    }

    public static List<Entry> search(String query) {
        String normalized = normalize(query);
        if (normalized.isEmpty()) return all();
        String[] terms = normalized.split(" ");
        return all().stream().filter(entry -> matches(entry, terms)).toList();
    }

    private static boolean matches(Entry entry, String[] terms) {
        String text = SEARCH.get(entry.id());
        for (String term : terms) {
            if (!text.contains(term)) return false;
        }
        return true;
    }

    private static String normalize(String value) {
        String text = Normalizer.normalize(value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        text = MARKS.matcher(text).replaceAll("").replace("'", "").replace("’", "");
        return PUNCTUATION.matcher(text).replaceAll(" ").strip();
    }
}
