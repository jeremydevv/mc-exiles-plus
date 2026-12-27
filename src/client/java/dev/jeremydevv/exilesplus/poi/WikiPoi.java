package dev.jeremydevv.exilesplus.poi;

import java.util.Locale;
import java.util.regex.Pattern;

/** Immutable public location. Keep the original map name for browser selection matching. */
public record WikiPoi(String id, String name, String layer, String icon, double x, double y, double z,
                      String type, String sub, Schedule schedule) {
    /** The map publishes the opening epoch in milliseconds and both intervals in minutes. */
    public record Schedule(long start, int open, int closed) {
        public Schedule {
            if (start < 1_000_000_000_000L || start > 4_102_444_800_000L || open < 1 || open > 1440
                    || closed < 1 || closed > 10080) throw new IllegalArgumentException("Invalid mine schedule");
        }
    }

    public WikiPoi(String id, String name, String layer, String icon, double x, double y, double z,
                   String type, String sub) {
        this(id, name, layer, icon, x, y, z, type, sub, null);
    }
    private static final Pattern ID = Pattern.compile("[a-zA-Z0-9_:.@,+-]{1,128}");
    private static final Pattern KEY = Pattern.compile("[a-z0-9_-]{1,40}");

    public WikiPoi {
        if (!ID.matcher(id).matches() || !KEY.matcher(layer).matches() || !KEY.matcher(icon).matches()
                || !validText(name, 96) || name.isBlank() || !validText(type, 64) || !validText(sub, 160)
                || !(Math.abs(x) <= 30_000_000 && Math.abs(z) <= 30_000_000 && Math.abs(y) <= 2048)) {
            throw new IllegalArgumentException("Invalid world map point");
        }
    }

    private static boolean validText(String text, int limit) {
        return text.length() <= limit && text.codePoints().noneMatch(c -> Character.isISOControl(c) || c == 0xa7);
    }

    public String label() {
        return !sub.isBlank() && name.charAt(0) == '?' ? sub : name;
    }

    public boolean matches(String foldedQuery) {
        return foldedQuery.isBlank() || (name + " " + type + " " + sub + " " + layer)
                .toLowerCase(Locale.ROOT).contains(foldedQuery);
    }

    public double distanceSquared(double px, double py, double pz) {
        double dx = x - px, dy = y - py, dz = z - pz;
        return dx * dx + dy * dy + dz * dz;
    }
}
