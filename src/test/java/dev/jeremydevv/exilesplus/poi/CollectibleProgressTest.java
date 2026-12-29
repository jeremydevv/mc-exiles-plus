package dev.jeremydevv.exilesplus.poi;

import dev.jeremydevv.exilesplus.poi.CollectibleKind.Region;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static dev.jeremydevv.exilesplus.poi.CollectibleKind.*;
import static org.junit.jupiter.api.Assertions.*;

class CollectibleProgressTest {
    @TempDir Path directory;
    private final UUID player = UUID.randomUUID();
    private Collectibles data;

    @BeforeEach void setup() {
        data = CollectibleFixtures.book(directory);
        data.player(player);
    }

    @Test void migratesOriginalManualMarksAndDoesNotLeakAccountProgress() throws Exception {
        var first = data.entries().getFirst();
        var second = data.entries().get(1);
        var file = directory.resolve(player + ".json");
        Files.writeString(file, "[\"" + first.id() + "\"]");
        data.player(null);
        data.player(player);
        assertTrue(data.found(first.id()));
        assertTrue(data.confirm(second.id(), true));
        assertFalse(data.confirm(first.id(), false));
        assertEquals(2, data.count(Region.SPAWN));
        data.player(null);
        assertFalse(data.ready());
        assertFalse(data.found(first.id()));
        data.player(UUID.randomUUID());
        assertEquals(0, data.count(Region.ALL));
        data.player(player);
        assertTrue(data.found(first.id()));
        assertTrue(data.found(second.id()));
    }

    @Test void partialTotalsDoNotAssignArbitraryPinsOrDoubleCountPreviousFinds() {
        assertTrue(data.importCounts(Map.of(Region.SWAMP, 73, Region.SPAWN, 30), Map.of(RED_FROG, 24, BLUE_FROG, 9)));
        assertEquals(103, data.count(Region.ALL));
        assertEquals(30, data.entries().stream().filter(e -> data.found(e.id())).count());
        var red = data.entries().stream().filter(e -> e.kind() == RED_FROG).toList();
        assertTrue(data.confirm(red.get(0).id(), false));
        assertEquals(73, data.count(Region.SWAMP));
        assertFalse(data.confirm(red.get(0).id(), true));
        assertFalse(data.found(red.get(1).id()));
        assertTrue(data.confirm(red.get(1).id(), true));
        assertEquals(74, data.count(Region.SWAMP));
        assertTrue(red.stream().allMatch(e -> data.found(e.id())));
        assertTrue(data.importCounts(Map.of(Region.SWAMP, 75), Map.of()));
        assertEquals(105, data.count(Region.ALL));
        assertEquals(103, data.entries().stream().filter(e -> data.found(e.id())).count());
        data.player(null);
        data.player(player);
        assertEquals(105, data.count(Region.ALL));
        data.toggle(red.getFirst().id());
        assertFalse(data.found(red.getFirst().id()));
        assertEquals(74, data.count(Region.SWAMP));
        assertFalse(data.importCounts(Map.of(), Map.of()));
        assertFalse(data.found(red.getFirst().id()));
        data.player(null);
        data.player(player);
        assertFalse(data.found(red.getFirst().id()));
        assertEquals(74, data.count(Region.SWAMP));
    }

    @Test void typeCompletionFillsOnlyThatTypeAndInvalidRatiosAreIgnored() {
        assertFalse(data.importCounts(Map.of(Region.ALL, 405, Region.SPAWN, 31), Map.of(RED_FROG, -1)));
        assertTrue(data.importCounts(Map.of(), Map.of(PINK_FROG, 20, BLUE_FROG, 8)));
        assertFalse(data.importCounts(Map.of(), Map.of(PINK_FROG, 20, BLUE_FROG, 8)));
        for (var entry : data.entries()) assertEquals(entry.kind() == PINK_FROG, data.found(entry.id()));
        assertEquals(28, data.count(Region.SWAMP));
        assertEquals(28, data.count(Region.ALL));
    }

