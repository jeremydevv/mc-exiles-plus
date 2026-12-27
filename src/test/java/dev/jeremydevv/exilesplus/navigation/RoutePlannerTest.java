package dev.jeremydevv.exilesplus.navigation;

import static org.junit.jupiter.api.Assertions.*;
import java.util.ArrayList;
import java.util.Set;
import org.junit.jupiter.api.Test;
import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;

class RoutePlannerTest {
    private static RoutePlanner.Terrain grid(Set<Position> walkable) {
        return p -> {
            var next = new ArrayList<Position>();
            for (int[] d : new int[][] {{1,0},{-1,0},{0,1},{0,-1}}) {
                Position candidate = new Position(p.x()+d[0], p.y(), p.z()+d[1]);
                if (walkable.contains(candidate)) next.add(candidate);
            }
            return next;
        };
    }
    @Test void goesAroundBlockedTile() {
        Position start = new Position(0,0,0), goal = new Position(2,0,0);
        var terrain = grid(Set.of(start, goal, new Position(0,0,1), new Position(1,0,1), new Position(2,0,1)));
        var result = RoutePlanner.find(terrain, start, goal, 20).orElseThrow();
        assertEquals(5, result.positions().size());
        assertFalse(result.positions().contains(new Position(1,0,0)));
    }
    @Test void refusesUnknownAndRespectsBudget() {
        Position start = new Position(0,0,0), mid = new Position(1,0,0), goal = new Position(2,0,0);
        assertTrue(RoutePlanner.find(grid(Set.of(start, goal)), start, goal, 10).isEmpty());
        assertTrue(RoutePlanner.find(grid(Set.of(start, mid, goal)), start, goal, 1).isEmpty());
    }

    @Test void expansionLimitAloneCannotTurnADeadEndIntoAGuideRoute() {
        Position start = new Position(0,0,0), goal = new Position(100,0,0);
        RoutePlanner.Terrain terrain = p -> java.util.List.of(new Position(p.x() + 1,0,0));
        var result = new RoutePlanner.Search(terrain, start, goal, 12, 0, 48).advance(12, Long.MAX_VALUE);
        assertEquals(12, result.expanded());
        assertFalse(result.reached());
        assertEquals(java.util.List.of(start), result.positions());
    }
}
