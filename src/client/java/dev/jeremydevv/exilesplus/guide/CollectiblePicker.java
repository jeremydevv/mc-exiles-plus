package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.guide.CollectibleBrowser.Filter;
import dev.jeremydevv.exilesplus.guide.CollectibleBrowser.Order;
import dev.jeremydevv.exilesplus.guide.CollectibleBrowser.State;
import dev.jeremydevv.exilesplus.guide.CollectibleLayout.Field;
import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import dev.jeremydevv.exilesplus.poi.CollectibleKind;
import dev.jeremydevv.exilesplus.poi.CollectibleKind.Region;
import dev.jeremydevv.exilesplus.poi.Collectibles;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

/** A picker is built on demand. Every option supplies a complete, mutually consistent filter. */
final class CollectiblePicker {
    record Option(Filter filter, String label, String progress, String context, int color) {
        String description() {
            return label + (progress.isEmpty() ? "" : " " + progress + " found") + (context.isEmpty() ? "" : " " + context);
        }
    }

    final Field field;
    final List<Option> options;
    final int capacity, checked;
    int cursor, offset;

    CollectiblePicker(Field field, Filter filter, Collectibles data, int available) {
        this.field = field;
        var entries = new ArrayList<Option>();
        switch (field) {
            case BIOME -> {
                var counts = new EnumMap<Region, Integer>(Region.class);
                for (var item : data.entries()) counts.merge(item.kind().region, 1, Integer::sum);
                for (var r : Region.values()) {
                    int known = r == Region.ALL ? data.entries().size() : counts.getOrDefault(r, 0);
                    String label = CollectibleBrowser.title(r);
                    if (r == Region.SPAWN || r == Region.SWAMP) label += " · " + CollectibleBrowser.subtitle(r);
                    String progress = data.ready() ? data.count(r) + "/" + r.total : "";
                    entries.add(new Option(filter.biome(r), label, progress, CollectibleBrowser.pins(known), CollectibleArt.tone(r)));
                }
            }
            case TYPE -> {
                var counts = new EnumMap<CollectibleKind, Integer>(CollectibleKind.class);
                for (var item : data.entries()) counts.merge(item.kind(), 1, Integer::sum);
                entries.add(new Option(filter.type(null), "All types", "", CollectibleBrowser.title(filter.biome()), WHITE));
                for (var kind : CollectibleKind.values()) {
                    if (!filter.biome().includes(kind.region)) continue;
                    // The all-biomes shortcut is for routable types. Each biome also lists its unmapped types.
                    int pins = counts.getOrDefault(kind, 0);
                    if (filter.biome() == Region.ALL && pins == 0 && data.count(kind) == 0) continue;
                    String context = filter.biome() == Region.ALL ? CollectibleBrowser.shortBiome(kind.region) : CollectibleBrowser.pins(pins);
                    String progress = data.ready() ? data.count(kind) + "/" + kind.total : "";
                    entries.add(new Option(filter.type(kind), kind.title, progress, context, CollectibleArt.typeTone(kind)));
                }
            }
            case STATE -> {
                for (var state : State.values())
                    entries.add(new Option(filter.state(state), state.label, "", "", state == State.FOUND ? MINT : WHITE));
            }
            case ORDER -> {
                for (var order : Order.values()) entries.add(new Option(filter.order(order), order.label, "", "", WHITE));
            }
        }
        options = List.copyOf(entries);
        capacity = Math.min(available, options.size());
        int selected = 0;
        for (int i = 0; i < options.size(); i++) if (options.get(i).filter.equals(filter)) selected = i;
        checked = selected;
        focus(selected);
    }

    void focus(int index) {
        cursor = Math.floorMod(index, options.size());
        offset = Math.clamp(offset, Math.max(0, cursor - capacity + 1), Math.min(cursor, options.size() - capacity));
    }

    void scroll(int direction) {
        offset = Math.clamp(offset + direction, 0, options.size() - capacity);
        cursor = Math.clamp(cursor, offset, offset + capacity - 1);
    }

    Option at(int slot) { return options.get(offset + slot); }

    void draw(MenuArt a, Box box, int slot, boolean hot) {
        var entry = at(slot);
        boolean current = offset + slot == checked;
        a.rect(box, hot ? 0xff43514e : current ? 0xff34413b : 0xff222a2a);
        if (current) MenuIcon.CHECK.draw(a, box.x() + 10, box.cy(), 1, MINT);
        int end = box.right() - 9;
        int limit = end;
        if (!entry.context.isEmpty()) {
            a.right(entry.context, end, box.cy(), MUTED);
            limit -= a.width(entry.context) + 7;
        }
        if (!entry.progress.isEmpty()) {
            // Keep the totals aligned regardless of whether the final column says "1 pin" or "103 pins".
            int column = Math.min(limit, end - 58);
            a.right(entry.progress, column, box.cy(), SILVER);
            limit = column - a.width(entry.progress) - 7;
        }
        a.text(a.fit(entry.label, limit - box.x() - 19), box.x() + 19, box.cy(), entry.color);
    }

    void scrollbar(MenuArt a, Box box) {
        int n = options.size();
        if (n <= capacity) return;
        int h = box.h() - 4;
        int top = box.y() + 2 + h * offset / n;
        int bottom = box.y() + 2 + h * (offset + capacity) / n;
        a.fill(box.right() - 4, top, box.right() - 2, bottom, MINT);
    }
}
