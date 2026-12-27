package dev.jeremydevv.exilesplus.counters;

import java.util.Locale;

enum ObjectiveItem {
    WEATHERED(CounterKind.MAP, "Weathered"),
    STANDARD(CounterKind.MAP, "Standard"),
    LUXURY(CounterKind.MAP, "Luxury"),
    DEADLANDS(CounterKind.MAP, "Deadlands"),
    ELDER(CounterKind.MAP, "Elder"),
    JEWELLER(CounterKind.CONTRACT, "Jeweller"),
    STONECUTTER(CounterKind.CONTRACT, "Stonecutter"),
    SCHOLAR(CounterKind.CONTRACT, "Scholar");

    static final ObjectiveItem[] ALL = values();
    final CounterKind kind;
    final String label;
    private final String name;
    private final String model;

    ObjectiveItem(CounterKind kind, String label) {
        this.kind = kind;
        this.label = label;
        name = label.toLowerCase(Locale.ROOT) + (kind == CounterKind.MAP ? " treasure map" : "'s mining contract");
        model = "nexo:" + name.replace("'", "").replace(' ', '_');
    }

    static ObjectiveItem identify(String model, String name) {
        for (var item : ALL) {
            if (item.model.equals(model)) return item;
        }
        String plain = ObjectiveProgress.plain(name).replace('’', '\'');
        for (var item : ALL) {
            if (item.name.equals(plain)) return item;
        }
        return null;
    }
}
