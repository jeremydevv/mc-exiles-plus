package dev.jeremydevv.exilesplus.poi;

import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import static dev.jeremydevv.exilesplus.poi.CollectibleKind.Region.*;

/** Public /collectibles categories. The item model is the server's type ID, never its location ID. */
public enum CollectibleKind {
    FOSSIL_DRAGON_PLUSHIE(SPAWN, 30, "Fossil Dragon Plushie"),
    RED_FROG(SWAMP, 25, "Red Frog"), PINK_FROG(SWAMP, 20, "Pink Frog"),
    PURPLE_FROG(SWAMP, 15, "Purple Frog"), BLUE_FROG(SWAMP, 10, "Blue Frog"),
    BLUE_BERRY(SWAMP, 4, "Blue Berry"), BABY_CROCODILE(SWAMP, 1, "Baby Crocodile"),
    AMETHYST_BEETLE(FOREST, 25, "Amethyst Beetle"), DECORATIVE_FLOWER(FOREST, 20, "Decorative Flower"),
    BIRB(FOREST, 15, "Birb"), BROCCOLI(FOREST, 10, "Broccoli"),
    POTTED_AMETHYST(FOREST, 4, "Potted Amethyst"), FOREST_STATUE(FOREST, 1, "Forest Statue"),
    ANCIENT_BONE(DESERT, 25, "Ancient Bone"), DINO_FOSSIL(DESERT, 20, "Dino Fossil"),
    EGYPTIAN_POTTERY(DESERT, 15, "Egyptian Pottery"), SCARAB(DESERT, 10, "Scarab"),
    SPHINX(DESERT, 4, "Sphinx"), PHARAOH_MASK(DESERT, 1, "Pharaoh Mask"),
    LAVA_MUSHROOM(VOLCANO, 25, "Lava Mushroom"), LAVA_BUCKET(VOLCANO, 20, "Lava Bucket"),
    ANCIENT_TOOLS(VOLCANO, 15, "Ancient Tools"), MINERS_HAT(VOLCANO, 10, "Miner's Hat"),
    LAVA_CRYSTAL(VOLCANO, 4, "Lava Crystal"), BISMUTH(VOLCANO, 1, "Bismuth"),
    SCULK_MUSHROOM(SCULK, 25, "Sculk Mushroom"), BABY_ENDERMITE(SCULK, 20, "Baby Endermite"),
    SPOILED_MEAT(SCULK, 15, "Spoiled Meat"), INFESTED_SKULL(SCULK, 10, "Infested Skull"),
    DAMAGED_SWORD_AND_SHIELD(SCULK, 4, "Damaged Sword and Shield"), LITTLE_WARDEN(SCULK, 1, "Little Warden");

    public enum Region {
        ALL("All regions", 405), SPAWN("Spawn", 30), SWAMP("Swamp", 75),
        FOREST("Amethyst Forest", 75), DESERT("Desert", 75), VOLCANO("Volcano", 75), SCULK("Sculk City", 75);

        public final String title;
        public final int total;
        Region(String title, int total) { this.title = title; this.total = total; }
        public boolean includes(Region other) { return this == ALL || this == other; }
    }

    private static final Map<String, CollectibleKind> BY_KEY = Stream.of(values())
            .collect(Collectors.toUnmodifiableMap(k -> k.key, Function.identity()));
    public final Region region;
    public final int total;
    public final String title;
    public final String key;

    CollectibleKind(Region region, int total, String title) {
        this.region = region;
        this.total = total;
        this.title = title;
        this.key = name().toLowerCase(Locale.ROOT);
    }

    public static CollectibleKind fromKey(String key) { return BY_KEY.get(key); }

    public static CollectibleKind fromModel(String model) {
        String prefix = "nexo:clickable_";
        return model != null && model.startsWith(prefix) ? fromKey(model.substring(prefix.length())) : null;
    }

    String id(int x, int y, int z) { return "collectible:" + key + ":" + x + "," + y + "," + z; }
}
