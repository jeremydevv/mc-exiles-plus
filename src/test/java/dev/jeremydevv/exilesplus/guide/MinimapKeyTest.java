package dev.jeremydevv.exilesplus.guide;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.jeremydevv.exilesplus.guide.MinimapKey.HOLD_NANOS;
import static dev.jeremydevv.exilesplus.guide.MinimapKey.Action.*;

class MinimapKeyTest {
    @Test void tapOpensMenuOnceOnReleaseEvenBetweenTicks() {
        var key = new MinimapKey();
        assertEquals(MENU, key.update(true, false, true, true, 0));
        assertEquals(NONE, key.update(false, false, true, true, 1));
        assertEquals(NONE, key.update(true, true, true, true, 2));
        assertEquals(MENU, key.update(false, false, true, true, HOLD_NANOS-1));
        assertEquals(NONE, key.update(false, false, true, true, HOLD_NANOS+1));
        assertEquals(-1, key.progress(HOLD_NANOS+2));
    }

    @Test void holdOpensMapOnceAndNeverClosesItOrOpensMenuOnRelease() {
        var key = new MinimapKey();
        assertEquals(NONE, key.update(true, true, true, true, 0));
        assertEquals(0, key.progress(0));
        assertEquals(NONE, key.update(true, true, true, true, HOLD_NANOS/3));
        assertEquals(.5f, key.progress(HOLD_NANOS/2));
        assertTrue(key.progress(HOLD_NANOS-1) < 1);
        assertEquals(MAP, key.update(false, true, true, true, HOLD_NANOS));
        assertEquals(-1, key.progress(HOLD_NANOS*2));
        assertEquals(NONE, key.update(true, true, true, true, HOLD_NANOS*3));
        assertEquals(NONE, key.update(true, true, false, true, HOLD_NANOS*4));
        assertEquals(NONE, key.update(false, false, false, true, HOLD_NANOS*5));
        assertEquals(NONE, key.update(false, false, true, true, HOLD_NANOS*6));
        assertEquals(MENU, key.update(true, false, true, true, HOLD_NANOS*7));
    }

    @Test void releasingBetweenFullBarAndNextTickStillOpensTheMap() {
        var key = new MinimapKey();
        assertEquals(NONE, key.update(true, true, true, true, 0));
        assertEquals(1, key.progress(HOLD_NANOS));
        assertEquals(MAP, key.update(false, false, true, true, HOLD_NANOS+1));
        assertEquals(NONE, key.update(false, false, true, true, HOLD_NANOS+2));
    }

    @Test void tickCanFinishHoldWithNoHudFrames() {
        var key = new MinimapKey();
        assertEquals(NONE, key.update(true, true, true, true, 0));
        assertEquals(MAP, key.update(false, true, true, true, HOLD_NANOS+1));
        assertEquals(NONE, key.update(false, false, true, true, HOLD_NANOS+10));
    }

    @Test void worldChangeFocusLossOrAnotherScreenCancelsEvenWhenTheBarIsFull() {
        for (boolean active : new boolean[]{false, true}) for (int elapsed : new int[]{0, 1}) {
            var key = new MinimapKey();
            assertEquals(NONE, key.update(true, true, true, true, 0));
            assertEquals(elapsed, key.progress(HOLD_NANOS*elapsed));
            assertEquals(NONE, key.update(false, true, active, !active, HOLD_NANOS*2));
            assertEquals(-1, key.progress(HOLD_NANOS*2));
            assertEquals(NONE, key.update(true, true, true, true, HOLD_NANOS*3));
            assertEquals(NONE, key.update(false, false, true, true, HOLD_NANOS*4));
            assertEquals(MENU, key.update(true, false, true, true, HOLD_NANOS*5));
        }
    }

    @Test void hiddenMapAllowsOnlyShortTapsWithoutProgress() {
        var key = new MinimapKey();
        assertEquals(NONE, key.update(true, true, true, true, false, 0));
        assertEquals(-1, key.progress(HOLD_NANOS / 2));
        assertEquals(MENU, key.update(false, false, true, true, false, HOLD_NANOS - 1));
        assertEquals(NONE, key.update(true, true, true, true, false, 0));
        assertEquals(NONE, key.update(false, false, true, true, false, HOLD_NANOS));
        assertEquals(NONE, key.update(true, true, true, true, false, 0));
        assertEquals(NONE, key.update(false, true, true, true, true, HOLD_NANOS));
        assertEquals(NONE, key.update(false, false, true, true, true, HOLD_NANOS + 1));
    }

    @Test void hidingDuringHoldCancelsEvenAfterTheBarFills() {
        var key = new MinimapKey();
        key.update(true, true, true, true, 0);
        assertEquals(1, key.progress(HOLD_NANOS));
        assertEquals(NONE, key.update(false, true, true, true, false, HOLD_NANOS));
        assertEquals(-1, key.progress(HOLD_NANOS));
        assertEquals(NONE, key.update(false, false, true, true, false, HOLD_NANOS + 1));
    }

    @Test void nonMineBoundsMenuStillWorksAndOldKeyDownWithoutClickIsIgnored() {
        var key = new MinimapKey();
        assertEquals(NONE, key.update(false, true, true, true, 0));
        assertEquals(NONE, key.update(false, false, true, true, HOLD_NANOS));
        assertEquals(MENU, key.update(true, true, true, false, HOLD_NANOS*2));
        assertEquals(NONE, key.update(true, true, true, false, HOLD_NANOS*3));
        assertEquals(NONE, key.update(false, false, true, true, HOLD_NANOS*4));
    }
}
