package dev.jeremydevv.exilesplus.opening;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OpeningMotionTest {
    @Test void crossesEveryBoundaryOnceAndStopsAtCenter() {
        var previous = OpeningMotion.spin(0, 0);
        assertEquals(OpeningMotion.TRAVEL, previous.distance());
        assertEquals(0, previous.crossed());
        for (int ms = 1; ms <= OpeningMotion.SPIN; ms++) {
            var frame = OpeningMotion.spin(ms, 0);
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

    @Test void everyRewardGetsItsOwnLandingBeforeTheSummary() {
        for (int rewards = 1; rewards <= 10; rewards++) {
            var opening = OpeningMotion.scene(0, rewards, 4, false);
            assertFalse(opening.summary());
            assertEquals(0, opening.first());
            assertEquals(rewards, opening.count());
            for (int lane = 0; lane < rewards; lane++) {
                int stop = OpeningMotion.stop(lane);
                assertFalse(OpeningMotion.spin(stop - 1, lane).landed());
                assertTrue(OpeningMotion.spin(stop, lane).landed());
                assertEquals(0, OpeningMotion.spin(stop, lane).distance());
                if (lane > 0) assertTrue(stop > OpeningMotion.stop(lane - 1));
            }
            long lastStop = OpeningMotion.stop(rewards - 1);
            assertFalse(OpeningMotion.scene(lastStop + 1149, rewards, 4, false).summary());
            var summary = OpeningMotion.scene(lastStop + 1150, rewards, 4, false);
            assertTrue(summary.summary());
            assertEquals(0, summary.first());
            assertEquals(Math.min(4, rewards), summary.count());
        }
        assertEquals(390, OpeningMotion.stop(1) - OpeningMotion.stop(0));
    }

    @Test void oversizedBundleFinishesAllReelPagesBeforeListingResults() {
        long firstPageEnds = OpeningMotion.stop(9) + 1150;
        var next = OpeningMotion.scene(firstPageEnds, 13, 4, false);
        assertFalse(next.summary());
        assertEquals(0, next.pageTime());
        assertEquals(10, next.first());
        assertEquals(3, next.count());
        long summaryStart = firstPageEnds + OpeningMotion.stop(2) + 1150;
        assertEquals(0, OpeningMotion.scene(summaryStart, 13, 4, false).first());
        assertEquals(12, OpeningMotion.scene(summaryStart + 10800, 13, 4, false).first());
        assertTrue(OpeningMotion.scene(summaryStart + 14400, 13, 4, false).finished());
    }

    @Test void packReelsFitAcrossGuiScales() {
        for (int[] size : new int[][]{{320, 240}, {427, 240}, {640, 360}, {1920, 1080}, {853, 280}}) {
            for (int count = 1; count <= 10; count++) {
                int width = size[0], height = size[1];
                var layout = OpeningMotion.layout(width, height, count);
                assertTrue(layout.bandHeight() <= height);
                assertTrue(layout.cardHeight() >= 22);
                assertEquals(Math.ceilDiv(count, layout.columns()), layout.rows());
                if (count <= 2) assertEquals(1, layout.columns());
                for (int lane = 0; lane < count; lane++) {
                    assertTrue(layout.left(width, lane) >= 0 && layout.right(width, lane) <= width);
                    if (lane % layout.columns() > 0)
                        assertTrue(layout.left(width, lane) >= layout.right(width, lane - 1));
                }
            }
        }
    }

    @Test void skippedAndReducedMotionStartWithResultsAndPageThroughOverflow() {
        var first = OpeningMotion.scene(0, 5, 3, true);
        assertTrue(first.summary());
        assertEquals(0, first.first());
        assertEquals(3, first.count());
        var next = OpeningMotion.scene(3600, 5, 3, true);
        assertEquals(3, next.first());
        assertEquals(2, next.count());
        assertTrue(OpeningMotion.scene(7200, 5, 3, true).finished());
    }
}
