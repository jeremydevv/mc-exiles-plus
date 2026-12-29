package dev.jeremydevv.exilesplus.counters;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Read a carried item's objective. Reward odds, currency amounts and wiki ranges are not progress. */
final class ObjectiveProgress {
    private static final Pattern FORMAT = Pattern.compile("§[0-9a-fk-orx]|[\\p{Cf}\\p{Co}]", Pattern.CASE_INSENSITIVE);
    private static final Pattern PACK_SPACING = Pattern.compile("[\\uE100-\\uE119]+");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
    private static final String NUMBER = "([0-9]{1,3}(?:,[0-9]{3}){1,2}|[0-9]{1,9})";
    private static final String START = "(?<![\\d.,+%/−-])";
    private static final String END = "(?![.,]\\d|[\\d/]|\\s*%)";
    private static final Pattern RATIO = Pattern.compile(START + NUMBER + "\\s*(?:[/⁄]|(?:out )?of)\\s*" + NUMBER + END);
    private static final Pattern PACK_COUNTS = Pattern.compile(
            "^\\s*" + NUMBER + "[\\uE100-\\uE119]+" + NUMBER + "\\s*$");
    private static final Pattern QUANTITY = Pattern.compile(START + NUMBER + END);
    private static final Pattern COMPLETE = Pattern.compile("[^a-z]*(?:right[- ]click (?:it )?to claim(?: your rewards?)?|ready to claim|completed)[!. ]*");
    private static final Pattern REWARD_HEADING = Pattern.compile("^[^a-z]*(?:possible rewards|rewards|common|uncommon|rare|ultra rare)\\b.*");
    private static final Pattern REQUIRED = Pattern.compile("\\b(?:mine|(?:required|target|total) blocks?[: ]+|blocks? (?:required|needed)[: ]+)\\s*" + NUMBER + END);
    private static final Pattern COUNT = Pattern.compile("\\b(?:blocks? mined|mined(?: blocks?)?|blocks? broken|progress)\\s*[: ]+\\s*" + NUMBER + END);
    private static final Pattern REMAINING = Pattern.compile(START + NUMBER + "\\s+blocks? (?:left|remaining)\\b"
            + "|\\b(?:blocks? (?:left|remaining)|remaining blocks?)[: ]+\\s*" + NUMBER + END);
    private static final Pattern BLOCK_GOAL = Pattern.compile(START + NUMBER + "\\s+blocks?\\b");
    private static final Pattern PERCENT = Pattern.compile("(?<![\\d.,+−-])(100(?:\\.0+)?|[0-9]{1,2}(?:\\.[0-9]{1,2})?)\\s*%");
    private static final Pattern REWARD = Pattern.compile("\\b(?:rewards?|chance|odds|drops?|boost|bonus|pays?|gems|shards?|xp|rarity|uncommon|rare|legendary)\\b");
    private static final Pattern UNSIGNED = Pattern.compile("\\b(?:unsigned|void(?:ed)?|click to sign|click (?:it )?to sign)\\b");

    // Display names from the Exiles mine block table (https://minebounds.com/wiki/mines#all-blocks).
    private static final List<String> MINE_BLOCKS = List.of(
            "Stone", "Cobblestone", "Mossy Cobblestone", "Andesite", "Calcite", "Diorite", "Tuff", "Granite",
            "Deepslate", "Blackstone", "End Stone", "Prismarine", "Basalt", "Netherrack", "Coal Ore", "Copper Ore",
            "Iron Ore", "Block of Coal", "Gilded Blackstone", "Block of Amethyst", "Lapis Lazuli Ore", "Redstone Ore",
            "Gold Ore", "Block of Raw Copper", "Block of Raw Iron", "Block of Lapis Lazuli", "Block of Redstone",
            "Block of Raw Gold", "Block of Copper", "Block of Iron", "Block of Gold", "Diamond Ore", "Emerald Ore",
            "Block of Diamond", "Block of Emerald", "Nether Quartz Ore", "Block of Quartz", "Cobalt", "Ancient Debris",
            "Block of Resin", "Block of Netherite");
    private static final Pattern ELDER_OBJECTIVE = Pattern.compile(
            "^[^a-z0-9]*(?:(?:mine|target(?: (?:ore|block))?|(?:required |specific )(?:ore|block)|(?:ore|block)(?: type| to mine)|(?:ore|block)(?=\\s*:)|objective)"
            + "\\s*[:-]?\\s*)?(?:" + NUMBER + "\\s+)?(?<block>[a-z]+(?: [a-z]+)*?)(?: blocks?)?"
            + "(?:\\s*[|·:(-]?\\s*\\d[\\d.,/% )]*)?[!.:]?$");

    private static String elderTarget(List<String> lines) {
        for (String line : lines) {
            if (REWARD_HEADING.matcher(line).matches()) break;
            var match = ELDER_OBJECTIVE.matcher(line);
            if (!match.matches()) continue;
            String candidate = match.group("block");
            for (String block : MINE_BLOCKS) {
                if (block.equalsIgnoreCase(candidate)) return block;
            }
        }
        return null;
    }

    private ObjectiveProgress() {}

