package dev.jeremydevv.exilesplus.opening;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Static preview candidates from the Exiles wiki. See docs/opening-pools.md. */
public final class OpeningCatalog {
    public record Reward(String name, int quantity, int maximum, String rarity, String icon) {
        public Reward(String name, int quantity, String rarity, String icon) {
            this(name, quantity, quantity, rarity, icon);
        }
    }

    private OpeningCatalog() {}

    public static String canonicalName(String title) {
        if (title == null) return null;
        for (String name : POOLS.keySet()) {
            if (name.equalsIgnoreCase(title.strip())) return name;
        }
        return null;
    }

    /** Resolves verified Nexo item paths. Some held items only have a display name. */
    public static String sourceByModel(String path) {
        return switch (path) {
            case "weathered_treasure_map" -> "Weathered Treasure Map";
            case "standard_treasure_map" -> "Standard Treasure Map";
            case "luxury_treasure_map" -> "Luxury Treasure Map";
            case "deadlands_treasure_map" -> "Deadlands Treasure Map";
            case "elder_treasure_map" -> "Elder Treasure Map";
            case "jewellers_mining_contract" -> "Jeweller's Mining Contract";
            case "stonecutters_mining_contract" -> "Stonecutter's Mining Contract";
            case "scholars_mining_contract" -> "Scholar's Mining Contract";
            case "set_one_pack" -> "Card Pack";
            case "set_one_rare_pack" -> "Rare Card Pack";
            case "set_one_ultra_rare_pack" -> "Ultra Rare Card Pack";
            case "shard_bag_small" -> "Small Bag of Shards";
            case "shard_bag_medium" -> "Medium Bag of Shards";
            case "shard_bag_large" -> "Large Bag of Shards";
            case "shard_bag_giant" -> "Giant Bag of Shards";
            case "gem_bag_small", "gem_bag_medium", "gem_bag_large", "gem_bag_giant" -> "Bag of Gems";
            case "explosive_materials_bundle" -> "Explosive Materials Bundle";
            case null, default -> null;
        };
    }

    public static List<Reward> find(String title) {
        String name = canonicalName(title);
        return name == null ? List.of() : POOLS.get(name);
    }

    public static List<Reward> guaranteedBonus(String title) {
        String rarity = switch (canonicalName(title)) {
            case "Rare Card Pack" -> "Rare";
            case "Ultra Rare Card Pack" -> "Ultra Rare";
            case null, default -> "";
        };
        return CARDS.stream().filter(card -> card.rarity().equals(rarity)).toList();
    }

    private static final List<Reward> CARDS = cards();

    private static List<Reward> cards() {
        var cards = new ArrayList<Reward>();
        for (String character : List.of("Alex", "Blaze", "Creaking", "Creeper", "Elder Guardian",
                "Ender Dragon", "Enderman", "Ghast", "Guardian", "Moobloom", "Piglin", "Skeleton",
                "Slime", "Snow Golem", "Steve", "Tadpole", "Villager", "Warden", "Wither",
                "Zombie", "Zombie Horse")) {
            for (String rarity : List.of("Common", "Uncommon", "Rare")) {
                cards.add(new Reward(character + " Card", 1, rarity, "paper"));
            }
            if (List.of("Elder Guardian", "Ender Dragon", "Warden", "Wither").contains(character)) {
                cards.add(new Reward(character + " Card", 1, "Ultra Rare", "paper"));
            }
        }
        return List.copyOf(cards);
    }

    private static List<Reward> fruits() {
        var fruits = new ArrayList<Reward>();
        for (String fruit : List.of("Lime", "Lemon", "Kiwi", "Orange", "Coconut", "Papaya",
                "Pineapple", "Guava", "Cranberries", "Grapes", "Blueberries", "Blackberries",
                "Peach", "Cherries", "Apple", "Mango", "Banana", "Plum")) {
            fruits.add(new Reward(fruit, 1, "Common", "apple"));
            fruits.add(new Reward("Golden " + fruit, 1, "Uncommon", "golden_apple"));
        }
        return List.copyOf(fruits);
    }

    /** Nexo item model path, or null when the preview should use its vanilla icon. */
    public static String model(Reward reward) {
        String name = reward.name();
        if (name.endsWith(" Card") && CARDS.contains(reward)) {
            String tier = reward.rarity().equals("Ultra Rare") ? "ur" : reward.rarity().toLowerCase(Locale.ROOT);
            String character = name.substring(0, name.length() - " Card".length());
            return "setone_" + tier + "_" + character.toLowerCase(Locale.ROOT).replace(' ', '_');
        }
        int boosters = name.indexOf(" +");
        return MODELS.get(boosters < 0 ? name : name.substring(0, boosters));
    }

