package dev.jeremydevv.exilesplus.poi;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class CollectiblesTest {
    @TempDir Path directory;
    @Test void playerCatalogStartsEmptyAndLearnsOnlyLocalDiscoveries() {
        var data = new Collectibles(directory);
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
        var data = new Collectibles(directory);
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

    @Test void progressIsPersistentReversibleAndIsolatedByPlayer() {
        var a = UUID.randomUUID(); var b = UUID.randomUUID();
        var data = CollectibleFixtures.book(directory); var id = data.entries().getFirst().id();
        data.toggle(id); assertFalse(data.found(id));
        data.player(a); data.toggle(id); assertTrue(data.found(id));
        data.player(b); assertFalse(data.found(id));
        data.player(a); assertTrue(data.found(id));
        data.toggle(id); assertFalse(data.found(id));
        var reloaded = new Collectibles(directory); reloaded.player(a); assertFalse(reloaded.found(id));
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
