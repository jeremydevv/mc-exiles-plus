package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.navigation.TrailLine;
import dev.jeremydevv.exilesplus.navigation.TrailLine.Knot;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TrailGeometryTest {
    @Test void jumpArcStartsAndEndsOnTheSlabsAndClearsTheGap() {
        var path = List.of(new Position(0, 80, 0), new Position(2, 80, 0, 8));
        var x = new ArrayList<Float>();
        var y = new ArrayList<Float>();
        TrailGeometry.draw((a,b,c,color) -> { x.add(a); y.add(b); }, TrailLine.raw(path, 1), null, .5, 80, .5);
        assertEquals(0, x.getFirst(), .001);
        assertEquals(2, x.getLast(), .001);
        assertEquals(.0625, y.getFirst(), .001);
        assertEquals(.5665, y.getLast(), .001);
        assertTrue(y.stream().anyMatch(v -> v > .90));
        assertEquals(0, x.size() % 4);
    }
    @Test void ladderRunsHaveVerticalMarksAndNoMisleadingHorizontalArrow() {
        for (int sign : new int[]{-1, 1}) {
            var path = List.of(new Position(0, 80, 0), new Position(0, 80 + sign, 0));
            assertNull(TrailGeometry.lead(TrailLine.raw(path, 0), null, .5, .5));
            var values = new ArrayList<Float>();
            TrailGeometry.draw((x, y, z, color) -> {
                assertTrue(Float.isFinite(x + y + z));
                values.add(y);
            }, TrailLine.raw(path, 0), null, .5, 80, 1.5);
            assertEquals(16, values.size());
            assertTrue(values.stream().anyMatch(y -> y * sign > .9));
        }
    }

    @Test void leadIsContinuousWhenTheNearestStepChanges() {
        var path = IntStream.range(0, 9).mapToObj(x -> new Position(x, 80, 0)).toList();
        var a = TrailGeometry.lead(TrailLine.raw(path, 0), null, 1, .5);
        var b = TrailGeometry.lead(TrailLine.raw(path.subList(1, 9), 0), TrailLine.raw(path, 0).knots().getFirst(), 1, .5);
        assertEquals(a, b);
        assertEquals(3.65, a.x(), .0001);
        assertEquals(80.86, a.y(), .0001);
        assertNull(TrailGeometry.lead(TrailLine.EMPTY, null, .5, .5));
        assertNull(TrailGeometry.lead(TrailLine.raw(path.subList(0, 2), 0), null, .5, .5));
    }

    @Test void headingTurnsAtACornerWithoutCuttingAcrossBlocks() {
        var path = List.of(new Position(0, 1, 0), new Position(1, 1, 0), new Position(2, 1, 0),
                new Position(3, 1, 0), new Position(3, 1, 1), new Position(3, 1, 2));
        var arrow = TrailGeometry.lead(TrailLine.raw(path, 0), null, .85, .5);
        assertEquals(3.5, arrow.x(), .0001);
        assertEquals(.5, arrow.z(), .0001);
        assertEquals(Math.sqrt(.5), arrow.dx(), .0001);
        assertEquals(arrow.dx(), arrow.dz(), .0001);
    }

    @Test void oneArrowAndThinGroundBandsClearTheVisibleSurface() {
        var path = List.of(new Position(0, 80, 0, 2), new Position(1, 80, 0, 2),
                new Position(2, 81, 0), new Position(3, 81, 1));
        var arrow = TrailGeometry.lead(TrailLine.raw(path, 0), null, .5, .5);
        List<Float> ys = new ArrayList<>();
        TrailGeometry.Sink out = (x, y, z, color) -> {
            assertTrue(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z));
            ys.add(y);
        };
        TrailGeometry.draw(out, TrailLine.raw(path, 0), null, 0, 80, 0);
        assertTrue(ys.stream().allMatch(y -> y > .125 && y < 1.10));
        int lines = ys.size();
        assertEquals(64, lines);
        ys.clear();
        TrailGeometry.draw(out, TrailLine.raw(path, 0), arrow, 0, 80, 0);
        assertEquals(0, ys.size() % 4);
        assertTrue(ys.size() < 1100);
        assertTrue(ys.stream().anyMatch(y -> y > 1.60));
    }

    @Test void markedAdjacentJumpClearsTheFrontFaceAndReturnsToTheTread() {
        var path = List.of(new Position(0,80,0),new Position(1,81,0,4));
        var heights = new ArrayList<Float>();
        TrailGeometry.draw((x,y,z,color) -> {
            if (x >= .5) assertTrue(y > 1.25, "Jump marks must clear the block");
            assertTrue(Math.abs(z) <= .061);
            heights.add(y);
        }, TrailLine.raw(path, 1), null, .5, 80, .5);
        assertEquals(72,heights.size());
        assertEquals(.0625,heights.getFirst(),.001);
        assertEquals(1.3165,heights.getLast(),.001);
    }

    @Test void fractionalKnotsUseWorldCoordinatesAndActualSegmentLengths() {
        var line = new TrailLine(List.of(new Knot(10.25, 80, -4.75, false),
                new Knot(10.5, 80, -4.75, false), new Knot(13.5, 80, -4.75, false)));
        var arrow = TrailGeometry.lead(line, null, 10.4, -4.75);
        assertEquals(13.05, arrow.x(), .0001);
        assertEquals(-4.75, arrow.z(), .0001);
        assertEquals(80.86, arrow.y(), .0001);
        assertEquals(1, arrow.dx(), .0001);
        var vertices = new ArrayList<Float>();
        TrailGeometry.draw((x, y, z, color) -> {
            assertTrue(y > .06 && y < .08);
            vertices.add(x);
        }, line, null, 10.25, 80, -4.75);
        assertEquals(-.06, vertices.getFirst(), .001);
        assertEquals(3.31, vertices.stream().max(Float::compare).orElseThrow(), .001);
        assertEquals(40, vertices.size());
    }

    @Test void denseCurvesDoNotGenerateAChevronAtEveryKnot() {
        var knots = IntStream.rangeClosed(0, 32).mapToObj(i -> new Knot(i * .125, 80, 0, false)).toList();
        var ticks = new ArrayList<Float>();
        TrailGeometry.draw((x, y, z, color) -> {
            if (y > .07) ticks.add(x);
        }, new TrailLine(knots), null, 0, 80, 0);
        assertEquals(32, ticks.size());
        assertEquals(.24, ticks.getFirst(), .001);
        assertEquals(3.69, ticks.getLast(), .001);
    }
}
