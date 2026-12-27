package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.poi.WikiPoi;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GuideActionsTest {
    private static WikiPoi point(String id, int x) {
        return new WikiPoi(id, "Cave", "mines", "a", x, 64, 0, "", "");
    }

    @Test void sameDestinationTogglesEvenAfterCoordinateRefresh() {
        assertTrue(GuideActions.isSelected(point("one", 5), point("one", 8)));
        assertFalse(GuideActions.isSelected(point("one", 5), point("two", 5)));
        assertFalse(GuideActions.isSelected(null, null));
    }

    @Test void autoStopsAtTenMetresIncludingHeight() {
        var point = point("one", 0);
        assertTrue(GuideActions.arrived(point, 6, 72, 0));
        assertTrue(GuideActions.arrived(point, 0, 64, 0));
        assertFalse(GuideActions.arrived(point, 10.001, 64, 0));
        assertFalse(GuideActions.arrived(point, 0, 75, 0));
        assertFalse(GuideActions.arrived(null, 0, 64, 0));
    }

    @Test void middleClickTriggersOnceAndNeverCarriesAcrossMenus() {
        var input = new WaypointInput();
        var target = point("destination", 26);
        input.press(false, target);
        input.press(true, target);
        input.press(true, target);
        assertEquals(target.id(), input.take());
        input.press(true, target);
        assertNull(input.take());
        input.press(false, null);
        input.press(true, null);
        input.press(true, target);
        assertNull(input.take());
        input.press(false, null);
        input.press(true, target);
        input.cancel();
        input.press(true, target);
        assertNull(input.take());
        input.press(false, target);
        input.press(true, target);
        assertEquals(target.id(), input.take());
    }

    @Test void combatCancelsPendingClicksAndRequiresReleaseBeforeRearming() {
        var target = point("destination", 26);
        for (boolean combatStartsAtTick : new boolean[]{false, true}) {
            var input = new WaypointInput();
            input.press(true, target);
            if (combatStartsAtTick) input.tick(null, null, true);
            else input.sample(null, target, true);
            assertNull(input.take());
            input.press(true, target);
            assertNull(input.take());
            input.press(false, target);
            input.press(true, target);
            assertEquals(target.id(), input.take());
        }
    }
}
