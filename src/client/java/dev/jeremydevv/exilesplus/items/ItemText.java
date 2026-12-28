package dev.jeremydevv.exilesplus.items;

import java.util.List;
import java.util.function.ToIntFunction;

/** The same two-line description is used on the item card and in inventory tooltips. */
final class ItemText {
    static final String MORE = "... More";

    private ItemText() {}

    static List<String> preview(String description, int width, ToIntFunction<String> measure) {
        String text = description.strip().replaceAll("\\s+", " ");
        if (text.isEmpty()) return List.of();
        if (measure.applyAsInt(text) <= width) return List.of(text);
        int end = lineEnd(text, width, measure);
        String first = text.substring(0, end).stripTrailing();
        String rest = text.substring(end).stripLeading();
        if (measure.applyAsInt(rest) <= width) return List.of(first, rest);
        int budget = width - measure.applyAsInt(" " + MORE);
        String last = rest.substring(0, lineEnd(rest, budget, measure)).stripTrailing();
        return List.of(first, last.isEmpty() ? MORE : last + " " + MORE);
    }

    private static int lineEnd(String text, int width, ToIntFunction<String> measure) {
        int low = 0;
        int high = text.codePointCount(0, text.length());
        while (low < high) {
            int mid = (low + high + 1) / 2;
            int end = text.offsetByCodePoints(0, mid);
            if (measure.applyAsInt(text.substring(0, end)) <= width) low = mid;
            else high = mid - 1;
        }
        int end = text.offsetByCodePoints(0, low);
        int space = text.lastIndexOf(' ', end);
        return space > 0 ? space : end;
    }

    static boolean truncated(List<String> preview) {
        return preview.size() == 2 && preview.getLast().endsWith(MORE);
    }
}
