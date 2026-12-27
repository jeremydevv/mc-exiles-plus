package dev.jeremydevv.exilesplus.mines;

import dev.jeremydevv.exilesplus.counters.CounterKind;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

public final class MineLayout {
    public record Bounds(int x, int y, int width, int height) {
        public boolean contains(double px, double py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    private static final class Widget {
        boolean visible;
        boolean compact;
        // Fraction of the available travel, so both edges stay anchored after resizing.
        double x = -1;
        double y = -1;
    }

    private static final String[] COUNTER_KEYS = java.util.Arrays.stream(CounterKind.values())
            .map(kind -> "counter." + kind.name()).toArray(String[]::new);

    private static final String PICKAXE = "pickaxe";
    private static final String COMBAT = "combat";
    private final Map<String, Widget> widgets = new HashMap<>();
    private final Path file;
    private boolean enabled;
    private int revision;

    public int revision() { return revision; }

    public MineLayout() {
        this(null);
    }

    private MineLayout(Path file) {
        this.file = file;
        reset();
    }

    public void reset() {
        revision++;
        enabled = true;
        widgets.put(COMBAT, new Widget());
        var pickaxe = new Widget();
        pickaxe.visible = true;
        widgets.put(PICKAXE, pickaxe);
        for (MineEvent event : MineEvent.values()) {
            Widget widget = new Widget();
            widget.visible = event.elder() || event == MineEvent.MILLENNIUM || event == MineEvent.DEADLANDS;
            widgets.put(event.name(), widget);
        }
        for (CounterKind kind : CounterKind.values()) {
            Widget widget = new Widget();
            widget.visible = true;
            widgets.put(counterKey(kind), widget);
        }
    }

    private static String counterKey(CounterKind kind) {
        return COUNTER_KEYS[kind.ordinal()];
    }

    public boolean positioned(CounterKind kind) { return widgets.get(counterKey(kind)).x >= 0; }
    public boolean visible(CounterKind kind) { return widgets.get(counterKey(kind)).visible; }
    public void setVisible(CounterKind kind, boolean visible) { revision++; widgets.get(counterKey(kind)).visible = visible; }

    public static final int WIDE_COUNTER = 190;

    public static int counterPitch(int width) {
        return width >= WIDE_COUNTER ? 13 : width < 110 ? 27 : 24;
    }

    public Bounds counterBounds(CounterKind kind, int screenWidth, int screenHeight, int rows, int defaultX, int defaultY) {
        Widget widget = widgets.get(counterKey(kind));
        // Leave a strip between the minimap and the right timer stack at small GUI scales.
        int width = screenWidth >= 540 ? WIDE_COUNTER : Math.min(screenWidth, Math.clamp(screenWidth - 236, 84, 136));
        int height = Math.min(screenHeight, 17 + counterPitch(width) * Math.max(1, rows));
        int maxX = screenWidth - width;
        int maxY = screenHeight - height;
        if (widget.x >= 0) {
            return new Bounds((int) Math.round(widget.x * maxX), (int) Math.round(widget.y * maxY), width, height);
        }
        return new Bounds(Math.clamp(defaultX, 0, maxX), Math.clamp(defaultY, 0, maxY), width, height);
    }

    public void move(CounterKind kind, int x, int y, int screenWidth, int screenHeight, int rows) {
        revision++;
        move(widgets.get(counterKey(kind)), x, y, screenWidth, screenHeight,
                counterBounds(kind, screenWidth, screenHeight, rows, 0, 0));
    }

    public void resetPosition(CounterKind kind) {
        revision++;
        resetPosition(widgets.get(counterKey(kind)));
    }

    public boolean pickaxeVisible() { return widgets.get(PICKAXE).visible; }
    public boolean pickaxePositioned() { return widgets.get(PICKAXE).x >= 0; }

    public void setPickaxeVisible(boolean visible) {
        revision++;
        widgets.get(PICKAXE).visible = visible;
    }

    public Bounds pickaxeBounds(int screenWidth, int screenHeight, int rows) {
        var widget = widgets.get(PICKAXE);
        int width = Math.min(150, screenWidth);
        int height = Math.min(31 + 14 * Math.clamp(rows, 1, 8), screenHeight);
        int maxX = screenWidth - width, maxY = screenHeight - height;
        if (widget.x >= 0) {
            return new Bounds((int) Math.round(widget.x * maxX), (int) Math.round(widget.y * maxY), width, height);
        }
        return new Bounds(Math.min(6, maxX), Math.max(0, maxY - 64), width, height);
    }

    public void movePickaxe(int x, int y, int screenWidth, int screenHeight, int rows) {
        revision++;
        move(widgets.get(PICKAXE), x, y, screenWidth, screenHeight, pickaxeBounds(screenWidth, screenHeight, rows));
    }

    public void resetPickaxePosition() {
        revision++;
        resetPosition(widgets.get(PICKAXE));
    }

    public Bounds combatBounds(int screenWidth, int screenHeight) {
        var widget = widgets.get(COMBAT);
        int width = Math.min(84, screenWidth), height = Math.min(16, screenHeight);
        int maxX = screenWidth - width, maxY = screenHeight - height;
        if (widget.x >= 0) {
            return new Bounds((int) Math.round(widget.x * maxX), (int) Math.round(widget.y * maxY), width, height);
        }
        // Keep the default banner between the top-left map and the right-hand timer stack.
        int left = Math.min(104, screenWidth / 4) + 10;
        int right = maxX - 146;
        // A narrow center column needs its full height for the two objective counters.
        if (screenWidth < 340 && screenHeight >= 240) {
            return new Bounds(6, screenHeight - 64 - height, width, height);
        }
        int x = left <= right ? Math.clamp(maxX / 2, left, right) : maxX / 2;
        return new Bounds(x, Math.min(6, maxY), width, height);
    }

    public void moveCombat(int x, int y, int screenWidth, int screenHeight) {
        revision++;
        move(widgets.get(COMBAT), x, y, screenWidth, screenHeight, combatBounds(screenWidth, screenHeight));
    }

    public void resetCombatPosition() {
        revision++;
        resetPosition(widgets.get(COMBAT));
    }

    public boolean enabled() { return enabled; }
    public void setEnabled(boolean enabled) { revision++; this.enabled = enabled; }
    public boolean visible(MineEvent event) { return widgets.get(event.name()).visible; }
    public void setVisible(MineEvent event, boolean visible) { revision++; widgets.get(event.name()).visible = visible; }
    public boolean compact(MineEvent event) { return widgets.get(event.name()).compact; }
    public void setCompact(MineEvent event, boolean compact) { revision++; widgets.get(event.name()).compact = compact; }

    public Bounds bounds(MineEvent event, int screenWidth, int screenHeight) {
        return bounds(event, screenWidth, screenHeight, 0);
    }

    /** Reserve the top of the left stack without touching positions the player has saved. */
    public Bounds bounds(MineEvent event, int screenWidth, int screenHeight, int leftInset) {
        Widget widget = widgets.get(event.name());
        int width = Math.clamp(screenWidth, 0, widget.compact ? 126 : 136);
        int height = Math.clamp(screenHeight, 0, widget.compact ? 14 : 24);
        int maxX = screenWidth - width;
        int maxY = screenHeight - height;
        if (widget.x >= 0) {
            return new Bounds((int) Math.round(widget.x * maxX), (int) Math.round(widget.y * maxY), width, height);
        }
        // Leave room for the hotbar, health, hunger and mount indicators.
        int rows = Math.max(1, (screenHeight - 64) / 28);
        // Two stacks of four still fit at 150px with 54px left for the hotbar.
        boolean tight = rows < 4;
        if (tight) rows = Math.clamp(screenHeight / 24, 1, 4);
        int column = event.ordinal() / rows;
        // Use the opposite edge for the second stack and keep the crosshair clear on small screens.
        int x = column % 2 == 0 ? maxX - 6 - column / 2 * 140 : 6 + column / 2 * 140;
        int y = (tight ? 0 : 6) + event.ordinal() % rows * (tight ? 24 : 28);
        if (column == 1 && leftInset > 0) {
            int pitch = Math.clamp((screenHeight - leftInset) / rows, 24, tight ? 24 : 28);
            y = leftInset + event.ordinal() % rows * pitch;
        }
        return new Bounds(Math.clamp(x, 0, maxX), Math.clamp(y, 0, maxY), width, height);
    }

    public void move(MineEvent event, int x, int y, int screenWidth, int screenHeight) {
        revision++;
        move(widgets.get(event.name()), x, y, screenWidth, screenHeight, bounds(event, screenWidth, screenHeight));
    }

    private static void move(Widget widget, int x, int y, int screenWidth, int screenHeight, Bounds bounds) {
        widget.x = fraction(x, screenWidth - bounds.width(), widget.x);
        widget.y = fraction(y, screenHeight - bounds.height(), widget.y);
    }

    public void resetPosition(MineEvent event) {
        revision++;
        resetPosition(widgets.get(event.name()));
    }

    private static void resetPosition(Widget widget) {
        widget.x = -1;
        widget.y = -1;
    }

    private static double fraction(int position, int travel, double previous) {
        if (travel == 0) return Math.max(0, previous);
        return Math.clamp((double) position / travel, 0, 1);
    }

    public static MineLayout load(Path gameDirectory) {
        MineLayout layout = new MineLayout(gameDirectory.resolve("config/exiles-plus/mines.properties"));
        Properties data = new Properties();
        try (var input = Files.newInputStream(layout.file)) {
            byte[] bytes = input.readNBytes(16385);
            if (bytes.length > 16384) return layout;
            data.load(new java.io.ByteArrayInputStream(bytes));
        } catch (IOException | IllegalArgumentException invalid) {
            return layout;
        }
        layout.enabled = !"false".equals(data.getProperty("enabled"));
        layout.widgets.forEach((name, widget) -> {
            String key = name + ".";
            String visible = data.getProperty(key + "visible");
            if ("true".equals(visible)) widget.visible = true;
            if ("false".equals(visible)) widget.visible = false;
            widget.compact = "true".equals(data.getProperty(key + "compact"));
            double x = coordinate(data.getProperty(key + "x"));
            double y = coordinate(data.getProperty(key + "y"));
            if (x >= 0 && y >= 0) {
                widget.x = x;
                widget.y = y;
            }
        });
        return layout;
    }

    private static double coordinate(String value) {
        if (value == null) return -1;
        try {
            double parsed = Double.parseDouble(value);
            return parsed >= 0 && parsed <= 1 ? parsed : -1;
        } catch (NumberFormatException invalid) {
            return -1;
        }
    }

    public boolean save() {
        if (file == null) return false;
        Properties data = new Properties();
        data.setProperty("enabled", Boolean.toString(enabled));
        widgets.forEach((name, widget) -> {
            String key = name + ".";
            if (!name.equals(COMBAT)) data.setProperty(key + "visible", Boolean.toString(widget.visible));
            if (!name.equals(COMBAT) && !name.equals(PICKAXE) && !name.startsWith("counter.")) data.setProperty(key + "compact", Boolean.toString(widget.compact));
            if (widget.x >= 0) {
                data.setProperty(key + "x", Double.toString(widget.x));
                data.setProperty(key + "y", Double.toString(widget.y));
            }
        });
        try {
            Files.createDirectories(file.getParent());
            Path temp = Files.createTempFile(file.getParent(), "mines-", ".tmp");
            try {
                try (var output = Files.newOutputStream(temp)) {
                    data.store(output, "Exiles+ mine countdowns");
                }
                try {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                }
                return true;
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException unavailable) {
            return false;
        }
    }
}
