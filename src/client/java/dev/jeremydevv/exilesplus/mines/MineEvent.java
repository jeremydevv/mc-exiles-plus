package dev.jeremydevv.exilesplus.mines;

public enum MineEvent {
    // Offline snapshot of the official wiki's map schedule, in Unix milliseconds.
    LAKESIDE("Lakeside Grotto", 1, 1_776_211_200_000L, 270),
    OCEANIC("Oceanic Cavern", 7, 1_776_215_700_000L, 270),
    ANUBIS("Lair of Anubis", 14, 1_776_220_200_000L, 270),
    MAGMA("Magma Chamber", 21, 1_776_224_700_000L, 270),
    WARDEN("Warden's Sanctum", 28, 1_776_213_000_000L, 510),
    DEPTHS("Depths of Despair", 35, 1_776_229_200_000L, 510),
    MILLENNIUM("Millennium Mine", "millennium-mine", "P4 · Sat or Sun, noon–3 PM NY · 60m max or 5% left"),
    DEADLANDS("Deadlands", "deadlands", "P5 · Pits rotate at :00 and :30 · Refill at 40% mined"),
    ECHO("Echo Mine", "echo-mine", "P10 · Island shifts after 4m or 60% mined"),
    SHIMMER("Shimmer Mines", "shimmer-mines", "P15 · Basic color 3–6m · Mixed color 4–8m"),
    DELVE("Delve", "delve", "P8+ · Monsters respawn 10s after a kill · Refill at 70%"),
    MUTATION("Mutation Mine", "mutation-mine", "P5 · 1,000 gems every 18s, even while idle"),
    ENIGMA("Enigma Mine", "enigma-mine", "P18 · Monsters respawn 10s after a kill · Reset at 70%");

    private final String title;
    private final String wikiSlug;
    private final String rule;
    final long startMs;
    final int closedMinutes;

    MineEvent(String title, int prestige, long startMs, int closedMinutes) {
        this.title = title;
        this.wikiSlug = "elder-mines";
        this.rule = "P" + prestige + " · Open 30m every " + (closedMinutes + 30) / 60 + "h";
        this.startMs = startMs;
        this.closedMinutes = closedMinutes;
    }

    MineEvent(String title, String wikiSlug, String rule) {
        this.title = title;
        this.wikiSlug = wikiSlug;
        this.rule = rule;
        this.startMs = 0;
        this.closedMinutes = 0;
    }

    public String title() { return title; }
    public String wikiSlug() { return wikiSlug; }
    public String rule() { return rule; }
    public boolean elder() { return closedMinutes > 0; }

    public String mapId() {
        return switch (this) {
            case LAKESIDE -> "elder:prestige-1";
            case OCEANIC -> "elder:prestige-3";
            case ANUBIS -> "elder:prestige-5";
            case MAGMA -> "elder:prestige-7";
            case WARDEN -> "elder:prestige-24";
            case DEPTHS -> "elder:prestige-30";
            default -> null;
        };
    }

}
