package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.List;
import org.junit.jupiter.api.Test;
import static dev.jeremydevv.exilesplus.navigation.WalkingTerrain.*;
import static org.junit.jupiter.api.Assertions.*;

class JumpRouteTest {
    @Test void recessedApproachesCanRequireAJumpEvenOnAlignedStairs() {
        var terrain = new WalkingTerrain(new Cells() {
            @Override public int height(int x, int y, int z) {
                if (x == 0 && y == 0) return 12;
                return x == 1 && y == 1 ? FULL : CLEAR;
            }
            @Override public boolean stair(int x, int y, int z, int dx, int dz) {
                return x == 1 && y == 1 && dx == 1;
            }
        });
        var from = new Position(0, 0, 0, 12);
        var to = new Position(1, 2, 0);
        assertTrue(terrain.valid(from, to));
        assertTrue(terrain.requiresJump(from, to));
        assertFalse(terrain.requiresJump(new Position(0, 0, 0, 15), to));
    }

    @Test void descendingGapJumpChecksHazardsAtTheLowerLevel() {
        var cells = new Cells() {
            boolean hazard;
            @Override public int height(int x, int y, int z) {
                if (z != 0 || x < 0 || x > 2) return BLOCKED;
                if (x == 1) return hazard && y == -1 ? BLOCKED : CLEAR;
                return y == (x == 0 ? 1 : 0) ? FULL : CLEAR;
            }
        };
        var terrain = new WalkingTerrain(cells);
        var from = new Position(0, 2, 0);
        var to = new Position(2, 1, 0);
        assertTrue(terrain.valid(from, to));
        cells.hazard = true;
        assertFalse(terrain.valid(from, to));
        assertFalse(terrain.neighbors(from).contains(to));
    }

    private static final Position START = new Position(0, 1, 0);
    private static final Position LANDING = new Position(2, 1, 0, 8);

    static final class Bridge implements Cells {
        boolean roof, unloaded, hazard, missing, middle;
        @Override public boolean loaded(int x, int z) { return x != 1 || !unloaded; }
        @Override public int height(int x, int y, int z) {
            if (z != 0 || x < 0 || !loaded(x, z)) return BLOCKED;
            if (x == 1) {
                if (hazard && y == 0) return BLOCKED;
                if (roof && y == 3 || middle && y == 1) return FULL;
                return CLEAR;
            }
            if (x == 2 && missing) return CLEAR;
            if (x >= 2 && y == 1) return 8;
            return y == 0 ? FULL : CLEAR;
        }
    }

    @Test void aVerifiedGapCanBeCrossedAndReversed() {
        var terrain = new WalkingTerrain(new Bridge());
        assertEquals(List.of(START,LANDING), RoutePlanner.find(terrain, START, LANDING, 100).orElseThrow().positions());
        assertEquals(List.of(LANDING,START), RoutePlanner.find(terrain, LANDING, START, 100).orElseThrow().positions());
        assertTrue(terrain.valid(START, LANDING));
        assertTrue(terrain.valid(LANDING, START));
    }

    @Test void wallsUnknownsHazardsAndMissingLandingsAreNeverJumpTargets() {
        var bridge = new Bridge();
        var terrain = new WalkingTerrain(bridge);
        bridge.unloaded = true;
        assertFalse(terrain.valid(START,LANDING));
        bridge.unloaded = false;
        bridge.roof = true;
        assertFalse(terrain.valid(START,LANDING));
        bridge.roof = false;
        bridge.hazard = true;
        assertFalse(terrain.valid(START,LANDING));
        bridge.hazard = false;
        bridge.middle = true;
        assertFalse(terrain.valid(START,LANDING));
        bridge.middle = false;
        bridge.missing = true;
        assertTrue(terrain.neighbors(START).isEmpty());
        assertFalse(terrain.valid(START,LANDING));
        assertTrue(RoutePlanner.find(terrain, START, new Position(3,1,0,8), 100).isEmpty());
    }

    @Test void anAirbornePlayerDoesNotNeedAFloorInTheGap() {
        var guide = new WalkingGuide(new WalkingTerrain(new Bridge()));
        var goal = new WikiPoi("test","Place","safe","camp-safe",24.5,1.5,.5,"","");
        for (int i=0; i<100 && guide.visible().isEmpty(); i++) guide.tick(goal,.5,1,.5);
        for (double x = .8; x < 2.35; x += .1) {
            guide.tick(goal,x,2.23,.5,false);
            assertEquals(List.of(START, LANDING), guide.visible().subList(0,2));
        }
        guide.tick(goal,2.5,1.5,.5);
        assertEquals(LANDING,guide.visible().getFirst());
        assertEquals(0,guide.routeGaps());
        assertEquals(1,guide.searchStarts());
    }

