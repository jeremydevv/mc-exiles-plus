package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.MinecraftCells.Sample;
import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.navigation.WalkingTerrain.Surface;
import java.util.IdentityHashMap;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Client thread copies compact block palettes, never a live chunk or world. Immutable block states
 * are only identity keys on the worker. No block behavior, shape queries or loading happens there.
 */
final class RouteSnapshot implements WalkingTerrain.Cells {
    static final int MAX_VERTICAL_REACH = 64;
    private final int left, north, bottom, width, depth, height;
    private final boolean[] loaded;
    private final PalettedContainer<BlockState>[] sections;
    private final IdentityHashMap<BlockState, Sample> samples;

    @SuppressWarnings("unchecked")
    private RouteSnapshot(ClientLevel world, Position origin, Position target, int horizon) {
        // Bound the copied volume even if view distance is large. More distant sections are
        // re-sampled as the corridor advances. Artificial edges are solid, never unloaded goals.
        // Only an explicitly widened retry needs the wider flanks. The ordinary
        // rolling search keeps its original capture volume and slice budget.
        int reach = Math.min(100, horizon + 4);
        int dx = target.x() - origin.x(), dz = target.z() - origin.z();
        int side = Math.min(reach, horizon >= WalkingGuide.WIDE_HORIZON ? 64 : 28);
        left = (origin.x() - Math.clamp(-dx + side, side, reach)) >> 4;
        north = (origin.z() - Math.clamp(-dz + side, side, reach)) >> 4;
        width = ((origin.x() + Math.clamp(dx + side, side, reach)) >> 4) - left + 1;
        depth = ((origin.z() + Math.clamp(dz + side, side, reach)) >> 4) - north + 1;
        int vertical = Math.min(MAX_VERTICAL_REACH, 24 + Math.abs(target.y() - origin.y()));
        bottom = Math.max(world.getMinSectionY(), (origin.y() - vertical) >> 4);
        height = Math.max(1, Math.min(world.getMaxSectionY(), (origin.y() + vertical + 8) >> 4) - bottom + 1);
        loaded = new boolean[width * depth];
        sections = (PalettedContainer<BlockState>[]) new PalettedContainer<?>[loaded.length * height];
        samples = new IdentityHashMap<>(256);
    }

    /** Only the builder retains live references. Its copy is safe to hand to the search worker.
     * One section is the smallest unit we can copy atomically within a tick. Capture time is
     * bounded between sections and every accepted route is checked again on the client thread. */
    static final class Builder implements RoutePlanner.Capture<WalkingTerrain.Cells> {
        private final ClientLevel level;
        private final RouteSnapshot copy;
        private final Consumer<BlockState> catalogue;
        private final int first;
        private int column, section;

        Builder(ClientLevel level, Position origin, Position goal, int horizon,
                IdentityHashMap<BlockState, Sample> known) {
            this.level = level;
            copy = new RouteSnapshot(level, origin, goal, horizon);
            first = level.getSectionIndexFromSectionY(copy.bottom);
            catalogue = state -> copy.samples.put(state, known.computeIfAbsent(state, MinecraftCells::sample));
        }

        @Override public WalkingTerrain.Cells advance(long nanos) {
            long started = System.nanoTime();
            var source = level.getChunkSource();
            while (column < copy.loaded.length) {
                int x = copy.left + column % copy.width;
                int z = copy.north + column / copy.width;
                var chunk = source.getChunk(x, z, ChunkStatus.FULL, false);
                copy.loaded[column] = chunk != null;
                if (chunk != null) {
                    int count = Math.min(copy.height, chunk.getSections().length - first);
                    while (section < count) {
                        int i = section++;
                        var live = chunk.getSection(first + i);
                        if (live.hasOnlyAir()) continue;
                        var palette = live.getStates();
                        palette.forEachInPalette(catalogue);
                        copy.sections[column * copy.height + i] = palette.copy();
                        if (section < count && System.nanoTime() - started >= nanos) return null;
                    }
                }
                column++;
                section = 0;
                if (column < copy.loaded.length && System.nanoTime() - started >= nanos) return null;
            }
            return copy;
        }
    }

    private int column(int x, int z) {
        int col = (x >> 4) - left, row = (z >> 4) - north;
        return col < 0 || row < 0 || col >= width || row >= depth ? -1 : row * width + col;
    }
    @Override public boolean loaded(int x, int z) {
        int index = column(x, z);
        return index < 0 || loaded[index];
    }

    private Sample sample(int x, int y, int z) {
        int column = column(x, z);
        int level = (y >> 4) - bottom;
        if (column < 0 || level < 0 || level >= height || !loaded[column]) return Sample.BARRIER;
        var palette = sections[column * height + level];
        return palette == null ? Sample.AIR : samples.getOrDefault(palette.get(x & 15, y & 15, z & 15), Sample.BARRIER);
    }

    @Override public int height(int x, int y, int z) { return sample(x,y,z).height(); }
    @Override public boolean sprintFloor(int x, int y, int z) { return sample(x,y,z).sprintFloor(); }
    @Override public boolean uniformFloor(int x, int y, int z) { return sample(x,y,z).uniform(); }
    @Override public Surface material(int x, int y, int z) { return sample(x,y,z).material(); }
    @Override public boolean climbable(int x, int y, int z) { return sample(x,y,z).climb(); }
    @Override public boolean water(int x, int y, int z) { return sample(x,y,z) == Sample.WATER; }
    @Override public boolean stair(int x, int y, int z, int dx, int dz) {
        var cell = sample(x, y, z);
        return cell.stairX() == dx && cell.stairZ() == dz;
    }
}
