package dev.jeremydevv.exilesplus.poi;

import java.util.HashSet;
import java.util.Set;

/** Settings are immutable so a single UI action can replace them in one step. */
public record GuideSettings(boolean markers, boolean trail, int radius,
                            Set<String> hiddenLayers, Set<String> hiddenPoints, OpeningMode openings,
                            boolean ghostCursorFix) {
    public enum OpeningMode {
        REEL("Reel"), SUMMARY("Summary"), OFF("Off");

        public final String label;
        OpeningMode(String label) { this.label = label; }
    }

    public GuideSettings(boolean markers, boolean trail, int radius, Set<String> hiddenLayers, Set<String> hiddenPoints) {
        this(markers, trail, radius, hiddenLayers, hiddenPoints, OpeningMode.REEL, true);
    }

    public GuideSettings(boolean markers, boolean trail, int radius, Set<String> hiddenLayers,
                         Set<String> hiddenPoints, OpeningMode openings) {
        this(markers, trail, radius, hiddenLayers, hiddenPoints, openings, true);
    }

    public static final int MAX_RADIUS = 300;
    public static final GuideSettings DEFAULT = new GuideSettings(true, true, 150, Set.of(), Set.of());

    public GuideSettings {
        if (radius < 16 || radius > MAX_RADIUS) throw new IllegalArgumentException("Marker radius must be 16–300 m");
        if (openings == null) openings = OpeningMode.REEL; // Existing settings predate loot openings.
        hiddenLayers = Set.copyOf(hiddenLayers);
        hiddenPoints = Set.copyOf(hiddenPoints);
    }

    public boolean includes(WikiPoi point) {
        return !hiddenLayers.contains(point.layer()) && !hiddenPoints.contains(point.id());
    }

    public GuideSettings toggleGhostCursorFix() {
        return new GuideSettings(markers, trail, radius, hiddenLayers, hiddenPoints, openings, !ghostCursorFix);
    }

    public GuideSettings toggleMarkers() {
        return new GuideSettings(!markers, trail, radius, hiddenLayers, hiddenPoints, openings, ghostCursorFix);
    }

    public GuideSettings toggleTrail() {
        return new GuideSettings(markers, !trail, radius, hiddenLayers, hiddenPoints, openings, ghostCursorFix);
    }

    public GuideSettings cycleOpenings() {
        OpeningMode next = switch (openings) {
            case REEL -> OpeningMode.SUMMARY;
            case SUMMARY -> OpeningMode.OFF;
            case OFF -> OpeningMode.REEL;
        };
        return new GuideSettings(markers, trail, radius, hiddenLayers, hiddenPoints, next, ghostCursorFix);
    }

    public GuideSettings cycleRadius() {
        int value = radius < 75 ? 75 : radius < 150 ? 150 : radius < MAX_RADIUS ? MAX_RADIUS : 50;
        return new GuideSettings(markers, trail, value, hiddenLayers, hiddenPoints, openings, ghostCursorFix);
    }

    public GuideSettings toggleLayer(String layer) {
        return new GuideSettings(markers, trail, radius, toggle(hiddenLayers, layer), hiddenPoints, openings, ghostCursorFix);
    }

    public GuideSettings togglePoint(String id) {
        return new GuideSettings(markers, trail, radius, hiddenLayers, toggle(hiddenPoints, id), openings, ghostCursorFix);
    }

    private static Set<String> toggle(Set<String> previous, String key) {
        var copy = new HashSet<>(previous);
        if (!copy.remove(key)) copy.add(key);
        return copy;
    }
}
