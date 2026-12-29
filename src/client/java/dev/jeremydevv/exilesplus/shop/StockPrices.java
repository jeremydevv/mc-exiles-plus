package dev.jeremydevv.exilesplus.shop;

import dev.jeremydevv.exilesplus.mixin.TextDisplayAccess;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Banker prices in gems per block, before bonuses. */
public final class StockPrices {
    public record Reference(int gems, String label) {
        public boolean live() {
            return !label.equals("Wiki high");
        }
    }

    private record Range(String name, int low, int high) {}
    private record Quote(int gems, long observedAt, String source) {}

    private static final Map<String, Range> BLOCKS = new HashMap<>();
    private static final Map<String, Quote> QUOTES = new HashMap<>();
    private static ClientPacketListener connection;
    private static boolean access;
    private static int cooldown;
    private static int boardCooldown;
    private static final long TTL = TimeUnit.SECONDS.toNanos(60);
    private static final String SMALL = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
    private static final Pattern SHIFT = Pattern.compile("[\uE100-\uE1FF]+");
    private static final Pattern LEGACY = Pattern.compile("§[0-9a-fk-orA-FK-OR]");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern COLUMNS = Pattern.compile("(?=[\uA412-\uA44B])|(?<=[↑↓-] [0-9]{1,3}) +");
    private static final Pattern RANK = Pattern.compile(
            "[\uA7DB-\uA7DE\uA8ED-\uA8F0]");
    private static final Pattern RANK_NAME = Pattern.compile("(?:^|[\\[ ]+)(?:vanguard|crusader|champion|eternal)(?:$|[\\] ]+)");
    private static final Pattern ROW = Pattern.compile(
            "(.+?)(?: *[:–—-] *| +)(?:\uA45B *)?([1-9][0-9]{0,2})(?: gems?)?"
                    + "(?: *\\[(?:[↑↓+−-] *[0-9]+%?|[-❄])\\]| *[↑↓-] *[0-9]{1,3}| *❄)?");

    // Official Exiles price table https://minebounds.com/wiki/selling
    static {
        add("Stone", 1, 2);
        add("Cobblestone", 1, 2);
        add("Mossy Cobblestone", 1, 2);
        add("Andesite", 1, 3);
        add("Calcite", 1, 3);
        add("Diorite", 1, 3);
        add("Tuff", 1, 3);
        add("Granite", 2, 4);
        add("Deepslate", 2, 4);
        add("Blackstone", 2, 4);
        add("End Stone", 2, 4);
        add("Prismarine", 3, 5);
        add("Basalt", 3, 5);
        add("Netherrack", 3, 5);
        add("Coal Ore", 4, 6);
        add("Copper Ore", 5, 7);
        add("Iron Ore", 6, 8);
        add("Block of Coal", 7, 9);
        add("Gilded Blackstone", 7, 11);
        add("Block of Amethyst", 8, 12);
        add("Lapis Lazuli Ore", 9, 13);
        add("Redstone Ore", 10, 14);
        add("Gold Ore", 11, 15);
        add("Block of Raw Copper", 12, 18);
        add("Block of Raw Iron", 14, 20);
        add("Block of Lapis Lazuli", 16, 22);
        add("Block of Redstone", 16, 24);
        add("Block of Raw Gold", 18, 26);
        add("Block of Copper", 20, 28);
        add("Block of Iron", 22, 32);
        add("Block of Gold", 25, 35);
        add("Diamond Ore", 41, 59);
        add("Emerald Ore", 49, 71);
        add("Block of Diamond", 61, 89);
        add("Block of Emerald", 74, 106);
        add("Nether Quartz Ore", 75, 109);
        add("Block of Quartz", 111, 159);
        add("Cobalt", 123, 177);
        add("Ancient Debris", 139, 201);
        add("Block of Resin", 164, 236);
        add("Block of Netherite", 213, 307);
        // Listed by the server, with no published bounds.
        add("Carnelian", 1, 0);
        BLOCKS.put("lapis block", BLOCKS.get("block of lapis lazuli"));
        BLOCKS.put("lapis ore", BLOCKS.get("lapis lazuli ore"));
        BLOCKS.put("quartz ore", BLOCKS.get("nether quartz ore"));
    }

