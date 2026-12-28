package dev.jeremydevv.exilesplus.pickaxe;

import java.util.List;

/** Shard prices from the official wiki's enchantment sliders. Mining quests are separate. */
public final class EnchantCosts {
    public static final int UNKNOWN = -1;
    public static final int MAX_LEVEL = 100;
    private static final int MAX_MUTATION = 5;

    // https://minebounds.com/wiki/enchants
    private static final List<List<String>> TIERS = List.of(
            List.of("Alchemy", "Archaeologist", "Black Hole", "Blast", "Cavern Maker",
                    "Combo Breaker", "Depth Charge", "Double Up", "Expansion", "Geode",
                    "High Roller", "Hot Streak", "Lucky Break", "Mother Lode", "Overclock",
                    "Pressure Point", "Recycle", "Rewind", "Spectrum", "Stacked Dice",
                    "Strip Mine", "Sublimation", "Surge", "Synthesize", "X Mine"),
            List.of("Affinity", "Analyzer", "Arc", "Bore", "Byte", "Cascade", "Chain Bomb",
                    "Dig Site", "Fortune", "Link", "Melter", "Metamorphosis", "Minecart",
                    "Mineralize", "Mystic Projection", "Numeration", "Opulence", "Prospector",
                    "Pulse", "Rabbit's Foot", "Reflex", "Revitalize", "Salvage", "Scatter Mine",
                    "Scholar", "Speculator", "Top Up", "Treasure Trail", "Vein Mine"),
            List.of("Collector", "Magnetic", "Materialist", "Refine", "Reforge", "Treasure Hunter", "Tuner"));

    private static final int[][][] PRICES = prices();

    private EnchantCosts() {}

    // https://minebounds.com/wiki/enchants/fortune — normalize the unrounded curve to
    // the tier's nominal total, compound each mutation, then round each purchase to 50.
    private static int[][][] prices() {
        int[] firstPrices = {1000, 700, 400};
        double[] curve = new double[MAX_LEVEL + 1];
        double sum = 0;
        for (int level = 1; level <= MAX_LEVEL; level++) {
            curve[level] = Math.pow((level - 1.0) / (MAX_LEVEL - 1), 0.6);
            sum += curve[level];
        }
        int[][][] prices = new int[TIERS.size()][MAX_MUTATION + 1][MAX_LEVEL + 1];
        for (int tier = 0; tier < TIERS.size(); tier++) {
            int first = firstPrices[tier];
            double span = (first * 1000 - MAX_LEVEL * first) / sum;
            for (int rank = 0; rank <= MAX_MUTATION; rank++) {
                double multiplier = Math.pow(1.35, rank);
                for (int level = 1; level <= MAX_LEVEL; level++) {
                    double cost = (first + span * curve[level]) * multiplier;
                    prices[tier][rank][level] = 50 * (int) Math.round(cost / 50);
                }
            }
        }
        return prices;
    }

    private static int[] schedule(String name, int level, int mutation) {
        if (name == null || level < 1 || level > MAX_LEVEL || mutation < 0 || mutation > MAX_MUTATION)
            return null;
        for (int tier = 0; tier < TIERS.size(); tier++) {
            if (TIERS.get(tier).contains(name)) return PRICES[tier][mutation];
        }
        return null;
    }

    /** Cost to reach the next level, zero at the cap, or UNKNOWN for incomplete data. */
    public static int next(String name, int currentLevel, int mutation) {
        int[] costs = schedule(name, currentLevel, mutation);
        if (costs == null) return UNKNOWN;
        return currentLevel == MAX_LEVEL ? 0 : costs[currentLevel + 1];
    }

    public record Quote(int count, int total) {}

    /** Spendable shards on consecutive levels for this enchantment alone, ignoring mining quests. */
    public static int total(String name, int currentLevel, int mutation, long balance) {
        return quote(name, currentLevel, mutation, balance).total();
    }

    public static Quote quote(String name, int currentLevel, int mutation, long balance) {
        int[] costs = schedule(name, currentLevel, mutation);
        if (costs == null || balance < 0) return new Quote(UNKNOWN, UNKNOWN);
        int count = 0;
        int spent = 0;
        for (int level = currentLevel + 1; level <= MAX_LEVEL; level++) {
            if (costs[level] > balance - spent) break;
            spent += costs[level];
            count++;
        }
        return new Quote(count, spent);
    }
}
