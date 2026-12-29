package dev.jeremydevv.exilesplus.items;

import dev.jeremydevv.exilesplus.items.ItemCatalog.Span;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;

/** Relative coordinates for drawing and hit testing the same wrapped wiki paragraph. */
final class ItemGuideParagraph {
    record Fragment(String text, String path, int x, int y, int width, boolean icon) {}
    record Layout(List<Fragment> fragments, int height) {}

    private static final Pattern ICON_PATH = Pattern.compile("/wiki/(?:items|npcs|mobs)/.+");
    private static final Pattern WORD = Pattern.compile("(\\R)|[^\\S\\r\\n]*\\S+|[^\\S\\r\\n]+");

    private ItemGuideParagraph() {}

    static Layout layout(List<Span> spans, int width, int lineHeight, int iconWidth, ToIntFunction<String> measure) {
        // Find breaks in the complete prose so punctuation stays with the preceding link.
        var text = new StringBuilder();
        var ends = new int[spans.size()];
        var icons = new int[spans.size()];
        for (int i = 0; i < spans.size(); i++) {
            Span span = spans.get(i);
            icons[i] = ICON_PATH.matcher(span.path()).matches() && !span.text().isBlank()
                    ? text.length() + span.text().length() - span.text().stripLeading().length() : -1;
            text.append(span.text());
            ends[i] = text.length();
        }

        var fragments = new ArrayList<Fragment>();
        var words = WORD.matcher(text);
        int x = 0, y = 0, index = 0;
        while (words.find()) {
            int start = words.start(), end = words.end();
            if (words.group(1) != null) {
                x = 0;
                y += lineHeight;
                continue;
            }
            int wordWidth = 0;
            for (int i = index, pos = start; pos < end; i++) {
                int limit = Math.min(ends[i], end);
                if (pos >= limit) continue;
                wordWidth += measure.applyAsInt(text.substring(pos, limit));
                if (icons[i] >= pos && icons[i] < limit) wordWidth += iconWidth;
                pos = limit;
            }
            if (x > 0 && x + wordWidth > width) {
                x = 0;
                y += lineHeight;
            }
            if (x == 0) {
                while (start < end && Character.isWhitespace(text.charAt(start))) start++;
            }
            while (start < end) {
                while (ends[index] <= start) index++;
                int limit = Math.min(ends[index], end);
                String path = spans.get(index).path();
                if (icons[index] > start) limit = Math.min(limit, icons[index]);
                boolean icon = icons[index] == start && iconWidth < width;
                int inset = icon ? iconWidth : 0;
                int stop = limit;
                while (stop > start && inset + measure.applyAsInt(text.substring(start, stop)) > width - x) {
                    stop = text.offsetByCodePoints(stop, -1);
                }
                if (stop == start && x > 0) {
                    x = 0;
                    y += lineHeight;
                    continue;
                }
                if (stop == start) {
                    stop = text.offsetByCodePoints(start, 1);
                    icon = false;
                    inset = 0;
                }
                String part = text.substring(start, stop);
                int occupied = inset + measure.applyAsInt(part);
                if (!icon && !fragments.isEmpty() && fragments.getLast().y() == y
                        && fragments.getLast().path().equals(path)) {
                    Fragment previous = fragments.removeLast();
                    fragments.add(new Fragment(previous.text() + part, path, previous.x(), y,
                            previous.width() + occupied, previous.icon()));
                } else {
                    fragments.add(new Fragment(part, path, x, y, occupied, icon));
                }
                x += occupied;
                start = stop;
            }
        }
        return new Layout(List.copyOf(fragments), text.isEmpty() ? 0 : y + lineHeight);
    }
}