    static String plain(String text) {
        var spaced = PACK_SPACING.matcher(text).replaceAll(" ");
        var value = FORMAT.matcher(Normalizer.normalize(spaced, Normalizer.Form.NFKC)).replaceAll("")
                .toLowerCase(Locale.ROOT);
        var result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            int ascii = SMALL_CAPS.indexOf(c);
            result.append(ascii < 0 ? c : (char) ('a' + ascii));
        }
        return SPACES.matcher(result).replaceAll(" ").strip();
    }

    static String read(ObjectiveItem item, List<String> lore) {
        int target = -1, mined = -1, remaining = -1;
        String percent = null;
        boolean complete = false;
        List<String> lines = lore.stream().map(ObjectiveProgress::plain).toList();
        if (item.kind == CounterKind.CONTRACT && lines.stream().anyMatch(line -> UNSIGNED.matcher(line).find())) return null;

        String material = item == ObjectiveItem.ELDER ? elderTarget(lines) : null;
        String label = material == null ? item.label : item.label + " · " + material;

        // A live map has a percentage header and a separate two-column row. The pack places the
        // columns with spacer glyphs. Later fractions belong to the reward pool.
        for (int i = 0; i < lines.size(); i++) {
            String header = lines.get(i);
            if (REWARD_HEADING.matcher(header).matches()) break;
            var pct = PERCENT.matcher(header);
            if (!objectiveLine(header, material) || !pct.find()) continue;
            for (int j = i + 1; j < Math.min(i + 4, lines.size()); j++) {
                String row = lines.get(j);
                if (row.isEmpty()) continue;
                if (REWARD.matcher(row).find() || REWARD_HEADING.matcher(row).matches()) break;
                var quantities = QUANTITY.matcher(row);
                if (!quantities.find()) continue; // A decorative separator can have its own line.
                int current = number(quantities.group(1));
                if (quantities.find()) {
                    int total = number(quantities.group(1));
                    if (!quantities.find() && total > 0 && current <= total
                            && Math.abs(100.0 * current / total - Double.parseDouble(pct.group(1))) < 1.01)
                        return exact(label, current, total);
                }
                break;
            }
        }

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (COMPLETE.matcher(line).matches()) complete = true;
            if (REWARD_HEADING.matcher(line).matches()) break;
            // Ignore unrelated lore even on a known item. An objective may itself be for a rare block.
            var ratio = RATIO.matcher(line);
            boolean objective = objectiveLine(line, material);
            if (REWARD.matcher(line).find() && !objective) continue;
            // A missing percentage header still leaves the two-column pack row.
            // Require the actual separating glyphs, never arbitrary whitespace.
            var columns = PACK_COUNTS.matcher(lore.get(i));
            if (columns.matches()) {
                int current = number(columns.group(1)), total = number(columns.group(2));
                if (total > 0 && current <= total) {
                    mined = current;
                    target = total;
                }
                continue;
            }
            if (ratio.find()) {
                int numerator = number(ratio.group(1)), denominator = number(ratio.group(2));
                String prefix = line.substring(0, ratio.start());
                if ((objective || !prefix.matches(".*[a-z0-9].*")) && denominator > 0 && numerator <= denominator) {
                    mined = numerator;
                    target = denominator;
                }
                continue;
            }
            var left = REMAINING.matcher(line);
            var count = COUNT.matcher(line);
            var goal = REQUIRED.matcher(line);
            var blocks = BLOCK_GOAL.matcher(line);
            if (left.find()) remaining = number(left.group(1) == null ? left.group(2) : left.group(1));
            else if (count.find()) mined = number(count.group(1));
            else if (goal.find()) target = number(goal.group(1));
            else if (blocks.find() && !line.contains("-") && !line.contains(" to ")) target = number(blocks.group(1));
            var pct = PERCENT.matcher(line);
            if (pct.find() && (objective || line.matches("[^a-z]*"))) percent = pct.group(1);
        }
        if (target > 0 && mined < 0) {
            if (complete) mined = target;
            else if (remaining >= 0 && remaining <= target) mined = target - remaining;
        }
        if (mined >= 0 && target > 0 && mined <= target) return exact(label, mined, target);
        if (complete) return label + "  Ready to claim";
        if (percent != null) return label + "  " + percent + "%" + (target > 0 ? " of " + grouped(target) : "");
        if (mined >= 0) return label + "  " + grouped(mined) + " mined";
        if (remaining >= 0) return label + "  " + grouped(remaining) + " blocks left";
        if (target > 0 && item.kind == CounterKind.MAP) return label + "  Goal " + grouped(target) + " blocks";
        return null;
    }

    private static boolean objectiveLine(String line, String material) {
        return line.contains("block") || line.contains("progress") || line.contains("mine ")
                || (material != null && line.contains(material.toLowerCase(Locale.ROOT)) && ELDER_OBJECTIVE.matcher(line).matches());
    }

    private static String exact(String label, int mined, int target) {
        long tenths = mined * 1000L / target;
        String percent = tenths % 10 == 0 ? Long.toString(tenths / 10) : tenths / 10 + "." + tenths % 10;
        return label + "  " + grouped(mined) + "/" + grouped(target) + " · " + percent + "%";
    }

    private static int number(String token) {
        return Integer.parseInt(token.replace(",", ""));
    }

    private static String grouped(int n) { return String.format(Locale.US, "%,d", n); }
}
