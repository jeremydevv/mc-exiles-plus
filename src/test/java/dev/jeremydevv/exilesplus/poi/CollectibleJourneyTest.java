package dev.jeremydevv.exilesplus.poi;

import dev.jeremydevv.exilesplus.poi.CollectibleJourney.Result;
import dev.jeremydevv.exilesplus.poi.CollectibleKind.Region;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CollectibleJourneyTest {
    @TempDir Path directory;
    private Collectibles book;
    private CollectibleJourney route;
    private Collectibles.Entry first, second;

    @BeforeEach void setup() {
        book = CollectibleFixtures.book(directory);
        route = new CollectibleJourney(book);
        first = book.entries().get(0);
        second = book.entries().get(1);
    }

    @Test void startsAtClosestUnconfirmedAndDoesNotSwitchWhileWalkingOrStandingOnIt() {
        assertFalse(route.start(Region.ALL, 0, 0, 0));
        book.player(UUID.randomUUID());
        assertTrue(route.start(Region.ALL, first.x(), first.y(), first.z()));
        assertSame(book.point(first.id()), route.target());
        assertEquals(Result.WAITING, route.advance(false, first.x(), first.y(), first.z()));
        assertEquals(Result.WAITING, route.advance(false, second.x(), second.y(), second.z()));
        book.confirm(book.entries().get(4).id(), true);
        assertEquals(Result.WAITING, route.advance(false, second.x(), second.y(), second.z()));
        assertEquals(first.id(), route.target().id());
        book.confirm(first.id(), true);
        assertEquals(Result.NEXT, route.advance(false, second.x(), second.y(), second.z()));
        assertEquals(second.id(), route.target().id());
        route.stop();
        assertNull(route.target());
        assertEquals(Result.IDLE, route.advance(true, 0, 0, 0));
        assertTrue(route.start(Region.SPAWN, first.x(), first.y(), first.z()));
        assertNotEquals(first.id(), route.target().id());
    }

    @Test void usesThreeDimensionsAndHonoursScopeEvenWhenStandingBesideAnotherRegion() {
        book.player(UUID.randomUUID());
        var near = book.discover(new Collectibles.Discovery(CollectibleKind.BIRB, 9, 3, 11));
        var above = book.discover(new Collectibles.Discovery(CollectibleKind.BIRB, 10, 30, 11));
        assertTrue(route.start(Region.ALL, 10, 3, 11));
        assertEquals(near.id(), route.target().id());
        assertNotEquals(above.id(), route.target().id());
        assertTrue(route.start(Region.SWAMP, first.x(), first.y(), first.z()));
        var nearest = book.entries().stream().filter(e -> e.kind().region == Region.SWAMP)
                .min(Comparator.comparingDouble(e -> e.distanceSquared(first.x(), first.y(), first.z()))).orElseThrow();
        assertEquals(nearest.id(), route.target().id());
        assertFalse(route.start(Region.DESERT, 0, 0, 0));
        assertEquals(nearest.id(), route.target().id());
        book.importCounts(Map.of(Region.SWAMP, 75), Map.of());
        assertEquals(Result.FINISHED, route.advance(false, 0, 0, 0));
        assertFalse(route.active());
        assertFalse(route.start(Region.SWAMP, 0, 0, 0));
    }

    @Test void skipsAreTemporaryAndDoNotWriteProgress() {
        book.player(UUID.randomUUID());
        assertTrue(route.start(Region.SPAWN, first.x(), first.y(), first.z()));
        for (int i = 1; i < 30; i++) {
            assertEquals(Result.NEXT, route.advance(true, first.x(), first.y(), first.z()));
            assertEquals(i, route.skipped());
            assertNotEquals(first.id(), route.target().id());
        }
        assertEquals(Result.SKIPPED_ALL, route.advance(true, 0, 0, 0));
        assertFalse(route.active());
        assertEquals(0, book.count(Region.ALL));
        assertTrue(route.start(Region.SPAWN, first.x(), first.y(), first.z()));
        assertEquals(first.id(), route.target().id());
        assertEquals(0, route.skipped());
    }

    @Test void all103MappedStopsCanBeClaimedExactlyOnceWithAutomaticHandoffs() {
        book.player(UUID.randomUUID());
        assertTrue(route.start(Region.ALL, 0, 0, 0));
        for (int i = 1; i <= 103; i++) {
            var p = route.target();
            assertTrue(book.confirm(p.id(), true));
            assertFalse(book.confirm(p.id(), true));
            assertEquals(i, book.count(Region.ALL));
            assertEquals(i < 103 ? Result.NEXT : Result.FINISHED, route.advance(false, p.x(), p.y(), p.z()));
        }
        assertFalse(route.active());
        assertFalse(route.start(Region.ALL, 0, 0, 0));
        assertEquals(73, book.count(Region.SWAMP));
        assertEquals(30, book.count(Region.SPAWN));
    }
}