    private static final Map<String, String> MODELS = Map.ofEntries(
        Map.entry("Anti-Crumble Bomb", "anti_crumble_bomb"),
        Map.entry("Armadillo Egg", "pets_egg_armadillo"),
        Map.entry("Blade of the Forgotten", "blade_of_the_forgotten"),
        Map.entry("Bone Sword", "bone_sword"),
        Map.entry("Bramble Bow", "bramble_bow"),
        Map.entry("Bramble Sword", "bramble_sword"),
        Map.entry("Brimstone", "brimstone"),
        Map.entry("Builder's Kit", "builders_kit"),
        Map.entry("Card Pack", "set_one_pack"),
        Map.entry("Charcoal", "charcoal"),
        Map.entry("Cinnabar", "cinnabar"),
        Map.entry("Construct Egg", "pets_egg_golem"),
        Map.entry("Deadlands Scryer", "deadlands_scryer"),
        Map.entry("Deadline Crossbow", "deadline_crossbow"),
        Map.entry("Deepslate Mace", "deepslate_mace"),
        Map.entry("Delver's Bomb", "delvers_bomb"),
        Map.entry("Dusk Bow", "dusk_bow"),
        Map.entry("Enchanted Bomb", "enchanted_bomb"),
        Map.entry("Experience Bomb", "experience_bomb"),
        Map.entry("Explosive Materials Bundle", "explosive_materials_bundle"),
        Map.entry("Fire Dragon Egg", "pets_egg_dragon"),
        Map.entry("Firefly Blade", "firefly_blade"),
        Map.entry("Flint", "flint"),
        Map.entry("Gems", "gems"),
        Map.entry("Giant Bag of Shards", "shard_bag_giant"),
        Map.entry("Grandmaster Thread", "grandmaster_thread"),
        Map.entry("Greater Pet Candy", "greater_pet_candy"),
        Map.entry("Hedgehog Egg", "pets_egg_hedgehog"),
        Map.entry("Hex Wizard Egg", "pets_egg_wizard"),
        Map.entry("Iridescent Bow", "iridescent_bow"),
        Map.entry("Large Bag of Shards", "shard_bag_large"),
        Map.entry("Large Pouch", "large-pouch"),
        Map.entry("Lava Golem Egg", "pets_egg_lavagolem"),
        Map.entry("Lesser Pet Candy", "lesser_pet_candy"),
        Map.entry("Lucky Bomb", "lucky_bomb"),
        Map.entry("Magnesite", "magnesite"),
        Map.entry("Marble Mould", "marble_mould"),
        Map.entry("Medium Bag of Shards", "shard_bag_medium"),
        Map.entry("Medium Pouch", "medium-pouch"),
        Map.entry("Nightwoven Mace", "nightwoven_mace"),
        Map.entry("Pet Kibble", "pet_kibble"),
        Map.entry("Phosphor", "phosphor"),
        Map.entry("Pyrite", "pyrite"),
        Map.entry("Rare Card Pack", "set_one_rare_pack"),
        Map.entry("Razor Rings", "razor_rings"),
        Map.entry("Reflection Bomb", "reflection_bomb"),
        Map.entry("Rex Egg", "pets_egg_dino"),
        Map.entry("Saltpeter", "saltpeter"),
        Map.entry("Shadow Dagger", "shadow_dagger"),
        Map.entry("Shard Bomb", "shard_bomb"),
        Map.entry("Silk Moth Egg", "pets_egg_silkmoth"),
        Map.entry("Skeletal Bow", "skeletal_bow"),
        Map.entry("Slayer's Bomb", "slayers_bomb"),
        Map.entry("Small Bag of Shards", "shard_bag_small"),
        Map.entry("Small Pouch", "small-pouch"),
        Map.entry("Stock Bomb", "stock_bomb"),
        Map.entry("Tortoise Egg", "pets_egg_tortoise"),
        Map.entry("Transmutation Bomb", "transmutation_bomb"),
        Map.entry("Treasure Bomb", "treasure_bomb"),
        Map.entry("Treasure Room Blueprint", "blueprint_treasure_room"),
        Map.entry("Twisted Crossbow", "twisted_crossbow"),
        Map.entry("Ultra Rare Card Pack", "set_one_ultra_rare_pack"),
        Map.entry("Vampyric Sword", "vampyric_sword"),
        Map.entry("Winter Wolf Egg", "pets_egg_winterwolf"),
        Map.entry("Lime", "fruit_lime"),
        Map.entry("Lemon", "fruit_lemon"),
        Map.entry("Kiwi", "fruit_kiwi"),
        Map.entry("Orange", "fruit_orange"),
        Map.entry("Coconut", "fruit_coconut"),
        Map.entry("Papaya", "fruit_papaya"),
        Map.entry("Pineapple", "fruit_pineapple"),
        Map.entry("Guava", "fruit_guava"),
        Map.entry("Cranberries", "fruit_cranberries"),
        Map.entry("Grapes", "fruit_grapes"),
        Map.entry("Blueberries", "fruit_blueberries"),
        Map.entry("Blackberries", "fruit_blackberries"),
        Map.entry("Peach", "fruit_peach"),
        Map.entry("Cherries", "fruit_cherry"),
        Map.entry("Apple", "fruit_apple"),
        Map.entry("Mango", "fruit_mango"),
        Map.entry("Banana", "fruit_banana"),
        Map.entry("Plum", "fruit_plum"),
        Map.entry("Golden Lime", "fruit_golden_lime"),
        Map.entry("Golden Lemon", "fruit_golden_lemon"),
        Map.entry("Golden Kiwi", "fruit_golden_kiwi"),
        Map.entry("Golden Orange", "fruit_golden_orange"),
        Map.entry("Golden Coconut", "fruit_golden_coconut"),
        Map.entry("Golden Papaya", "fruit_golden_papaya"),
        Map.entry("Golden Pineapple", "fruit_golden_pineapple"),
        Map.entry("Golden Guava", "fruit_golden_guava"),
        Map.entry("Golden Cranberries", "fruit_golden_cranberries"),
        Map.entry("Golden Grapes", "fruit_golden_grapes"),
        Map.entry("Golden Blueberries", "fruit_golden_blueberries"),
        Map.entry("Golden Blackberries", "fruit_golden_blackberries"),
        Map.entry("Golden Peach", "fruit_golden_peach"),
        Map.entry("Golden Cherries", "fruit_golden_cherry"),
        Map.entry("Golden Apple", "fruit_golden_apple"),
        Map.entry("Golden Mango", "fruit_golden_mango"),
        Map.entry("Golden Banana", "fruit_golden_banana"),
        Map.entry("Golden Plum", "fruit_golden_plum"));

