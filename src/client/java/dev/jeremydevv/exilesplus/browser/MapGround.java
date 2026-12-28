package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.navigation.SurveyCorridor;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import dev.jeremydevv.exilesplus.poi.WikiMapData.Ground;
import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import java.util.BitSet;
import java.util.ArrayList;
import java.util.List;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.zip.GZIPInputStream;

/** North-up relief from the wiki's public 2 m terrain survey. No web page, script execution or copied shaders. */
final class MapGround implements SurveyCorridor.Source {
    static final int CELL = 2;
    static final int OCEAN = 0xff193443;
    final Ground grid;
    final byte[] pixels;  // RGBA8, ready for one GPU upload
    private java.util.List<MapLimits.Region> regions;
    java.util.List<MapLimits.Region> regions() { return regions; }

    /** A buried wiki pin may share a map column with an unrelated roof or hillside.
     * Approach from its associated public stop, then leave the descent to loaded blocks. */
    @Override public Position surveyGoal(Position start, Position destination, WikiPoi approach) {
        int here = index(start.x() + .5, start.z() + .5);
        double remaining = Math.hypot(start.x() - destination.x(), start.z() - destination.z());
        // One surface per column cannot explain how to travel between stacked floors.
        if (remaining < CELL && Math.abs(start.surfaceY() - destination.surfaceY()) > 2) return null;
        int cell = index(destination.x() + .5, destination.z() + .5);
        // The lower layer is sampled only once per 4 m square. If it disagrees
        // with a nearby endpoint, use local collision geometry for that floor.
        if (remaining <= 32 && (uncertainLowerFloor(here, start) || uncertainLowerFloor(cell, destination)))
            return null;
        boolean swimming = swimsTo(start) || swimsTo(destination);
        if (here >= 0 && departureCell(here, start.x() + .5, start.z() + .5, start.surfaceY(), swimming) < 0)
            return null;
        if (cell < 0 || height(cell) + 1 - destination.surfaceY() <= 7)
            return destination;
        if (here >= 0 && remaining <= 80 && height(here) + 1 - start.surfaceY() > 7) return null;
        // The pin may straddle a sample boundary. A good landing right beside it
        // takes precedence over a farther association from the wiki.
        for (int dz = -4; dz <= 4; dz += CELL) for (int dx = -4; dx <= 4; dx += CELL) {
            int nearby = index(destination.x() + .5 + dx, destination.z() + .5 + dz);
            if (nearby >= 0 && cost(nearby) > 0 && Math.abs(height(nearby) + 1 - destination.surfaceY()) <= 3)
                return destination;
        }
        if (remaining <= 32) return null;
        if (approach == null) return destination;
        int stop = index(approach.x(), approach.z());
        if (stop < 0 || cost(stop) == 0 || Math.abs(height(stop) + 1 - approach.y()) > 7)
            return destination;
        double lastLeg = Math.hypot(approach.x() - destination.x(), approach.z() - destination.z());
        if (lastLeg > 96) return destination;
        if (approach.distanceSquared(start.x() + .5, start.surfaceY(), start.z() + .5) <= 12 * 12
                || remaining <= lastLeg && remaining <= 80) return null;
        return new Position((int) Math.floor(approach.x()), (int) Math.floor(approach.y()), (int) Math.floor(approach.z()));
    }

    private boolean uncertainLowerFloor(int cell, Position endpoint) {
        return cell >= 0 && lowerCells.get(cell) && Math.abs(height(cell) + 1 - endpoint.surfaceY()) >= 1;
    }

    @Override public boolean swimsTo(Position goal) {
        int cell = index(goal.x() + .5, goal.z() + .5);
        return waterDestination(cell) && Math.abs(height(cell) - goal.surfaceY()) <= 7;
    }

