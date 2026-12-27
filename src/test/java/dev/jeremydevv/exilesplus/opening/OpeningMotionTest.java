package dev.jeremydevv.exilesplus.opening;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OpeningMotionTest {
    @Test void crossesEveryBoundaryOnceAndStopsAtCenter() {
        var previous = OpeningMotion.at(0, 1, 4, false);
        assertEquals(OpeningMotion.TRAVEL, previous.distance());
        assertEquals(0, previous.crossed());
        for (int ms = 1; ms <= OpeningMotion.SPIN; ms++) {
            var frame = OpeningMotion.at(ms, 1, 4, false);
            assertTrue(frame.distance() < previous.distance());
            assertTrue(frame.crossed() >= previous.crossed());
            assertTrue(frame.crossed() <= previous.crossed() + 1);
            assertEquals(ms == OpeningMotion.SPIN, frame.landed());
            previous = frame;
        }
        assertEquals(0, previous.distance());
        assertEquals(OpeningMotion.TRAVEL, previous.crossed());
    }

    @Test void cardsCoverBothEdgesEvenAtUltrawideGuiScales() {
        for (int width : new int[]{320, 427, 853, 1920, 3440}) {
            int pitch = OpeningMotion.cardPitch(width);
            int side = OpeningMotion.visibleRadius(width, pitch);
            for (double partial : new double[]{-0.499, 0, 0.499}) {
                assertTrue(width / 2.0 + (partial - side) * pitch < 0);
                assertTrue(width / 2.0 + (partial + side) * pitch > width);
            }
        }
    }

    @Test void bundleUsesTwoStaggeredReelsThenShowsEveryReward() {
        assertEquals(1, OpeningMotion.lanes(1));
        assertEquals(2, OpeningMotion.lanes(2));
        assertEquals(2, OpeningMotion.lanes(4));
        assertTrue(OpeningMotion.spin(3200, 0).landed());
        assertFalse(OpeningMotion.spin(3200, 1).landed());
        assertTrue(OpeningMotion.spin(3590, 1).landed());
        assertFalse(OpeningMotion.at(4739, 4, 4, false).summary());
        var summary = OpeningMotion.at(4740, 4, 4, false);
        assertTrue(summary.summary());
        assertEquals(0, summary.first());
        assertEquals(4, summary.count());
        assertTrue(OpeningMotion.at(8340, 4, 4, false).finished());
    }

    @Test void skippedAndReducedMotionStartWithResultsAndPageThroughOverflow() {
        var first = OpeningMotion.at(0, 5, 3, true);
        assertTrue(first.summary());
        assertEquals(0, first.first());
        assertEquals(3, first.count());
        var next = OpeningMotion.at(3600, 5, 3, true);
        assertEquals(3, next.first());
        assertEquals(2, next.count());
        assertTrue(OpeningMotion.at(7200, 5, 3, true).finished());
    }
}
