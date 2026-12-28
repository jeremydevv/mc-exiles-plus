package dev.jeremydevv.exilesplus.poi;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PoiRepositoryTest {
    @TempDir Path dir;
    private static WikiPoi point(String id, int x) {
        return new WikiPoi(id, "Outpost", "safe", "camp-safe", x, 64.2, -3.5, "Safe Camp", "");
    }

    @Test void autoRefreshPublishesOnceAndKeepsLastGoodAcrossFailureAndRestart() {
        var tasks = new ArrayDeque<Runnable>();
        var now = new AtomicLong();
        var data = new AtomicReference<>(new PoiCatalog(List.of(point("one", 5))));
        Path cache = dir.resolve("places.json");
        var repo = new PoiRepository(cache, tasks::add, data::get, now::get);
        repo.updateIfDue();
        repo.refresh();
        assertEquals(1, tasks.size());
        tasks.remove().run();
        assertEquals(5, repo.view().catalog().get("one").x());

        data.set(new PoiCatalog(List.of(point("one", 15), point("two", 8))));
        now.set(Duration.ofMinutes(14).toNanos());
        repo.updateIfDue();
        assertTrue(tasks.isEmpty());
        now.set(Duration.ofMinutes(15).toNanos());
        repo.updateIfDue();
        tasks.remove().run();
        assertEquals(15, repo.view().catalog().get("one").x());
        assertEquals("two", repo.view().catalog().resolve(new PoiCatalog.Location("Outpost", 8, 64, -3)).id());

        data.set(PoiCatalog.EMPTY);
        repo.refresh();
        tasks.remove().run();
        assertEquals(PoiRepository.Status.OFFLINE, repo.view().status());
        assertEquals(2, repo.view().catalog().points().size());
        var offline = new PoiRepository(cache, Runnable::run, () -> { throw new IOException(); }, now::get);
        offline.updateIfDue();
        assertEquals(repo.view().catalog().points(), offline.view().catalog().points());
    }

    @Test void migratesLegacyRadiusWithoutResettingOtherPreferences() throws Exception {
        Path file = dir.resolve("guide.json");
        Files.writeString(file, """
                {"markers":false,"trail":false,"radius":600,"hiddenLayers":["mines"],"hiddenPoints":["one"]}
                """);
        try (var io = Executors.newSingleThreadScheduledExecutor()) {
            var prefs = new GuidePreferences(file, io);
            io.submit(prefs::reload).get();
            assertFalse(prefs.problem());
            assertEquals(new GuideSettings(false, false, 300, java.util.Set.of("mines"), java.util.Set.of("one")),
                    prefs.get());
            assertEquals(300, com.google.gson.JsonParser.parseString(Files.readString(file))
                    .getAsJsonObject().get("radius").getAsInt());
        }
    }

    @Test void ghostCursorFixDefaultsOnAndPersistsAcrossOtherChanges() throws Exception {
        Path file = dir.resolve("guide.json");
        Files.writeString(file, """
                {"markers":false,"trail":true,"radius":75,"hiddenLayers":[],"hiddenPoints":[],"openings":"OFF"}
                """);
        try (var io = Executors.newSingleThreadScheduledExecutor()) {
            var prefs = new GuidePreferences(file, io);
            io.submit(prefs::reload).get();
            assertTrue(prefs.get().ghostCursorFix());
            assertFalse(prefs.get().markers());
            assertEquals(GuideSettings.OpeningMode.OFF, prefs.get().openings());
            prefs.change(p -> p.toggleGhostCursorFix().toggleMarkers().toggleTrail().cycleRadius()
                    .toggleLayer("mines").togglePoint("one").cycleOpenings());
            io.submit(() -> {}).get();
            var reopened = new GuidePreferences(file, io);
            io.submit(reopened::reload).get();
            assertFalse(reopened.get().ghostCursorFix());
            assertEquals(prefs.get(), reopened.get());
        }
    }

    @Test void invalidPreferencesDoNotReplaceActiveSettingsAndEditsApplyLive() throws Exception {
        Path file = dir.resolve("guide.json");
        try (var io = Executors.newSingleThreadScheduledExecutor()) {
            var prefs = new GuidePreferences(file, io);
            io.submit(() -> {}).get(2, TimeUnit.SECONDS);
            prefs.change(p -> p.togglePoint("one").toggleLayer("mines").toggleTrail());
            io.submit(() -> {}).get(2, TimeUnit.SECONDS);
            String settings = Files.readString(file);
            assertFalse(prefs.get().includes(point("one", 0)));
            Files.writeString(file, "{\"markers\":");
            io.submit(prefs::reload).get();
            assertTrue(prefs.problem());
            assertFalse(prefs.get().trail());
            Files.writeString(file, settings.replace("150", "300"));
            io.submit(prefs::reload).get();
            assertFalse(prefs.problem());
            assertEquals(300, prefs.get().radius());
            assertFalse(prefs.get().includes(point("one", 0)));
        }
    }
}