    @Override public List<Position> plan(Position start, Position goal, WikiPoi spawn, List<Position> avoid) {
        var turns = MapRoute.estimate(this, new MapRoute.Point(start.x() + .5, start.z() + .5),
                new MapRoute.Point(goal.x() + .5, goal.z() + .5),
                spawn == null ? null : new MapRoute.Point(spawn.x(), spawn.z()),
                avoid.stream().map(p -> new MapRoute.Point(p.x(), p.z())).toList(), swimsTo(start) || swimsTo(goal), goal.surfaceY(), start.surfaceY());
        var cells = new ArrayList<Position>();
        int previous = -1;
        for (var turn : turns) {
            int end = index(turn.x(), turn.z());
            if (end == previous) continue;
            if (previous < 0) {
                cells.add(waypoint(end));
            } else {
                int dx = Integer.compare(end % grid.columns(), previous % grid.columns());
                int dz = Integer.compare(end / grid.columns(), previous / grid.columns());
                int length = Math.max(Math.abs(end % grid.columns() - previous % grid.columns()),
                        Math.abs(end / grid.columns() - previous / grid.columns()));
                for (int step = 1; step <= length; step++)
                    cells.add(waypoint(previous + step * (dx + dz * grid.columns())));
            }
            previous = end;
        }
        if (!cells.isEmpty()) {
            Position first = cells.getFirst();
            if (index(first.x(), first.z()) == index(start.x(), start.z())
                    && Math.abs(first.surfaceY() - start.surfaceY()) <= 1)
                cells.set(0, start);
            Position last = cells.getLast();
            if (index(last.x(), last.z()) == index(goal.x(), goal.z()) && last.surfaceY() == goal.surfaceY()) {
                if (cells.size() == 1 && last.equals(start) && !last.equals(goal)) cells.add(goal);
                else cells.set(cells.size() - 1, goal);
            }
        }
        return List.copyOf(cells);
    }

    private Position waypoint(int cell) {
        return new Position(x(cell), waterDestination(cell) ? height(cell) : height(cell) + 1, z(cell));
    }

    private final short[] surface;
    private final byte[] travel;
    private final BitSet lowerCells = new BitSet();
    private final BitSet waterCells = new BitSet();
    final java.util.concurrent.locks.ReentrantLock routeLock = new java.util.concurrent.locks.ReentrantLock();
    MapRoute.Tree spawnTree;
    MapRoute.Tree swimTree;

    private MapGround(Ground grid) {
        this.grid = grid;
        int cells = grid.columns() * grid.rows();
        pixels = new byte[cells * 4];
        surface = new short[cells];
        travel = new byte[cells];
    }

