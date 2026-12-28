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
            assertFalse(preferences.get().showBlockedAds());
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
    void blockedAdDisplayIsOptInAndSurvivesOtherEdits() {
        var path = directory.resolve("chat.json");
        try (var files = Executors.newSingleThreadScheduledExecutor()) {
            var preferences = new ChatPreferences(path, files);
            assertFalse(preferences.get().showBlockedAds());
            preferences.change(ChatSettings::toggleShowBlockedAds);
            assertFalse(preferences.get().filtering());
            preferences.change(value -> value.toggleAds().toggle(ChatCategory.PUBLIC).withPhrases(List.of("ore")));
            preferences.change(ChatSettings::toggleAds);
        }
        try (var files = Executors.newSingleThreadScheduledExecutor()) {
            var restored = new ChatPreferences(path, files);
            assertFalse(restored.get().muteAds());
            assertTrue(restored.get().showBlockedAds());
            assertTrue(restored.get().toggleAds().showBlockedAds());
        }
    }

    @Test
    void blockedAdCountPersistsIndependentlyOfSettingsAndIsProfileLocal() throws Exception {
        var path = directory.resolve("chat.json");
        try (var files = Executors.newSingleThreadScheduledExecutor()) {
            var preferences = new ChatPreferences(path, files);
            assertEquals(0, preferences.adsBlocked());
            for (int i = 0; i < 100; i++) preferences.recordBlockedAd();
            preferences.change(ChatSettings::toggleAds);
            assertEquals(100, preferences.adsBlocked());
        }
        try (var files = Executors.newSingleThreadScheduledExecutor()) {
            var restored = new ChatPreferences(path, files);
            assertEquals(100, restored.adsBlocked());
            restored.change(ChatSettings::toggleShowBlockedAds);
            restored.recordBlockedAd();
            assertEquals(0, new ChatPreferences(directory.resolve("other/chat.json"), files).adsBlocked());
        }
        assertEquals("101", Files.readString(directory.resolve("ads-blocked.txt")).strip());
        assertFalse(Files.readString(path).contains("101"));
    }

    @Test
    void invalidCounterIsPreservedWithoutBlockingSettings() throws Exception {
        var counter = directory.resolve("ads-blocked.txt");
        Files.writeString(counter, "-1");
        try (var files = Executors.newSingleThreadScheduledExecutor()) {
            var preferences = new ChatPreferences(directory.resolve("chat.json"), files);
            preferences.recordBlockedAd();
            preferences.change(ChatSettings::toggleAds);
            files.submit(() -> {}).get(5, TimeUnit.SECONDS);
            assertTrue(preferences.problem());
            assertEquals("-1", Files.readString(counter));
            assertTrue(Files.readString(directory.resolve("chat.json")).contains("true"));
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