    @Test void partialRegionAndTypeTotalsRemainIndependentAcrossPagesAndReloads() {
        data.importCounts(Map.of(Region.SWAMP, 73), Map.of(RED_FROG, 22));
        assertEquals(73, data.count(Region.SWAMP));
        assertEquals(22, data.count(RED_FROG));
        data.importCounts(Map.of(), Map.of(RED_FROG, 21));
        data.player(null);
        data.player(player);
        assertEquals(73, data.count(Region.SWAMP));
        assertEquals(21, data.count(RED_FROG));
        assertTrue(data.entries().stream().noneMatch(e -> data.found(e.id())));
    }

    @Test void undoOfACompleteRegionPreservesEveryOtherPinAcrossReloadAndLowerSync() {
        var swamp = data.entries().stream().filter(e -> e.kind().region == Region.SWAMP).toList();
        var removed = swamp.getFirst();
        var confirmed = swamp.get(1);
        data.confirm(confirmed.id(), false);
        data.importCounts(Map.of(Region.SWAMP, 75), Map.of());
        data.toggle(removed.id());
        for (int round = 0; round < 2; round++) {
            for (var entry : swamp) assertEquals(entry != removed, data.found(entry.id()));
            assertEquals(74, data.count(Region.SWAMP));
            assertEquals(24, data.count(RED_FROG));
            data.player(null);
            data.player(player);
        }
        data.importCounts(Map.of(Region.SWAMP, 2), Map.of());
        assertEquals(2, data.count(Region.SWAMP));
        assertTrue(data.found(confirmed.id()));
        assertEquals(1, swamp.stream().filter(e -> data.found(e.id())).count());
        data.player(null);
        data.player(player);
        assertEquals(2, data.count(Region.SWAMP));
        assertEquals(1, swamp.stream().filter(e -> data.found(e.id())).count());
    }

    @Test void lowerTypeCountInvalidatesAnImpossibleParentTotalAfterUndo() {
        data.importCounts(Map.of(Region.SWAMP, 75), Map.of());
        var red = data.entries().stream().filter(e -> e.kind() == RED_FROG).toList();
        data.toggle(red.getFirst().id());
        data.importCounts(Map.of(), Map.of(RED_FROG, 3));
        assertEquals(3, data.count(RED_FROG));
        assertEquals(52, data.count(Region.SWAMP));
        assertTrue(red.stream().noneMatch(e -> data.found(e.id())));
        data.player(null);
        data.player(player);
        assertEquals(52, data.count(Region.SWAMP));
    }

    @Test void undoOfACompleteKindKeepsSiblingPinsUntilAContradictoryTypeCount() {
        data.importCounts(Map.of(), Map.of(PINK_FROG, 20, BLUE_FROG, 8));
        var pink = data.entries().stream().filter(e -> e.kind() == PINK_FROG).toList();
        data.toggle(pink.getFirst().id());
        data.player(null);
        data.player(player);
        assertFalse(data.found(pink.getFirst().id()));
        assertEquals(19, pink.stream().filter(e -> data.found(e.id())).count());
        assertEquals(27, data.count(Region.SWAMP));
        data.importCounts(Map.of(), Map.of(PINK_FROG, 3));
        assertEquals(11, data.count(Region.SWAMP));
        assertTrue(pink.stream().noneMatch(e -> data.found(e.id())));
    }

    @Test void lowerCountsRevokeOnlyInferredPinsAcrossPagesAndReloads() {
        var first = data.entries().getFirst();
        assertTrue(data.confirm(first.id(), false));
        data.importCounts(Map.of(Region.SPAWN, 30, Region.FOREST, 4), Map.of());
        assertEquals(30, data.count(FOSSIL_DRAGON_PLUSHIE));
        data.player(null);
        data.player(player);
        assertTrue(data.importCounts(Map.of(), Map.of(FOSSIL_DRAGON_PLUSHIE, 9)));
        assertEquals(13, data.count(Region.ALL));
        assertTrue(data.found(first.id()));
        assertEquals(1, data.entries().stream().filter(e -> data.found(e.id())).count());
        data.player(null);
        data.player(player);
        assertEquals(13, data.count(Region.ALL));
        assertTrue(data.found(first.id()));
        assertFalse(data.found(data.entries().get(1).id()));
        data.importCounts(Map.of(), Map.of(RED_FROG, 25));
        assertEquals(38, data.count(Region.ALL));
        data.importCounts(Map.of(Region.SWAMP, 2), Map.of());
        assertEquals(15, data.count(Region.ALL));
        assertEquals(0, data.count(RED_FROG));
    }

