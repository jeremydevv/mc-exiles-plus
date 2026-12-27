package dev.jeremydevv.exilesplus.guide;

import com.google.gson.Gson;
import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Same fractional travel as the timer widgets. The map remains independent of the mine master switch. */
record MinimapLayout(boolean visible, boolean compact, boolean pins, double x, double y) {
    static final int HINT_SPACE = 12;
    static final MinimapLayout DEFAULT = new MinimapLayout(true, false, true, -1, -1);
    private static final Gson JSON = new Gson();

    MinimapLayout {
        if (!(x == -1 && y == -1 || x >= 0 && x <= 1 && y >= 0 && y <= 1))
            throw new IllegalArgumentException("Invalid minimap position");
    }

    MinimapLayout toggle() { return new MinimapLayout(!visible, compact, pins, x, y); }
    MinimapLayout resize() { return new MinimapLayout(visible, !compact, pins, x, y); }
    MinimapLayout togglePins() { return new MinimapLayout(visible, compact, !pins, x, y); }
    MinimapLayout resetPosition() { return new MinimapLayout(visible, compact, pins, -1, -1); }

    Box bounds(int width, int height) {
        int full = Math.clamp(Math.min(width / 4, height / 3), 44, 104);
        // At the smallest supported GUI heights allow four 24-pixel timer rows below us.
        full = Math.max(32, Math.min(full, height - 106 - HINT_SPACE));
        int side = compact ? Math.max(28, full * 9 / 13) : full;
        side = Math.min(side, Math.min(width, height));
        int dx = width - side, dy = height - side;
        return new Box(x < 0 ? Math.min(6, dx) : (int)Math.round(dx * x),
                y < 0 ? Math.min(6, dy) : (int)Math.round(dy * y), side, side);
    }

    /** The key hint travels with the map. At the lower edge place it above the saved square. */
    static Box footprint(Box map, int height) {
        if (map.bottom()+HINT_SPACE <= height) return new Box(map.x(), map.y(), map.w(), map.h()+HINT_SPACE);
        if (map.y() >= HINT_SPACE) return new Box(map.x(), map.y()-HINT_SPACE, map.w(), map.h()+HINT_SPACE);
        return map;
    }

    MinimapLayout move(int left, int top, int width, int height) {
        var size = bounds(width, height);
        return new MinimapLayout(visible, compact, pins,
                fraction(left, width - size.w(), x), fraction(top, height - size.h(), y));
    }

    private static double fraction(int pixel, int travel, double previous) {
        return travel == 0 ? Math.max(0, previous) : Math.clamp(pixel / (double)travel, 0, 1);
    }

    static MinimapLayout load(Path file) {
        try {
            if (Files.isRegularFile(file) && Files.size(file) <= 4096) {
                var value = com.google.gson.JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                for (String flag : new String[]{"visible", "compact", "pins"})
                    if (!value.has(flag) || !value.getAsJsonPrimitive(flag).isBoolean()) return DEFAULT;
                if (value.has("x") && value.getAsJsonPrimitive("x").isNumber()
                        && value.has("y") && value.getAsJsonPrimitive("y").isNumber())
                    return JSON.fromJson(value, MinimapLayout.class);
            }
        } catch (IOException | RuntimeException invalid) { /* An invalid local setting should never break rendering. */ }
        return DEFAULT;
    }

    void save(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = Files.createTempFile(file.getParent(), "minimap-", ".tmp");
        try {
            Files.writeString(tmp, JSON.toJson(this) + "\n");
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
