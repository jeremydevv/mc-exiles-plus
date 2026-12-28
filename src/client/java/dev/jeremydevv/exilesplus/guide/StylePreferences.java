package dev.jeremydevv.exilesplus.guide;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Coalesce slider drags. One short-lived file worker, no listener retained after a local reload. */
final class StylePreferences {
    private static final Gson JSON = new Gson();
    private final Path file;
    private final AtomicReference<GuideStyle> value = new AtomicReference<>(GuideStyle.DEFAULT);
    private final AtomicBoolean busy = new AtomicBoolean();
    private volatile GuideStyle synced = GuideStyle.DEFAULT;
    private volatile boolean problem;
    private volatile boolean loaded;
    private String lastRead;
    private int cooldown;

    StylePreferences(Path folder) { file = folder.resolve("config/exiles-plus/appearance.json"); }
    boolean problem() { return problem; }
    boolean loaded() { return loaded; }
    GuideStyle get() { return value.get(); }
    void change(GuideStyle next) {
        value.set(next);
        cooldown = 5;
    }
    void tick() {
        if (--cooldown <= 0) flush();
    }

    void flush() {
        if (!busy.compareAndSet(false, true)) return;
        cooldown = 40;
        Thread.ofVirtual().name("Exiles+ appearance").start(() -> {
            try { sync(); }
            finally { busy.set(false); }
        });
    }

    void sync() {
        try {
            GuideStyle current = get();
            if (current != synced || !Files.isRegularFile(file)) {
                String data = JSON.toJson(current) + "\n";
                Files.createDirectories(file.getParent());
                Path tmp = Files.createTempFile(file.getParent(), "appearance-", ".tmp");
                try {
                    Files.writeString(tmp, data);
                    Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(tmp);
                }
                synced = current;
                lastRead = data;
            } else {
                if (Files.size(file) > 4096) throw new IOException("Appearance settings too large");
                String data = Files.readString(file);
                if (!data.equals(lastRead)) {
                    var root = JsonParser.parseString(data).getAsJsonObject();
                    if (!root.getAsJsonPrimitive("leadArrow").isBoolean()) throw new IOException("Invalid arrow setting");
                    if (!root.has("attackWarning")) root.addProperty("attackWarning", true);
                    if (!root.getAsJsonPrimitive("attackWarning").isBoolean()) throw new IOException("Invalid attack warning");
                    if (!root.has("turboWarning")) root.addProperty("turboWarning", true);
                    if (!root.getAsJsonPrimitive("turboWarning").isBoolean()) throw new IOException("Invalid Turbo warning");
                    if (!root.has("permanentTurboDismiss")) root.addProperty("permanentTurboDismiss", false);
                    if (!root.getAsJsonPrimitive("permanentTurboDismiss").isBoolean())
                        throw new IOException("Invalid Turbo dismissal");
                    if (!root.has("turboSnoozed")) root.addProperty("turboSnoozed", false);
                    if (!root.getAsJsonPrimitive("turboSnoozed").isBoolean()) throw new IOException("Invalid Turbo snooze");
                    if (!root.has("turboThreshold")) root.addProperty("turboThreshold", GuideStyle.DEFAULT_TURBO_THRESHOLD);
                    var threshold = root.getAsJsonPrimitive("turboThreshold");
                    if (!threshold.isNumber())
                        throw new IOException("Invalid Turbo threshold");
                    root.addProperty("turboThreshold", threshold.getAsBigDecimal().intValueExact());
                    GuideStyle next = JSON.fromJson(root, GuideStyle.class);
                    if (value.compareAndSet(current, next)) {
                        lastRead = data;
                        synced = next;
                    }
                }
            }
            problem = false;
        } catch (IOException | RuntimeException invalid) {
            problem = true;
        } finally {
            loaded = true;
        }
    }
}