    private static final Map<String, List<Reward>> POOLS = Map.ofEntries(
        Map.entry("Weathered Treasure Map", List.of(
            new Reward("Pet Kibble", 8, "Common", "cookie"),
            new Reward("Lesser Pet Candy", 1, "Common", "sugar"),
            new Reward("Card Pack", 1, "Common", "paper"),
            new Reward("Shard Bomb", 1, "Common", "tnt"),
            new Reward("Pet Kibble", 12, "Uncommon", "cookie"),
            new Reward("Lesser Pet Candy", 2, "Uncommon", "sugar"),
            new Reward("Small Bag of Shards", 1, "Uncommon", "amethyst_shard"),
            new Reward("Experience Bomb", 1, "Uncommon", "tnt"),
            new Reward("Enchanted Bomb", 1, "Uncommon", "tnt"),
            new Reward("Lesser Pet Candy", 3, "Rare", "sugar"),
            new Reward("Medium Bag of Shards", 1, "Rare", "amethyst_shard"),
            new Reward("Card Pack", 1, "Rare", "paper"))),
        Map.entry("Standard Treasure Map", List.of(
            new Reward("Pet Kibble", 10, "Common", "cookie"),
            new Reward("Lesser Pet Candy", 1, "Common", "sugar"),
            new Reward("Card Pack", 1, "Common", "paper"),
            new Reward("Shard Bomb", 2, "Common", "tnt"),
            new Reward("Stock Bomb", 2, "Common", "tnt"),
            new Reward("Pet Kibble", 15, "Uncommon", "cookie"),
            new Reward("Lesser Pet Candy", 2, "Uncommon", "sugar"),
            new Reward("Small Bag of Shards", 1, "Uncommon", "amethyst_shard"),
            new Reward("Experience Bomb", 2, "Uncommon", "tnt"),
            new Reward("Enchanted Bomb", 2, "Uncommon", "tnt"),
            new Reward("Lesser Pet Candy", 3, "Rare", "sugar"),
            new Reward("Medium Bag of Shards", 1, "Rare", "amethyst_shard"),
            new Reward("Card Pack", 2, "Rare", "paper"),
            new Reward("Transmutation Bomb", 2, "Rare", "tnt"),
            new Reward("Armadillo Egg", 1, "Ultra Rare", "egg"),
            new Reward("Tortoise Egg", 1, "Ultra Rare", "egg"),
            new Reward("Hedgehog Egg", 1, "Ultra Rare", "egg"),
            new Reward("Construct Egg", 1, "Ultra Rare", "egg"))),
        Map.entry("Luxury Treasure Map", List.of(
            new Reward("Lesser Pet Candy", 2, "Common", "sugar"),
            new Reward("Small Bag of Shards", 1, "Common", "amethyst_shard"),
            new Reward("Card Pack", 1, "Common", "paper"),
            new Reward("Shard Bomb +", 1, "Common", "tnt"),
            new Reward("Stock Bomb +", 1, "Common", "tnt"),
            new Reward("Enchanted Bomb +", 1, "Common", "tnt"),
            new Reward("Lesser Pet Candy", 3, "Uncommon", "sugar"),
            new Reward("Medium Bag of Shards", 1, "Uncommon", "amethyst_shard"),
            new Reward("Card Pack", 2, "Uncommon", "paper"),
            new Reward("Experience Bomb +", 1, "Uncommon", "tnt"),
            new Reward("Transmutation Bomb +", 1, "Uncommon", "tnt"),
            new Reward("Lesser Pet Candy", 4, "Rare", "sugar"),
            new Reward("Large Bag of Shards", 1, "Rare", "amethyst_shard"),
            new Reward("Rare Card Pack", 1, "Rare", "paper"),
            new Reward("Hex Wizard Egg", 1, "Ultra Rare", "egg"),
            new Reward("Fire Dragon Egg", 1, "Ultra Rare", "egg"),
            new Reward("Winter Wolf Egg", 1, "Ultra Rare", "egg"),
            new Reward("Silk Moth Egg", 1, "Ultra Rare", "egg"))),
        Map.entry("Deadlands Treasure Map", List.of(
            new Reward("Small Pouch", 6, "Common", "bundle"),
            new Reward("Medium Pouch", 3, "Common", "bundle"),
            new Reward("Deadlands Scryer", 4, "Common", "ender_eye"),
            new Reward("Skeletal Bow", 1, "Common", "bow"),
            new Reward("Deepslate Mace", 1, "Common", "mace"),
            new Reward("Nightwoven Mace", 1, "Common", "mace"),
            new Reward("Bone Sword", 1, "Common", "iron_sword"),
            new Reward("Large Pouch", 3, "Uncommon", "bundle"),
            new Reward("Medium Pouch", 5, "Uncommon", "bundle"),
            new Reward("Deadlands Scryer", 6, "Uncommon", "ender_eye"),
            new Reward("Dusk Bow", 1, "Uncommon", "bow"),
            new Reward("Shadow Dagger", 1, "Uncommon", "iron_sword"),
            new Reward("Twisted Crossbow", 1, "Uncommon", "crossbow"),
            new Reward("Bramble Bow", 1, "Uncommon", "bow"),
            new Reward("Bramble Sword", 1, "Uncommon", "iron_sword"),
            new Reward("Large Pouch", 4, "Rare", "bundle"),
            new Reward("Vampyric Sword", 1, "Rare", "iron_sword"),
            new Reward("Firefly Blade", 1, "Rare", "golden_sword"),
            new Reward("Iridescent Bow", 1, "Rare", "bow"),
            new Reward("Razor Rings", 1, "Rare", "iron_nugget"),
            new Reward("Blade of the Forgotten", 1, "Ultra Rare", "netherite_sword"),
            new Reward("Deadline Crossbow", 1, "Ultra Rare", "crossbow"),
            new Reward("Rex Egg", 1, "Ultra Rare", "egg"))),
        Map.entry("Elder Treasure Map", List.of(
            new Reward("Greater Pet Candy", 3, "Common", "sugar"),
            new Reward("Medium Bag of Shards", 1, "Common", "amethyst_shard"),
            new Reward("Card Pack", 2, "Common", "paper"),
            new Reward("Experience Bomb ++", 1, "Common", "tnt"),
            new Reward("Enchanted Bomb ++", 1, "Common", "tnt"),
            new Reward("Greater Pet Candy", 4, "Uncommon", "sugar"),
            new Reward("Large Bag of Shards", 1, "Uncommon", "amethyst_shard"),
            new Reward("Stock Bomb ++", 1, "Uncommon", "tnt"),
            new Reward("Shard Bomb ++", 1, "Uncommon", "tnt"),
            new Reward("Rare Card Pack", 1, "Uncommon", "paper"),
            new Reward("Greater Pet Candy", 5, "Rare", "sugar"),
            new Reward("Giant Bag of Shards", 1, "Rare", "amethyst_shard"),
            new Reward("Transmutation Bomb ++", 1, "Rare", "tnt"),
            new Reward("Ultra Rare Card Pack", 1, "Rare", "paper"),
            new Reward("Explosive Materials Bundle", 1, "Rare", "gunpowder"),
            new Reward("Ender Trident", 1, "Ultra Rare", "trident"),
            new Reward("Treasure Room Blueprint", 1, "Ultra Rare", "map"),
            new Reward("Lava Golem Egg", 1, "Ultra Rare", "egg"))),
        Map.entry("Millennium Trove", List.of(
            new Reward("Shard Bomb ++", 1, "Uncommon", "tnt"),
            new Reward("Anti-Crumble Bomb ++", 1, "Uncommon", "tnt"),
            new Reward("Enchanted Bomb ++", 1, "Uncommon", "tnt"),
            new Reward("Lucky Bomb ++", 1, "Uncommon", "tnt"),
            new Reward("Slayer's Bomb ++", 1, "Uncommon", "tnt"),
            new Reward("Delver's Bomb ++", 1, "Uncommon", "tnt"),
            new Reward("Treasure Bomb ++", 1, "Uncommon", "tnt"),
            new Reward("Reflection Bomb ++", 1, "Uncommon", "tnt"),
            new Reward("Transmutation Bomb ++", 1, "Rare", "tnt"),
            new Reward("Experience Bomb ++", 1, "Uncommon", "tnt"),
            new Reward("Stock Bomb ++", 1, "Uncommon", "tnt"),
            new Reward("Lesser Pet Candy", 4, 6, "Uncommon", "sugar"),
            new Reward("Greater Pet Candy", 4, 6, "Rare", "sugar"),
            new Reward("Assorted Fruits", 1, "Uncommon", "apple"),
            new Reward("Explosive Materials Bundle", 1, "Rare", "gunpowder"),
            new Reward("Grandmaster Thread", 1, 2, "Ultra Rare", "string"),
            new Reward("Builder's Kit", 1, "Rare", "crafting_table"),
            new Reward("Large Bag of Shards", 1, "Uncommon", "amethyst_shard"),
            new Reward("Giant Bag of Shards", 1, "Rare", "amethyst_shard"),
            new Reward("Ancient City Mine Blueprint", 1, "Hyper Rare", "map"),
            new Reward("Marble Mould", 1, "Ultra Rare", "quartz_block"))),
        Map.entry("Card Pack", CARDS),
        Map.entry("Rare Card Pack", CARDS),
        Map.entry("Ultra Rare Card Pack", CARDS),
        Map.entry("Small Bag of Shards", List.of(new Reward("Shards", 30_000, 68_000, "", "amethyst_shard"))),
        Map.entry("Medium Bag of Shards", List.of(new Reward("Shards", 60_000, 136_000, "", "amethyst_shard"))),
        Map.entry("Large Bag of Shards", List.of(new Reward("Shards", 100_000, 227_000, "", "amethyst_shard"))),
        Map.entry("Giant Bag of Shards", List.of(new Reward("Shards", 200_000, 453_000, "", "amethyst_shard"))),
        Map.entry("Bag of Gems", List.of(new Reward("Gems", 25_000, 300_000, "", "emerald"))),
        Map.entry("Assorted Fruits", fruits()),
        Map.entry("Explosive Materials Bundle", List.of(
            new Reward("Saltpeter", 1, "Common", "sugar"),
            new Reward("Pyrite", 1, "Uncommon", "raw_gold"),
            new Reward("Charcoal", 1, "Common", "charcoal"),
            new Reward("Phosphor", 1, "Uncommon", "glowstone_dust"),
            new Reward("Flint", 1, "Common", "flint"),
            new Reward("Magnesite", 1, "Uncommon", "quartz"),
            new Reward("Brimstone", 1, "Common", "magma_cream"),
            new Reward("Cinnabar", 1, "Uncommon", "redstone"))),
        Map.entry("Jeweller's Mining Contract", List.of(
            new Reward("Gems", 0, "", "emerald"))),
        Map.entry("Stonecutter's Mining Contract", List.of(
            new Reward("Shards", 0, "", "amethyst_shard"))),
        Map.entry("Scholar's Mining Contract", List.of(
            new Reward("Mining XP", 0, "", "experience_bottle"))));
}