    int x(int cell) { return grid.x() + (cell % grid.columns()) * CELL + 1; }
    int z(int cell) { return grid.z() + (cell / grid.columns()) * CELL + 1; }
    int index(double x, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(z)) return -1;
        int col = (int) Math.floor((x - grid.x()) / CELL), row = (int) Math.floor((z - grid.z()) / CELL);
        return col < 0 || row < 0 || col >= grid.columns() || row >= grid.rows() ? -1 : row * grid.columns() + col;
    }
    boolean surveyed(double x, double z) {
        int cell = index(x, z);
        return cell >= 0 && surface[cell] != Short.MIN_VALUE;
    }
    int height(int cell) { return surface[cell]; }
    int cost(int cell) { return travel[cell] & 255; }

    boolean waterDestination(int cell) { return cell >= 0 && waterCells.get(cell); }

    boolean passable(int cell, boolean swimming) {
        return cost(cell) != 0 || (swimming && waterDestination(cell));
    }

    // The same X/Z can mean a cave floor, bridge deck or rooftop. A displaced
    // departure is a waypoint for the live guide to join, never an inferred edge.
    int departureCell(int first, double x, double z, double y, boolean swimming) {
        if (!Double.isFinite(y)) return first;
        if (passable(first, swimming) && Math.abs(waypoint(first).surfaceY() - y) <= 7) return first;
        int best = -1;
        double bestDistance = 12 * 12;
        for (int dz = -6; dz <= 6; dz++) for (int dx = -6; dx <= 6; dx++) {
            int cell = index(x + dx * CELL, z + dz * CELL);
            if (cell < 0 || !passable(cell, swimming)) continue;
            double dy = waypoint(cell).surfaceY() - y;
            if (Math.abs(dy) > 3) continue;
            double sx = x(cell) - x, sz = z(cell) - z;
            double distance = sx * sx + sz * sz + dy * dy;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = cell;
            }
        }
        return best;
    }

    /** Adjacent cells only. Both sides of a diagonal must also admit the two cardinal steps. */
    int stepCost(int cell, int next) {
        return stepCost(cell, next, false);
    }

    int stepCost(int cell, int next, boolean swimming) {
        int width = grid.columns();
        int dx = next % width - cell % width;
        int dz = next / width - cell / width;
        if (Math.abs(dx) > 1 || Math.abs(dz) > 1 || cell == next
                || !passable(cell, swimming) || !passable(next, swimming)) return 0;
        int rise = Math.abs(height(next) - height(cell));
        boolean diagonal = dx != 0 && dz != 0;
        // The public survey often rounds dry ground to even levels. A single 4-block
        // contour is a costly hint, and only a live block check can confirm a crossing.
        boolean wet = waterDestination(cell) || waterDestination(next);
        if (rise > 4 || (rise == 4 && (wet || diagonal || height(cell) % 2 != 0))) return 0;
        if (diagonal && (!clearSide(cell, cell + dx, next, swimming)
                || !clearSide(cell, cell + dz * width, next, swimming))) return 0;
        if (wet) return (diagonal ? 63 : 45) + 6 * rise * rise;
        // Two adjoining road cells are better evidence than one decorative paved block.
        boolean road = cost(cell) == 1 && cost(next) == 1;
        int surface = road ? 0 : Math.max(4, cost(next)) + 2;
        int slope = road && rise <= 2 ? 3 : 6;
        // A contour steeper than one block per horizontal block can conceal a wall.
        // Budget a 56-block road detour (28 cardinal survey steps) before taking
        // an unconfirmed ledge. Keep it available when it is the only approach.
        int ledge = rise > CELL ? 28 * 10 : 0;
        return (diagonal ? 14 : 10) + surface + slope * rise * rise + ledge;
    }

    private boolean clearSide(int from, int side, int to, boolean swimming) {
        return passable(side, swimming) && Math.abs(height(side) - height(from)) <= 3
                && Math.abs(height(side) - height(to)) <= 3;
    }

    static int byteLength(Ground grid) {
        int count = grid.columns() * grid.rows();
        return 6 * count + 3 * (count / 4) + 4 * Math.ceilDiv(grid.columns(), 8) * Math.ceilDiv(grid.rows(), 8);
    }

    static MapGround decode(Ground grid, byte[] compressed) throws IOException {
        byte[] data;
        try (var stream = new GZIPInputStream(new ByteArrayInputStream(compressed), 65536)) {
            data = new byte[byteLength(grid)];
            if (stream.readNBytes(data, 0, data.length) != data.length || stream.read() != -1)
                throw new IOException("Unexpected wiki terrain size");
        }
        MapGround out = new MapGround(grid);
        out.render(data);
        return out;
    }

    private static int elevation(byte[] data, int at) {
        return (data[at] & 255) | ((data[at + 1] & 3) << 8);
    }

    private void render(byte[] data) throws IOException {
        int width = grid.columns(), height = grid.rows(), n = width * height;
        var limits = new MapLimits(width, height);
        var bridges = new IntArrayFIFOQueue();
        int filled = 0;
        for (int i = 0; i < n; i++) {
            int p = 3 * i;
            int altitude = elevation(data, p);
            if (altitude == 0) {
                surface[i] = Short.MIN_VALUE;
                limits.blank(i % width, i / width);
                pixel(i, OCEAN >> 16 & 255, OCEAN >> 8 & 255, OCEAN & 255);
                continue;
            }
            int col = i % width;
            filled++;
            int flags = data[p + 1] & 255;
            boolean water = (flags & 4) != 0, lava = (flags & 32) != 0, woods = (flags & 16) != 0;
            if (water && !lava) waterCells.set(i);
            boolean overhang = (data[p + 2] & 32) != 0;
            int floor = altitude;
            boolean submerged = false;
            if (overhang && !water) {
                int aux = n * 6 + 3 * (((i / width) >> 1) * (width >> 1) + (col >> 1));
                int lower = elevation(data, aux);
                if (lower > 0 && altitude - lower >= (woods ? 5 : 3)) {
                    int lowerClass = data[aux + 2] & 31;
                    if (lowerClass == 22 || lowerClass == 23) {
                        // A dry road roof above water can be a bridge deck. Never route
                        // along the water under a canopy or an unmarked overhang.
                        if ((flags & 128) == 0) {
                            floor = lower;
                            submerged = true;
                        } else if (!lava && !woods) bridges.enqueue(i);
                    } else floor = lower;
                }
            }
            if (floor < altitude && !submerged) lowerCells.set(i);
            surface[i] = (short) (floor - 64);
            // This coarse surface is advisory. Live player-sized clearance is checked separately.
            travel[i] = (byte) (lava || water || submerged ? 0 : woods ? 9 : (flags & 128) != 0 ? 1 : overhang ? 7 : 4);
            int rgb = 3 * n + p;
            int r = data[rgb] & 255, g = data[rgb + 1] & 255, b = data[rgb + 2] & 255;
            int west = col == 0 ? altitude : elevation(data, p - 3);
            int north = i < width ? altitude : elevation(data, p - 3 * width);
            int shade = Math.clamp((altitude - west) * 6 + (altitude - north) * 9, -53, 32);
            int light = 242 + shade;
            if (water) {
                r = 38; g = 129; b = 165;
                if ((flags & 8) != 0) { r = 77; g = 178; b = 193; }
            } else if (lava) {
                r = 178; g = 73; b = 36;
            }
            pixel(i, (r * light >> 8) + 6, (g * light >> 8) + 6, (b * light >> 8) + 8);
        }
        if (filled < n / 32 || filled == 0) throw new IOException("Empty terrain survey");
        extendDecks(data, bridges);
        regions = limits.regions(grid);
        if (regions.isEmpty()) throw new IOException("No visible survey area");
    }

    /** A deck can run over dry ground before it meets the shore. Continue the top
     * surface only along a coherent strip near the confirmed water crossing. */
    private void extendDecks(byte[] data, IntArrayFIFOQueue bridges) {
        int width = grid.columns();
        var seen = new BitSet();
        int[] neighbors = {-width, -1, 1, width};
        for (int depth = 0; depth < 12 && !bridges.isEmpty(); depth++) {
            int count = bridges.size();
            for (int i = 0; i < count; i++) {
                int cell = bridges.dequeueInt();
                if (seen.get(cell)) continue;
                seen.set(cell);
                int top = elevation(data, 3 * cell) - 64;
                surface[cell] = (short) top;
                lowerCells.clear(cell);
                for (int delta : neighbors) {
                    int next = cell + delta;
                    if (next < 0 || next >= surface.length || seen.get(next) || cost(next) == 0) continue;
                    if (Math.abs(cell % width - next % width) > 1 || (data[3 * next + 1] & 16) != 0) continue;
                    if ((data[3 * next + 2] & 32) == 0) continue;
                    if (Math.abs(elevation(data, 3 * next) - 64 - top) <= 4) bridges.enqueue(next);
                }
            }
        }
    }

    private void pixel(int i, int r, int g, int b) {
        int p = i * 4;
        pixels[p] = (byte) Math.min(255, r);
        pixels[p + 1] = (byte) Math.min(255, g);
        pixels[p + 2] = (byte) Math.min(255, b);
        pixels[p + 3] = (byte) 255;
    }
}
