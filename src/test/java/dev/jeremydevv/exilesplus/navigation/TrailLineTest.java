package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.navigation.TrailLine.Knot;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TrailLineTest {
    private static Position p(int x, int z) { return new Position(x, 1, z); }
    private static final WalkingTerrain OPEN = new WalkingTerrain((x,y,z) -> y == 0 ? 16 : 0);
    private static final List<Position> STAIRCASE = List.of(p(0,0),p(1,0),p(2,1),p(3,1),p(4,2),p(5,2));

    @Test void openGroundTakesOneAnyAngleSegment() {
        var knots = TrailLine.smooth(OPEN, STAIRCASE, 0).knots();
        assertEquals(List.of(new Knot(.5,1,.5,false), new Knot(5.5,1,2.5,false)), knots);
    }

    @Test void roundsFlatTurnsButKeepsEndPointsAndDiscreteActions() {
        var path = List.of(p(0,0),p(1,0),p(2,0),p(3,0),p(3,1),p(3,2),p(3,3),
                p(3,5), new Position(3, 2, 5), new Position(3,2,6));
        var line = TrailLine.smooth(OPEN, path, 1 << 6);
        var nodes = line.knots();
        assertEquals(new Knot(.5,1,.5,false), nodes.getFirst());
        assertEquals(new Knot(3.5,2,6.5,false), nodes.getLast());
        assertTrue(nodes.stream().anyMatch(n -> n.x() % 1 != .5 && n.z() % 1 != .5));
        int jump = nodes.indexOf(new Knot(3.5,1,3.5,true));
        assertTrue(jump >= 0);
        assertEquals(new Knot(3.5,1,5.5,false), nodes.get(jump + 1));
        assertEquals(new Knot(3.5,2,5.5,false), nodes.get(jump + 2));
    }

    @Test void rechecksTheSweptBodyWhenTerrainChanges() {
        var blocked = new HashSet<Position>();
        var terrain = new WalkingTerrain((x,y,z) -> blocked.contains(new Position(x,y,z)) ? -1 : y == 0 ? 16 : 0);
        var original = TrailLine.smooth(terrain, STAIRCASE, 0);
        assertTrue(original.stillClear(terrain));
        // The character's shoulder crosses this column before its center does.
        blocked.add(p(1,1));
        assertFalse(original.stillClear(terrain));
        var replacement = TrailLine.smooth(terrain, STAIRCASE, 0);
        assertNotEquals(original.knots(), replacement.knots());
    }

    @Test void hugsAnLShapedOneBlockLedgeWithAFullPlayersWidth() {
        var path = List.of(p(0,0),p(1,0),p(2,0),p(2,1),p(2,2));
        var terrain = new WalkingTerrain((x,y,z) -> y == 0 && path.contains(p(x,z)) ? 16 : 0);
        var nodes = TrailLine.smooth(terrain, path, 0).knots();
        for (int i = 1; i < nodes.size(); i++) {
            var a = nodes.get(i - 1);
            var b = nodes.get(i);
            for (int j = 0; j <= 50; j++) for (double dx : new double[]{-.3,.3})
                for (double dz : new double[]{-.3,.3}) {
                    int x = (int) Math.floor(a.x() + (b.x()-a.x()) * j / 50.0 + dx);
                    int z = (int) Math.floor(a.z() + (b.z()-a.z()) * j / 50.0 + dz);
                    assertTrue(path.contains(p(x,z)), "Body would leave the ledge");
                }
        }
    }
}