    @Test void slabDiagonalsRequireBothSidesAndAFullWidthClearance() {
        var cells = new Cells() {
            boolean low, missing;
            public int height(int x,int y,int z) {
                if (low && x == 1 && z == 0 && y == 3) return FULL;
                if (missing && x == 1 && z == 0) return CLEAR;
                if (z == 1 && y == 1) return 8;
                return y == 0 ? FULL : CLEAR;
            }
        };
        var terrain = new WalkingTerrain(cells);
        var high = new Position(1,1,1,8);
        assertTrue(terrain.valid(START, high));
        assertTrue(terrain.valid(high, START));
        assertTrue(terrain.neighbors(START).contains(high));
        cells.low = true;
        assertFalse(terrain.valid(START, high));
        assertFalse(terrain.neighbors(START).contains(high));
        cells.low = false;
        cells.missing = true;
        assertFalse(terrain.valid(START, high));
    }

    @Test void risesFromRecessedPathsAndRejectsImpossibleSteps() {
        var cells = new Cells() {
            int height = 15;
            public int height(int x,int y,int z) {
                if (z != 0 || x < 0 || x > 1) return BLOCKED;
                if (x == 0 && y == 0) return height;
                return x == 1 && y == 1 ? FULL : CLEAR;
            }
        };
        var terrain = new WalkingTerrain(cells);
        var next = new Position(1,2,0);
        for (int fraction : new int[]{15,14,12,8}) {
            cells.height = fraction;
            var from = new Position(0,0,0,fraction);
            assertEquals(fraction >= 12, terrain.valid(from,next));
            assertEquals(fraction >= 12, RoutePlanner.find(terrain, from, next, 8).isPresent());
        }
    }

    @Test void aShallowTrenchOffersALevelJumpInsteadOfForcingADrop() {
        var terrain = new WalkingTerrain((x,y,z) -> {
            if (z != 0 || x < 0) return BLOCKED;
            return y <= (x == 1 ? -1 : 0) ? FULL : CLEAR;
        });
        var next = new Position(2,1,0);
        assertTrue(terrain.neighbors(START).contains(new Position(1,0,0)));
        assertTrue(terrain.neighbors(START).contains(next));
        assertTrue(terrain.valid(START, next));
        assertTrue(terrain.requiresJump(START, next));
    }

    @Test void jumpShoulderCanBeAirButNeverAWallOrAnUnknownColumn() {
        var cells = new Cells() {
            boolean wall, unloaded;
            @Override public boolean loaded(int x, int z) { return !unloaded || z == 0; }
            public int height(int x, int y, int z) {
                if (z == 0) return y == 0 ? FULL : CLEAR;
                return wall ? BLOCKED : CLEAR;
            }
        };
        var terrain = new WalkingTerrain(cells);
        var guide = new WalkingGuide(terrain);
        var goal = new WikiPoi("camp","Camp","safe","camp-safe",20.5,1,.5,"","");
        for (int i=0; i<100 && guide.visible().isEmpty(); i++) guide.tick(goal,.5,1,.5);
        assertFalse(guide.visible().isEmpty());
        guide.tick(goal,1.5,2.21,1.4,false);
        assertEquals(1,guide.timing().airborneHolds());
        assertEquals(0,guide.routeGaps());
        assertFalse(guide.visible().isEmpty());
        assertFalse(terrain.besideAirborneStep(START,.5,3.0,1.4));
        assertFalse(terrain.besideAirborneStep(START,.5,2.2,1.9));
        cells.unloaded = true;
        assertFalse(terrain.besideAirborneStep(START,.5,2.2,1.4));
        cells.unloaded = false;
        cells.wall = true;
        guide.tick(goal,1.5,2.21,1.4,false);
        assertTrue(guide.visible().isEmpty());
        assertEquals(1,guide.routeGaps());
    }

    @Test void theTrailMarksTrueJumpsAndLeavesSlabsAndStairsContinuous() {
        var cells = new Cells() {
            @Override public boolean stair(int x, int y, int z, int dx, int dz) {
                return x == 2 && dx == 1;
            }
            public int height(int x, int y, int z) {
                if (z != 0 || x < 0) return BLOCKED;
                if (x == 1 && y == 2) return CLEAR;
                if (x == 3 && y == 3) return 8;
                return y <= Math.min(2,x) ? FULL : CLEAR;
            }
        };
        var terrain = new WalkingTerrain(cells);
        assertTrue(terrain.requiresJump(START,new Position(1,2,0)));
        assertFalse(terrain.requiresJump(new Position(1,2,0),new Position(2,3,0)));
        assertFalse(terrain.requiresJump(new Position(2,3,0),new Position(3,3,0,8)));
        var guide = new WalkingGuide(terrain);
        var goal = new WikiPoi("camp","Camp","safe","camp-safe",18.5,3,.5,"","");
        for (int i=0; i<100 && guide.visible().isEmpty(); i++) guide.tick(goal,.5,1,.5);
        assertEquals(1,guide.jumpMask());
        assertEquals(1,guide.timing().acceptedJumps());
        assertEquals(2,guide.timing().acceptedHalfSteps());
        guide.tick(goal,1.5,2,.5);
        assertEquals(0,guide.jumpMask());
        guide.clear();
        assertEquals(0,guide.jumpMask());
    }
}
