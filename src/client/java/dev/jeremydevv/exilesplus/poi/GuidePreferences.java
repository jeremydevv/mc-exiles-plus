package dev.jeremydevv.exilesplus.poi;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;

/** Polling runs on a dedicated I/O worker. No client ticks touch the file system. */
public final class GuidePreferences {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path path;
    private final ScheduledExecutorService io;
    private final AtomicReference<GuideSettings> current = new AtomicReference<>(GuideSettings.DEFAULT);
    private String lastRead;
    private volatile boolean problem;

    public GuidePreferences(Path path, ScheduledExecutorService io) {
        this.path = path;
        this.io = io;
        io.scheduleWithFixedDelay(this::reload, 0, 2, TimeUnit.SECONDS);
    }

    public GuideSettings get() { return current.get(); }
    public boolean problem() { return problem; }

    public void change(UnaryOperator<GuideSettings> update) {
        var value = current.updateAndGet(update);
        io.execute(() -> save(value));
    }

    private void save(GuideSettings value) {
        if (current.get() != value) return;
        String contents = JSON.toJson(value) + "\n";
        try {
            LocalFiles.replace(path, contents);
            lastRead = contents;
            problem = false;
        } catch (IOException error) {
            problem = true;
        }
    }

    void reload() {
        GuideSettings previous = current.get();
        try {
            if (!Files.isRegularFile(path)) {
                save(previous);
                return;
            }
            String contents = LocalFiles.read(path, 512_000);
            if (contents.equals(lastRead)) return;
            var root = JsonParser.parseString(contents).getAsJsonObject();
            if (!root.getAsJsonPrimitive("markers").isBoolean() || !root.getAsJsonPrimitive("trail").isBoolean()
                    || !root.getAsJsonPrimitive("radius").isNumber()) throw new IllegalArgumentException();
            // Older versions allowed up to 4096 m. Preserve the other settings when lowering that limit.
            int radius = root.get("radius").getAsBigDecimal().intValueExact();
            boolean migrate = radius > GuideSettings.MAX_RADIUS && radius <= 4096;
            if (migrate) root.addProperty("radius", GuideSettings.MAX_RADIUS);
            if (!root.has("ghostCursorFix")) {
                root.addProperty("ghostCursorFix", GuideSettings.DEFAULT.ghostCursorFix());
                migrate = true;
            }
            if (!root.getAsJsonPrimitive("ghostCursorFix").isBoolean()) throw new IllegalArgumentException();
            GuideSettings loaded = JSON.fromJson(root, GuideSettings.class);
            // A menu click while the file was being read takes precedence.
            if (current.compareAndSet(previous, loaded)) {
                lastRead = contents;
                problem = false;
                if (migrate) save(loaded);
            }
        } catch (IOException | RuntimeException error) {
            lastRead = null;
            problem = true;
        }
    }
}
