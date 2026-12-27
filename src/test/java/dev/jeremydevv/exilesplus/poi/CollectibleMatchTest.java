package dev.jeremydevv.exilesplus.poi;

import dev.jeremydevv.exilesplus.poi.CollectibleMatch.Model;
import dev.jeremydevv.exilesplus.poi.CollectibleMatch.Spot;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CollectibleMatchTest {
    @TempDir Path directory;
    private Collectibles book;
    private CollectibleMatch match;
    private Collectibles.Entry a, b;
    private static final Spot LEFT = new Spot(2000.5, 64, 2000.5), RIGHT = new Spot(2001.5, 64, 2001.5);

    @BeforeEach void setup() {
        book = CollectibleFixtures.book(directory);
        book.player(UUID.randomUUID());
        match = new CollectibleMatch(book);
        a = book.entry("collectible:red_frog:2000,64,2000");
        b = book.entry("collectible:red_frog:2001,64,2001");
        assertNotNull(a);
        assertNotNull(b);
    }

    @Test void rightClickSelectsOnlyTheActualFrogAndOnlyAfterServerConfirmation() {
        match.click(RIGHT, 15);
        assertFalse(book.found(b.id()));
        var item = match.message(LEFT, 16).resolve(book);
        assertSame(b, item);
        assertTrue(book.confirm(item.id(), true));
        assertFalse(book.found(a.id()));
        assertNull(match.message(LEFT, 18)); // Consumed click. No unique player fallback here.
        match.click(RIGHT, 20);
        assertFalse(book.confirm(match.message(LEFT, 21).resolve(book).id(), true));
        assertFalse(book.found(a.id()));
        match.click(LEFT, 22);
        assertSame(a, match.message(RIGHT, 24).resolve(book));
    }

    @Test void claimedLabelsAboveEitherFrogBackfillOnlyThatPin() {
        match.models(List.of(new Model(CollectibleKind.RED_FROG, LEFT), new Model(CollectibleKind.RED_FROG, RIGHT)));
        assertEquals(LEFT, match.anchor(a.point()));
        assertEquals(RIGHT, match.anchor(b.point()));
        assertSame(a, match.label(new Spot(2000.5, 66, 2000.5)).resolve(book));
        assertSame(b, match.label(new Spot(2001.5, 65, 2001.5)).resolve(book));
        assertNull(match.label(new Spot(2001, 65, 2001)));
        assertNull(match.label(new Spot(2001, 78, 2001)));
        match.clear();
        assertNull(match.anchor(a.point()));
        assertSame(b, match.label(new Spot(2001.5, 66, 2001.5)).resolve(book));
        assertNull(match.label(new Spot(2000.75, 65, 2000.75)));
        assertNull(match.label(new Spot(2000.5, 50, 2000.5)));
    }

    @Test void anAdjacentVisibleModelMustNotStealAClaimWhenTheClickedModelDisappears() {
        match.models(List.of(new Model(CollectibleKind.RED_FROG, RIGHT)));
        match.click(LEFT, 21);
        var claim = match.message(RIGHT, 22);
        assertSame(a, claim.resolve(book));
        assertSame(a, match.label(new Spot(2000.5, 65, 2000.5)).resolve(book));
    }

    @Test void distantExpiredAndAmbiguousInteractionsCannotChooseANeighbour() {
        match.click(RIGHT, 10);
        assertNull(match.message(LEFT, 51));
        match.click(LEFT, 55);
        assertNull(match.message(new Spot(20000, 57, 20000), 56));
        match.click(new Spot(2000.75, 64, 2000.75), 60);
        assertNull(match.message(LEFT, 60));
        match.click(LEFT, 62);
        match.clear();
        assertNull(match.message(LEFT, 63));
        var spawn = book.entries().getFirst();
        assertSame(spawn, match.message(new Spot(spawn.x(), spawn.y(), spawn.z()), 70).resolve(book));
    }

    @Test void canLearnAnUnmappedModelButNeverInventAPinFromBareText() {
        var marker = new Spot(-8.75, 44.25, -3.25);
        assertNull(match.label(marker));
        assertNull(match.message(marker, 0));
        match.models(List.of(new Model(CollectibleKind.BIRB, marker)));
        match.click(marker, 1);
        var target = match.message(marker, 2);
        assertNull(target.known());
        var entry = target.resolve(book);
        assertEquals("collectible:birb:-9,44,-4", entry.id());
        assertTrue(book.confirm(entry.id(), true));
        assertSame(entry, match.label(new Spot(-8.75, 45, -3.25)).resolve(book));
        assertEquals(104, book.entries().size());
    }
}