    // Nexo block sprites in the MineBounds resource pack. Item sprites have different IDs.
    private static final Map<Character, String> ICONS = Map.ofEntries(
            Map.entry('\uA44B', "Stone"),
            Map.entry('\uA418', "Cobblestone"),
            Map.entry('\uA440', "Mossy Cobblestone"),
            Map.entry('\uA413', "Andesite"),
            Map.entry('\uA434', "Calcite"),
            Map.entry('\uA439', "Diorite"),
            Map.entry('\uA432', "Tuff"),
            Map.entry('\uA43D', "Granite"),
            Map.entry('\uA437', "Deepslate"),
            Map.entry('\uA414', "Blackstone"),
            Map.entry('\uA43B', "End Stone"),
            Map.entry('\uA427', "Prismarine"),
            Map.entry('\uA433', "Basalt"),
            Map.entry('\uA442', "Netherrack"),
            Map.entry('\uA435', "Coal Ore"),
            Map.entry('\uA436', "Copper Ore"),
            Map.entry('\uA43E', "Iron Ore"),
            Map.entry('\uA416', "Block of Coal"),
            Map.entry('\uA41E', "Gilded Blackstone"),
            Map.entry('\uA41F', "Block of Amethyst"),
            Map.entry('\uA43F', "Lapis Lazuli Ore"),
            Map.entry('\uA447', "Redstone Ore"),
            Map.entry('\uA43C', "Gold Ore"),
            Map.entry('\uA444', "Block of Raw Copper"),
            Map.entry('\uA446', "Block of Raw Iron"),
            Map.entry('\uA423', "Block of Lapis Lazuli"),
            Map.entry('\uA431', "Block of Redstone"),
            Map.entry('\uA445', "Block of Raw Gold"),
            Map.entry('\uA419', "Block of Copper"),
            Map.entry('\uA422', "Block of Iron"),
            Map.entry('\uA421', "Block of Gold"),
            Map.entry('\uA438', "Diamond Ore"),
            Map.entry('\uA43A', "Emerald Ore"),
            Map.entry('\uA41B', "Block of Diamond"),
            Map.entry('\uA41D', "Block of Emerald"),
            Map.entry('\uA441', "Nether Quartz Ore"),
            Map.entry('\uA443', "Block of Quartz"),
            Map.entry('\uA449', "Cobalt"),
            Map.entry('\uA44A', "Carnelian"),
            Map.entry('\uA412', "Ancient Debris"),
            Map.entry('\uA448', "Block of Resin"),
            Map.entry('\uA426', "Block of Netherite"));

    private StockPrices() {}

    private static void add(String name, int low, int high) {
        Range range = new Range(name, low, high);
        String key = normalize(name);
        BLOCKS.put(key, range);
        if (key.startsWith("block of ")) {
            BLOCKS.put(key.substring("block of ".length()) + " block", range);
        }
    }

