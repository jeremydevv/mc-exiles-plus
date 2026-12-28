package dev.jeremydevv.exilesplus.pickaxe;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/** Display names in the order of the official MineBounds wiki tables. */
public final class PickaxeCatalog {
    private PickaxeCatalog() { }

    // https://www.minebounds.com/wiki/pickaxes
    private static final List<String> PICKAXES = List.of(
            "Scrap", "Deepslate", "Bronze", "Tin", "Steel",
            "Lead", "Obsidian", "Titanium", "Calcite", "Silver",
            "Chromium", "Platinum", "Quartz", "Lapis", "Amber",
            "Redstone", "Granite", "Electrum", "Crystal", "Marble",
            "Resin", "Cobalt", "Carnelian");

    // https://www.minebounds.com/wiki/enchants
    private static final List<String> ENCHANTMENTS = List.of(
            "Affinity", "Alchemy", "Analyzer", "Arc", "Archaeologist",
            "Black Hole", "Blast", "Bore", "Byte", "Cascade",
            "Cavern Maker", "Chain Bomb", "Collector", "Combo Breaker", "Depth Charge",
            "Dig Site", "Double Up", "Expansion", "Fortune", "Geode",
            "High Roller", "Hot Streak", "Link", "Lucky Break", "Magnetic",
            "Materialist", "Melter", "Metamorphosis", "Minecart", "Mineralize",
            "Mother Lode", "Mystic Projection", "Numeration", "Opulence", "Overclock",
            "Pressure Point", "Prospector", "Pulse", "Rabbit's Foot", "Recycle",
            "Refine", "Reflex", "Reforge", "Revitalize", "Rewind",
            "Salvage", "Scatter Mine", "Scholar", "Spectrum", "Speculator",
            "Stacked Dice", "Strip Mine", "Sublimation", "Surge", "Synthesize",
            "Top Up", "Treasure Hunter", "Treasure Trail", "Tuner", "Vein Mine",
            "X Mine");

    public static List<String> pickaxes() {
        return PICKAXES;
    }

    public static List<String> enchantments() {
        return ENCHANTMENTS;
    }

    // The server pack contains the same artwork as the wiki's 61 enchantment tiles.
    private static final Map<String, Identifier> ICONS = new HashMap<>();

    private static final Identifier SHARD_ICON = Identifier.fromNamespaceAndPath(
            "minebounds", "textures/icons/scoreboard-shards.png");
    private static Boolean shardAvailable;

    public static boolean drawShard(GuiGraphicsExtractor g, int x, int y) {
        if (g == null) return false;
        if (shardAvailable == null) {
            shardAvailable = Minecraft.getInstance().getResourceManager().getResource(SHARD_ICON).isPresent();
        }
        if (!shardAvailable) return false;
        g.blit(GuiPipeline.TEXTURED, SHARD_ICON, x, y, 0, 0, 8, 8, 8, 8);
        return true;
    }

    public static void release() {
        ICONS.clear();
        shardAvailable = null;
    }

    /** Returns false when the server pack is unavailable or the enchantment is unknown. */
    public static boolean draw(GuiGraphicsExtractor g, String name, int x, int y, int size) {
        if (!ENCHANTMENTS.contains(name)) return false;
        if (!ICONS.containsKey(name)) {
            String key = name.toLowerCase(Locale.ROOT).replace("'", "").replace(' ', '_');
            Identifier id = Identifier.fromNamespaceAndPath("minebounds", "textures/gui/enchants/" + key + ".png");
            ICONS.put(name, Minecraft.getInstance().getResourceManager().getResource(id).isPresent() ? id : null);
        }
        Identifier icon = ICONS.get(name);
        if (icon == null) return false;
        g.blit(GuiPipeline.TEXTURED, icon, x, y, 0, 0, size, size, 16, 16, 16, 16);
        return true;
    }
}
