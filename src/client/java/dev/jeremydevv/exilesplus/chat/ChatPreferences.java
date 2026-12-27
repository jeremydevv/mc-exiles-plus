package dev.jeremydevv.exilesplus.chat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.Strictness;
import dev.jeremydevv.exilesplus.poi.LocalFiles;
import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.UnaryOperator;

public final class ChatPreferences {
    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT)
            .setPrettyPrinting().create();
    private final Object writeLock = new Object();
    private final Path path;
    private final ScheduledExecutorService files;
    private volatile ChatSettings current = ChatSettings.DEFAULT;
    private volatile boolean problem;
    private final boolean loaded;

    public ChatPreferences(Path path, ScheduledExecutorService files) {
        this.path = path.toAbsolutePath();
        this.files = files;
        loaded = load();
    }

    public ChatSettings get() { return current; }
    public boolean problem() { return problem; }

    public synchronized void change(UnaryOperator<ChatSettings> update) {
        current = java.util.Objects.requireNonNull(update.apply(current));
        files.execute(this::save);
    }

    // Read once before exposing the settings so the first edit includes every saved option.
    private boolean load() {
        try {
            current = read();
            return true;
        } catch (IOException | RuntimeException error) {
            // Keep the original file intact until the user repairs it.
            problem = true;
            return false;
        }
    }

    private void save() {
        synchronized (writeLock) {
            writeCurrent();
        }
    }

    private void writeCurrent() {
        if (!loaded) return;
        try {
            LocalFiles.replace(path, JSON.toJson(current) + "\n");
            problem = false;
        } catch (IOException error) {
            problem = true;
        }
    }

    private ChatSettings read() throws IOException {
        String contents;
        try {
            contents = LocalFiles.read(path, 64_000);
        } catch (NoSuchFileException missing) {
            return ChatSettings.DEFAULT;
        }
        var root = JSON.fromJson(contents, JsonObject.class);
        var ads = root.getAsJsonPrimitive("muteAds");
        if (!ads.isBoolean()) throw new IllegalArgumentException();
        var hidden = EnumSet.noneOf(ChatCategory.class);
        for (var item : root.getAsJsonArray("hidden")) {
            hidden.add(ChatCategory.valueOf(item.getAsString()));
        }
        var phrases = new ArrayList<String>();
        for (var item : root.getAsJsonArray("phrases")) {
            if (!item.getAsJsonPrimitive().isString()) throw new IllegalArgumentException();
            phrases.add(item.getAsString());
        }
        return new ChatSettings(ads.getAsBoolean(), hidden, phrases);
    }
}