    private static String normalize(String text) {
        String value = LEGACY.matcher(SHIFT.matcher(text).replaceAll(" ")).replaceAll("")
                .strip().toLowerCase(Locale.ROOT);
        StringBuilder result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            int index = SMALL.indexOf(c);
            result.append(index < 0 ? c : (char) ('a' + index));
        }
        return SPACES.matcher(result).replaceAll(" ");
    }

    public static String canonical(String name) {
        Range range = name == null ? null : BLOCKS.get(normalize(name));
        return range == null ? null : range.name();
    }

    public static Reference lookup(String name) {
        return lookup(name, System.nanoTime());
    }

    static Reference lookup(String name, long now) {
        Range range = name == null ? null : BLOCKS.get(normalize(name));
        if (range == null) return null;
        Quote quote = QUOTES.get(range.name());
        if (quote != null && now - quote.observedAt() < TTL) {
            return new Reference(quote.gems(), quote.source());
        }
        return range.high() == 0 ? null : new Reference(range.high(), "Wiki high");
    }

    public static void observe(String title, List<String> lines) {
        observe(title, lines, System.nanoTime());
    }

    static void observe(String title, List<String> lines, long now) {
        if (title == null || !List.of("stonks", "/stonks", "stock market")
                .contains(normalize(title.replace("\uA466", "")))) return;
        QUOTES.clear();
        collect(rows(lines), now, "/stonks", QUOTES);
    }

    private static void collect(List<String> lines, long now, String source, Map<String, Quote> prices) {
        String pending = null;
        for (String text : lines) {
            if (text.length() > 160) continue;
            String line = normalize(text);
            if (line.isBlank()) continue;
            String name = canonical(line);
            if (name != null) {
                pending = normalize(name);
                continue;
            }
            if (pending != null) line = pending + ": " + line;
            pending = null;
            var row = ROW.matcher(line);
            if (!row.matches()) continue;
            Range range = BLOCKS.get(row.group(1));
            if (range == null) continue;
            int gems = Integer.parseInt(row.group(2));
            if (gems < range.low() || range.high() != 0 && gems > range.high()) continue;
            Quote previous = prices.put(range.name(), new Quote(gems, now, source));
            if (previous != null && previous.gems() != gems) {
                prices.clear();
                return;
            }
        }
    }

    public static void clear() {
        QUOTES.clear();
        access = false;
        connection = null;
        cooldown = 0;
        boardCooldown = 0;
    }

    public static boolean hasAccess() {
        return access;
    }

    static boolean eligible(String tag) {
        return tag != null && (RANK.matcher(tag).find() || RANK_NAME.matcher(normalize(tag)).find());
    }

    public static void tick(Minecraft client, PoiCatalog catalog) {
        if (client == null || client.player == null || client.level == null || client.getConnection() == null) {
            clear();
            return;
        }
        if (connection != client.getConnection()) {
            clear();
            connection = client.getConnection();
        }
        if (cooldown-- > 0) return;
        cooldown = 19;
        var player = client.player;
        var info = connection.getPlayerInfo(player.getUUID());
        var tab = info == null ? null : info.getTabListDisplayName();
        var team = player.getTeam();
        String prefix = team == null ? null : team.getPlayerPrefix().getString();
        String name = player.getName().getString();
        String label = tab == null ? "" : tab.getString();
        int end = label.lastIndexOf(name);
        access = eligible(prefix) || end > 0 && eligible(label.substring(0, end));
        if (access || !Level.OVERWORLD.equals(client.level.dimension()) || boardCooldown-- > 0) return;
        boardCooldown = 2;
        boolean nearby = catalog != null && catalog.points().stream().anyMatch(point -> point.layer().equals("mines")
                && point.distanceSquared(player.getX(), player.getY(), player.getZ()) < 128 * 128);
        scan(client, nearby);
    }

    private static void scan(Minecraft client, boolean nearby) {
        var player = client.player;
        var center = player.chunkPosition();
        var chunks = client.level.getChunkSource();
        long now = System.nanoTime();
        int radius = 5;
        var boards = new ArrayList<Board>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                var chunk = chunks.getChunk(center.x() + dx, center.z() + dz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (var block : chunk.getBlockEntities().values()) {
                    if (!(block instanceof SignBlockEntity sign)) continue;
                    for (var slot : SignTextSlot.values()) {
                        var lines = sign.getText(slot).getMessages(client.isTextFilteringEnabled()).stream()
                                .map(Component::getString).toList();
                        addBoard(boards, sign.getBlockPos(), lines);
                    }
                }
            }
        }
        var labels = client.level.getEntities(player, player.getBoundingBox().inflate(radius * 16),
                entity -> entity instanceof Display.TextDisplay
                        || entity instanceof ArmorStand && entity.isCustomNameVisible());
        for (var entity : labels) {
            var text = entity instanceof Display.TextDisplay display
                    ? ((TextDisplayAccess) display).exilesPlus$text() : entity.getCustomName();
            if (text != null) addBoard(boards, entity.blockPosition(), text.getString().lines().limit(64).toList());
        }
        for (var board : boards) {
            if (!heading(board.lines())) continue;
            var lines = new ArrayList<String>();
            boards.stream().filter(part -> part.pos().closerThan(board.pos(), 6)
                            && (Math.abs(part.pos().getX() - board.pos().getX()) <= 1
                            || Math.abs(part.pos().getZ() - board.pos().getZ()) <= 1))
                    .sorted(Comparator.comparingInt((Board part) -> part.pos().getY()).reversed())
                    .limit(64).forEach(part -> lines.addAll(part.lines()));
            observeBoard(lines, now);
        }
        if (!nearby) return;
        for (var board : boards) {
            if (!heading(board.lines())) observeBoard(board.lines(), now);
        }
    }

    private record Board(BlockPos pos, List<String> lines) {}

    private static void addBoard(List<Board> boards, BlockPos pos, List<String> lines) {
        if (boards.size() >= 256) return;
        if (lines.stream().anyMatch(line -> line.contains("\uA92A") || line.contains("\uA45B")
                || line.contains("↑") || line.contains("↓") || line.contains("❄")
                || line.length() < 48 && (line.equalsIgnoreCase("stock market")
                || BLOCKS.containsKey(line.toLowerCase(Locale.ROOT))
                || !line.isEmpty() && ICONS.containsKey(line.charAt(0))))) {
            boards.add(new Board(pos, lines));
        }
    }

    private static boolean heading(List<String> lines) {
        return lines.stream().anyMatch(line -> line.contains("\uA92A") || normalize(line).equals("stock market"));
    }

    private static List<String> rows(List<String> lines) {
        var rows = new ArrayList<String>();
        for (String line : lines) {
            if (line.length() > 512) continue;
            for (String part : COLUMNS.split(line)) {
                if (part.isBlank()) continue;
                String row = part.strip();
                String icon = ICONS.get(row.charAt(0));
                if (icon != null) {
                    row = row.substring(1).strip();
                    if (row.isEmpty() || row.startsWith("\uA45B") || Character.isDigit(row.charAt(0))) {
                        row = icon + " " + row;
                    }
                }
                rows.add(row);
            }
        }
        return rows;
    }

    static void observeBoard(List<String> lines, long now) {
        var prices = new HashMap<String, Quote>();
        collect(rows(lines), now, "Mine board", prices);
        if (heading(lines) || lines.stream().anyMatch(line ->
                line.contains("\uA45B") && (line.contains("↑") || line.contains("↓") || line.contains(" - 0")))) {
            QUOTES.putAll(prices);
        }
    }
}
