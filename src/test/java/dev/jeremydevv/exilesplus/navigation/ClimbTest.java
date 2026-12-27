package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static dev.jeremydevv.exilesplus.navigation.WalkingTerrain.*;
import static org.junit.jupiter.api.Assertions.*;

class ClimbTest {
    private static final Position FOOT = new Position(0, 1, 0), TOP = new Position(1, 7, 0);
    private static final class Tower implements Cells {
        Set<Integer> missing = new HashSet<>();
        int ceiling = Integer.MAX_VALUE;
        @Override public int height(int x, int y, int z) {
            if (z != 0 || x < -1 || x > 1) return BLOCKED;
            if (x == 0 && y == ceiling) return BLOCKED;
            return x == 1 ? y <= 6 ? FULL : CLEAR : y <= 0 ? FULL : CLEAR;
        }
        @Override public boolean climbable(int x, int y, int z) {
            return x == 0 && z == 0 && y >= 1 && y <= 6 && !missing.contains(y);
        }
    }

    @Test void usesARealRungForEveryVerticalStepBothWays() {
        var terrain = new WalkingTerrain(new Tower());
        for (var pair : new Position[][]{{FOOT,TOP},{TOP,FOOT}}) {
            var trail = RoutePlanner.find(terrain, pair[0], pair[1], 200).orElseThrow().positions();
            assertEquals(pair[1], trail.getLast());
            for (int i = 1; i < trail.size(); i++) assertTrue(terrain.valid(trail.get(i - 1), trail.get(i)));
            assertTrue(trail.contains(new Position(0,4,0)));
        }
        assertEquals(new Position(0,4,0), terrain.start(.5, 4.85, .5));
    }

    @Test void blocksMissingRungsAndOverheadObstacles() {
        var tower = new Tower();
        var terrain = new WalkingTerrain(tower);
        tower.missing.add(3);
        assertTrue(RoutePlanner.find(terrain, FOOT, TOP, 200).isEmpty());
        assertFalse(terrain.valid(new Position(0,3,0), new Position(0,4,0)));
        tower.missing.clear();
        tower.ceiling = 5;
        assertTrue(RoutePlanner.find(terrain, FOOT, TOP, 200).isEmpty());
        assertFalse(terrain.valid(new Position(0,3,0), new Position(0,4,0)));
    }
}
