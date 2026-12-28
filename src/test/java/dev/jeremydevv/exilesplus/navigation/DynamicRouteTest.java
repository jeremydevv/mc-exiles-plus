package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DynamicRouteTest {
    // All assertions use the current fixture geometry or the requested destination.
    // Translations, rotations, route direction and bridge spacing vary independently.
    private record Frame(int x, int y, int z, int dx, int dz) {
        Position at(int u, int v) { return new Position(x + dx*u - dz*v, y, z + dz*u + dx*v); }
        int u(int px, int pz) { return (px-x)*dx + (pz-z)*dz; }
        int v(int px, int pz) { return (pz-z)*dx - (px-x)*dz; }
    }

    private static final class World implements WalkingTerrain.Cells {
        final Frame frame;
        final int bridgeOffset;
        boolean river, oldBridge = true, bypass, closedPin, captured, release;
        World(Frame frame, int bridgeOffset) { this.frame = frame; this.bridgeOffset = bridgeOffset; }

        boolean floor(int x, int z) {
            int u = frame.u(x,z), v = frame.v(x,z);
            if (Math.abs(u) > 18 || Math.abs(v) > 10) return false;
            return !river || Math.abs(u) > 2 || oldBridge && v == 0 || bypass && v == bridgeOffset;
        }

        @Override public int height(int x, int y, int z) {
            if (!floor(x,z)) return WalkingTerrain.CLEAR;
            if (closedPin && x == frame.x && z == frame.z && y >= frame.y && y <= frame.y + 1)
                return WalkingTerrain.FULL;
            return y < frame.y ? WalkingTerrain.FULL : WalkingTerrain.CLEAR;
        }

        @Override public RoutePlanner.Capture<WalkingTerrain.Cells> capture(Position start, Position end, int horizon) {
            if (captured) return null;
            captured = true;
            var copy = new World(frame, bridgeOffset);
            copy.river = river;
            copy.oldBridge = oldBridge;
            copy.bypass = bypass;
            copy.closedPin = closedPin;
            return nanos -> release ? copy : null;
        }
    }

    private static WikiPoi goal(Position p) {
        return new WikiPoi("test","Destination","safe","camp",p.x()+.5,p.y(),p.z()+.5,"","");
    }

    private static void tick(WalkingGuide guide, WikiPoi goal, Position p) {
        guide.tick(goal,p.x()+.5,p.y(),p.z()+.5);
    }

    private static void checkTrail(World w, List<Position> trail) {
        for (int i = 0; i < trail.size(); i++) {
            Position p = trail.get(i);
            assertEquals(w.frame.y,p.y());
            assertTrue(w.floor(p.x(),p.z()), () -> "Trail over missing support at " + p);
            if (i == 0) continue;
            Position prev = trail.get(i-1);
            int dx = Math.abs(prev.x()-p.x()), dz = Math.abs(prev.z()-p.z());
            assertTrue(dx <= 1 && dz <= 1, "The five-block river requires a bridge");
            if (dx != 0 && dz != 0) {
                assertTrue(w.floor(prev.x(),p.z()));
                assertTrue(w.floor(p.x(),prev.z()));
            }
        }
    }

    private static Frame frame(Random random, int turn) {
        return new Frame(random.nextInt(2048)-1024, random.nextInt(170)-32, random.nextInt(2048)-1024,
                turn == 0 ? 1 : turn == 2 ? -1 : 0, turn == 1 ? 1 : turn == 3 ? -1 : 0);
    }

    @Test void movingPlayerCanRecoverWhenTheBridgeChangesDuringOrAfterCapture() throws Exception {
        var random = new Random(0x42e159);
        for (int n = 0; n < 32; n++) {
            Frame f = frame(random,n%4);
            int sign = n%8 < 4 ? 1 : -1;
            var w = new World(f, (random.nextBoolean()?1:-1)*(3+random.nextInt(5)));
            w.river = true;
            var guide = new WalkingGuide(new WalkingTerrain(w));
            Position player = f.at(-sign*(5+random.nextInt(4)),0);
            var target = goal(f.at(sign*(7+random.nextInt(4)),0));
            tick(guide,target,player);
            assertTrue(w.captured);
            if (n%2 == 0) {
                w.release = true;
                awaitTrail(guide,target,player);
            }
            w.oldBridge = false;
            player = f.at(-sign*5,Integer.signum(w.bridgeOffset));
            w.release = true;
            // Either bridge may be unavailable for several ticks.
            int restore = 3+random.nextInt(25);
            boolean usedBypass = false;
            for (int i=0; i<1500; i++) {
                if (i == restore) w.bypass = true;
                tick(guide,target,player);
                var trail = guide.visible();
                checkTrail(w,trail);
                if (guide.status() == WalkingGuide.Status.ARRIVED) break;
                if (trail.size()>1) {
                    player = trail.get(1);
                    usedBypass |= f.u(player.x(),player.z()) == 0 && f.v(player.x(),player.z()) == w.bridgeOffset;
                } else Thread.sleep(1);
            }
            assertEquals(WalkingGuide.Status.ARRIVED,guide.status(),"course " + n);
            assertTrue(usedBypass);
            guide.clear();
        }
    }

    private static List<Position> awaitTrail(WalkingGuide guide, WikiPoi target, Position p) throws Exception {
        for (int i=0; i<1500; i++) {
            tick(guide,target,p);
            if (!guide.visible().isEmpty()) return guide.visible();
            Thread.sleep(1);
        }
        throw new AssertionError("No trail to the known reachable destination");
    }

    @Test void aDisplayedSprintJumpDropsOutWhenItsRequirementsChange() throws Exception {
        var random = new Random(0xab912);
        for (int n = 0; n < 24; n++) {
            Frame f = frame(random, n % 4);
            int span = 3 + (n % 2);
            class Lane implements WalkingTerrain.Cells {
                boolean landingLoaded = true, headroom = true;
                @Override public boolean loaded(int x, int z) {
                    return landingLoaded || f.u(x,z) != span;
                }
                @Override public int height(int x, int y, int z) {
                    int u = f.u(x,z);
                    if (!loaded(x,z) || f.v(x,z) != 0 || u < -12 || u > span + 12)
                        return WalkingTerrain.BLOCKED;
                    if (!headroom && u == 1 && y == f.y + 2) return WalkingTerrain.FULL;
                    return (u <= 0 || u >= span) && y < f.y ? WalkingTerrain.FULL : WalkingTerrain.CLEAR;
                }
            }
            var lane = new Lane();
            var guide = new WalkingGuide(new WalkingTerrain(lane));
            var start = f.at(-4-random.nextInt(2),0);
            var target = goal(f.at(span+5,0));
            guide.sprintAvailable(true);
            var path = awaitTrail(guide,target,start);
            assertTrue(path.contains(f.at(0,0)) && path.contains(f.at(span,0)));
            switch (n % 3) {
                case 0 -> lane.landingLoaded = false;
                case 1 -> lane.headroom = false;
                case 2 -> guide.sprintAvailable(false);
            }
            // The change occurs while the takeoff and landing are already visible.
            tick(guide,target,start);
            for (Position p : guide.visible()) assertTrue(f.u(p.x(),p.z()) <= 0);
            lane.landingLoaded = lane.headroom = true;
            guide.sprintAvailable(true);
            assertTrue(awaitTrail(guide,target,start).contains(f.at(span,0)));
            guide.clear();
        }
    }

    @Test void reopeningThePinInvalidatesAnOldArrivalEvenWhenEveryStepIsStillWalkable() throws Exception {
        var random = new Random(0x793b01);
        for (int n=0; n<16; n++) {
            Frame f = frame(random,n%4);
            var w = new World(f,0);
            w.closedPin = true;
            var guide = new WalkingGuide(new WalkingTerrain(w));
            Position player = f.at(-10 - random.nextInt(3),0);
            Position pin = f.at(0,0);
            var target = goal(pin);
            tick(guide,target,player);
            assertTrue(w.captured);
            if (n%2 == 0) {
                w.release = true;
                Position proxy = awaitTrail(guide,target,player).getLast();
                assertTrue(proxy.distanceSquared(pin.x()+.5,pin.y(),pin.z()+.5) > 2.25);
            }
            w.closedPin = false;
            w.release = true;
            boolean updated = false;
            for (int i=0; i<1500; i++) {
                tick(guide,target,player);
                var trail = guide.visible();
                if (guide.status() == WalkingGuide.Status.FOLLOW && !trail.isEmpty()) {
                    double distance = trail.getLast().distanceSquared(pin.x()+.5,pin.y(),pin.z()+.5);
                    assertTrue(distance <= 2.25,"Completed trail still ends at the old stall approach");
                    updated = true;
                    break;
                }
                Thread.sleep(1);
            }
            assertTrue(updated);
            guide.clear();
        }
    }
}
