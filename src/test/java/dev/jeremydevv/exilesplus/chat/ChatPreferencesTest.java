package dev.jeremydevv.exilesplus.chat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ChatPreferencesTest {
    @TempDir Path directory;

    @Test
    void persistsChangesAcrossSessions() throws Exception {
        var path = directory.resolve("chat.json");
        var category = ChatCategory.values()[0];
        try (var files = Executors.newSingleThreadScheduledExecutor()) {
            var preferences = new ChatPreferences(path, files);
            assertTrue(preferences.get().visible(category));
            assertFalse(preferences.get().filtering());
            preferences.change(ChatSettings::toggleAds);
            preferences.change(value -> value.toggle(category).withPhrases(List.of(" ore ", "ORE")));
        }
        try (var files = Executors.newSingleThreadScheduledExecutor()) {
            var preferences = new ChatPreferences(path, files);
            files.submit(() -> {}).get(5, TimeUnit.SECONDS);
            assertFalse(preferences.problem());
            assertTrue(preferences.get().muteAds());
            assertFalse(preferences.get().visible(category));
            assertEquals(List.of("ore"), preferences.get().phrases());
        }
    }

    @Test
    void immediateEditPreservesOtherSavedOptions() throws Exception {
        var path = directory.resolve("chat.json");
        Files.writeString(path, "{\"muteAds\":false,\"hidden\":[],\"phrases\":[\"ore\"]}");
        try (var files = Executors.newSingleThreadScheduledExecutor()) {
            var preferences = new ChatPreferences(path, files);
            preferences.change(ChatSettings::toggleAds);
            assertTrue(preferences.get().filtering());
            assertEquals(List.of("ore"), preferences.get().phrases());
        }
        try (var files = Executors.newSingleThreadScheduledExecutor()) {
            var restored = new ChatPreferences(path, files);
            assertTrue(restored.get().muteAds());
            assertEquals(List.of("ore"), restored.get().phrases());
        }
    }

    @Test
    void preservesMalformedFileEvenAfterChange() throws Exception {
        var path = directory.resolve("chat.json");
        String invalid = "{\"muteAds\":true,\"hidden\":[],\"phrases\":[42]}";
        Files.writeString(path, invalid);
        try (var files = Executors.newSingleThreadScheduledExecutor()) {
            var preferences = new ChatPreferences(path, files);
            preferences.change(ChatSettings::toggleAds);
            files.submit(() -> {}).get(5, TimeUnit.SECONDS);
            assertTrue(preferences.problem());
            assertTrue(preferences.get().muteAds());
            assertEquals(invalid, Files.readString(path));
        }
    }

    @Test
    void retriesAfterWriteFailure() throws Exception {
        var folder = directory.resolve("settings");
        var path = folder.resolve("chat.json");
        try (var files = Executors.newSingleThreadScheduledExecutor()) {
            var preferences = new ChatPreferences(path, files);
            files.submit(() -> {}).get(5, TimeUnit.SECONDS);
            Files.createFile(folder);
            preferences.change(ChatSettings::toggleAds);
            files.submit(() -> {}).get(5, TimeUnit.SECONDS);
            assertTrue(preferences.problem());
            Files.delete(folder);
            preferences.change(value -> value.withPhrases(List.of("ore")));
            files.submit(() -> {}).get(5, TimeUnit.SECONDS);
            assertFalse(preferences.problem());
            assertTrue(Files.readString(path).contains("ore"));
        }
    }

    @Test
    void matchesLiteralPhrasesAtWordBoundaries() {
        var settings = ChatSettings.DEFAULT.withPhrases(List.of("ore", "WTS +5"));
        assertTrue(settings.hidesPhrase("Selling ORE!"));
        assertTrue(settings.hidesPhrase("wts +5 pickaxe"));
        assertFalse(settings.hidesPhrase("before ores"));
        assertFalse(settings.hidesPhrase("WTS 555"));
    }
}
