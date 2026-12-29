package dev.jeremydevv.exilesplus.poi;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class CollectiblesTest {
    @TempDir Path directory;
    @Test void localDiscoveriesWorkWithAnEmptyCatalog() {
        var data = new Collectibles(directory, Runnable::run, List.of());
        assertTrue(data.entries().isEmpty());
        data.player(UUID.randomUUID());
        assertTrue(data.entries().isEmpty());
        var item = data.discover(new Collectibles.Discovery(CollectibleKind.BIRB, 20, 64, 65));
        assertNotNull(item);
        assertEquals(1, data.entries().size());
        assertFalse(data.found(item.id()));
    }

    @Test void oldManualMarksRemainVisibleWithoutABundledCatalog() throws Exception {
        var player = UUID.randomUUID();
        var id = CollectibleKind.RED_FROG.id(4, 5, 6);
        java.nio.file.Files.writeString(directory.resolve(player + ".json"), "[\"" + id + "\"]");
        var data = new Collectibles(directory, Runnable::run, List.of());
        data.player(player);
        assertTrue(data.found(id));
        assertNotNull(data.point(id));
        assertEquals(1, data.count(CollectibleKind.RED_FROG));
        data.toggle(id);
        data.player(null);
        data.player(player);
        assertFalse(data.found(id));
        assertNotNull(data.point(id));
    }

    @Test void bundledCatalogIsAvailableBeforeAnyClaims() {
        var data = new Collectibles(directory);
        data.player(UUID.randomUUID());
        assertEquals(276, data.entries().size());
        assertEquals(0, data.count(CollectibleKind.Region.ALL));
        assertTrue(data.entries().stream().noneMatch(pin -> data.found(pin.id())));
    }

    @Test void catalogUpdatePreservesProgressAndManualCorrections() {
        var player = UUID.randomUUID();
        var old = new Collectibles(directory, Runnable::run, List.of());
        old.player(player);
        var exact = frog(10);
        var near = frog(22);
        var outside = frog(40);
        for (var pin : List.of(exact, near, outside)) old.toggle(old.discover(pin).id());
        old.importCounts(Map.of(CollectibleKind.Region.SWAMP, 13), Map.of(CollectibleKind.RED_FROG, 7));

        var catalog = List.of(exact.entry(), frog(20).entry(), frog(30).entry());
        var data = new Collectibles(directory, Runnable::run, catalog);
        data.player(player);
        assertEquals(4, data.entries().size());
        assertTrue(data.found(exact.entry().id()));
        assertTrue(data.found(frog(20).entry().id()));
        assertFalse(data.found(frog(30).entry().id()));
        assertTrue(data.found(outside.entry().id()));
        assertEquals(13, data.count(CollectibleKind.Region.SWAMP));
        assertEquals(7, data.count(CollectibleKind.RED_FROG));
        data.toggle(frog(20).entry().id());
        data.player(null);
        data.player(player);
        assertFalse(data.found(frog(20).entry().id()));
        assertNull(data.entry(near.entry().id()));
        assertTrue(data.found(outside.entry().id()));
    }

    @Test void ambiguousAndCompetingLocationsRemainDistinct() throws Exception {
        var player = UUID.randomUUID();
        var catalog = List.of(frog(10).entry(), frog(12).entry(), frog(20).entry(), frog(30).entry());
        var data = new Collectibles(directory, Runnable::run, catalog);
        data.player(player);
        assertEquals(frog(12).entry().id(), data.discover(frog(12)).id());
        assertNull(data.discover(frog(11)));
        var marks = List.of(11, 19, 21, 30, 31).stream().map(x -> frog(x).entry().id()).toList();
        java.nio.file.Files.writeString(directory.resolve(player + ".json"), new com.google.gson.Gson().toJson(marks));
        data.player(null);
        data.player(player);
        assertEquals(8, data.entries().size());
        for (int x : List.of(11, 19, 21, 30, 31)) assertTrue(data.found(frog(x).entry().id()));
        for (int x : List.of(10, 12, 20)) assertFalse(data.found(frog(x).entry().id()));
        data.toggle(frog(30).entry().id());
        data.player(null);
        data.player(player);
        assertEquals(8, data.entries().size());
        assertFalse(data.found(frog(30).entry().id()));
        assertTrue(data.found(frog(31).entry().id()));
    }

    @Test void provisionalMarkFollowsMigratedIdUntilServerCorrectsIt() throws Exception {
        var player = UUID.randomUUID();
        var data = new Collectibles(directory, Runnable::run, List.of(frog(10).entry()));
        java.nio.file.Files.writeString(directory.resolve(player + ".json"), """
                {"version":1,"found":["collectible:red_frog:11,64,0"],"discoveries":[],
                 "regions":{},"kinds":{},"unverified":["collectible:red_frog:11,64,0"]}
                """);
        data.player(player);
        assertTrue(data.found(frog(10).entry().id()));
        data.importCounts(Map.of(), Map.of(CollectibleKind.RED_FROG, 0));
        assertFalse(data.found(frog(10).entry().id()));
    }

    @Test void legacyMarksSurviveEvenWhenKindIsFullyMapped() throws Exception {
        var player = UUID.randomUUID();
        var kind = CollectibleKind.BABY_CROCODILE;
        var pin = new Collectibles.Discovery(kind, 10, 64, 0).entry();
        var id = kind.id(40, 64, 0);
        java.nio.file.Files.writeString(directory.resolve(player + ".json"), "[\"" + id + "\"]");
        var data = new Collectibles(directory, Runnable::run, List.of(pin));
        data.player(player);
        assertTrue(data.found(id));
        assertFalse(data.found(pin.id()));
        data.toggle(id);
        data.player(null);
        data.player(player);
        assertFalse(data.found(id));
        assertNotNull(data.point(id));
    }

    private static Collectibles.Discovery frog(int x) {
        return new Collectibles.Discovery(CollectibleKind.RED_FROG, x, 64, 0);
    }

    @Test void progressIsPersistentReversibleAndIsolatedByPlayer() {
        var a = UUID.randomUUID(); var b = UUID.randomUUID();
        var data = CollectibleFixtures.book(directory); var id = data.entries().getFirst().id();
        data.toggle(id); assertFalse(data.found(id));
        data.player(a); data.toggle(id); assertTrue(data.found(id));
        data.player(b); assertFalse(data.found(id));
        data.player(a); assertTrue(data.found(id));
        data.toggle(id); assertFalse(data.found(id));
        var reloaded = CollectibleFixtures.book(directory); reloaded.player(a); assertFalse(reloaded.found(id));
    }
    @Test void retriesTransientReadFailureWithoutCreatingAnEmptyProfile() throws Exception {
        var player = UUID.randomUUID();
        var file = directory.resolve(player + ".json");
        Files.createDirectory(file);
        var data = new Collectibles(directory);
        data.player(player);
        assertTrue(data.problem());
        Files.delete(file);
        for (int tick = 0; tick < 100; tick++) data.player(player);
        assertFalse(data.ready());
        assertFalse(Files.exists(file));
        var id = CollectibleKind.RED_FROG.id(4, 5, 6);
        Files.writeString(file, "[\"" + id + "\"]");
        for (int tick = 0; tick < 100; tick++) data.player(player);
        assertTrue(data.ready());
        assertFalse(data.problem());
        assertTrue(data.found(id));
    }

    @Test void retryNeverCrossesAccountsOrOverwritesMalformedProgress() throws Exception {
        var player = UUID.randomUUID();
        var file = directory.resolve(player + ".json");
        Files.createDirectory(file);
        var data = new Collectibles(directory);
        data.player(player);
        var other = UUID.randomUUID();
        data.player(other);
        for (int tick = 0; tick < 200; tick++) data.player(other);
        assertTrue(data.ready());
        assertTrue(data.matches(other));
        Files.delete(file);
        Files.writeString(file, "not json");
        data.player(player);
        for (int tick = 0; tick < 200; tick++) data.player(player);
        assertTrue(data.problem());
        assertFalse(data.ready());
        assertEquals("not json", Files.readString(file));
    }

    @Test void malformedProgressIsNotOverwritten() throws Exception {
        var id = UUID.randomUUID(); var path = directory.resolve(id + ".json");
        java.nio.file.Files.writeString(path, "not json");
        var data = new Collectibles(directory); data.player(id);
        assertTrue(data.problem()); data.toggle("collectible:birb:1,2,3");
        assertEquals("not json", java.nio.file.Files.readString(path));
    }
}