    @Test void oldMixedSnapshotDoesNotKeepImpossibleMarksAfterPartialSync() throws Exception {
        var file = directory.resolve(player + ".json");
        var ids = data.entries().stream().filter(e -> e.kind() == FOSSIL_DRAGON_PLUSHIE)
                .map(e -> "\"" + e.id() + "\"").toList();
        Files.writeString(file, """
                {"version":1,"found":[%s],"discoveries":[],"regions":{"SPAWN":30},"kinds":{}}
                """.formatted(String.join(",", ids)));
        data.player(null);
        data.player(player);
        assertTrue(data.ready());
        assertEquals(30, data.count(Region.SPAWN));
        assertFalse(data.confirm(data.entries().getFirst().id(), false));
        data.importCounts(Map.of(Region.SPAWN, 9, Region.FOREST, 4), Map.of());
        assertEquals(13, data.count(Region.ALL));
        assertTrue(data.found(data.entries().getFirst().id()));
        assertFalse(data.found(data.entries().get(1).id()));
        data.player(null);
        data.player(player);
        assertEquals(13, data.count(Region.ALL));
        assertEquals(1, data.entries().stream().filter(e -> data.found(e.id())).count());
    }

    @Test void typedDiscoveriesStayWithThePlayerAndNeverExceedTheOfficialCaps() {
        var item = data.discover(new Collectibles.Discovery(BABY_ENDERMITE, -56, 100, 15));
        assertNotNull(item);
        assertSame(item, data.discover(new Collectibles.Discovery(BABY_ENDERMITE, -55, 100, 15)));
        assertNull(data.discover(new Collectibles.Discovery(FOSSIL_DRAGON_PLUSHIE, 350, 66, 350)));
        assertNull(data.discover(new Collectibles.Discovery(BIRB, Integer.MIN_VALUE, 66, 350)));
        assertTrue(data.confirm(item.id(), false));
        assertEquals(104, data.entries().size());
        data.player(UUID.randomUUID());
        assertNull(data.point(item.id()));
        data.player(player);
        assertEquals(item, data.entry(item.id()));
        assertTrue(data.found(item.id()));
        assertEquals(1, data.count(Region.SCULK));
    }

    @Test void queuedReadsAndWritesRespectTheAccountThatStartedThem() {
        var queue = new ArrayDeque<Runnable>();
        var book = CollectibleFixtures.book(directory, queue::add);
        var other = UUID.randomUUID();
        var id = book.entries().getFirst().id();
        book.player(player);
        assertFalse(book.ready());
        assertFalse(book.confirm(id, true));
        queue.remove().run();
        book.player(player);
        assertTrue(book.confirm(id, true));
        book.player(other);
        book.player(player);
        assertFalse(book.ready());
        while (!queue.isEmpty()) queue.remove().run();
        book.player(player);
        assertTrue(book.ready());
        assertTrue(book.found(id));
        data.player(other);
        assertFalse(data.found(id));
        data.player(player);
        assertTrue(data.found(id));
    }

    @Test void refusesToOverwriteIncompatibleProgress() throws Exception {
        var path = directory.resolve(player + ".json");
        for (var text : new String[]{"{}", "null", "[1]", "{\"version\":10}", "{\"version\":1,\"found\":[3],"
                + "\"regions\":{},\"kinds\":{},\"discoveries\":[]}"}) {
            Files.writeString(path, text);
            data.player(null);
            data.player(player);
            assertTrue(data.problem(), text);
            data.toggle(data.entries().getFirst().id());
            assertEquals(text, Files.readString(path));
        }
    }
}
