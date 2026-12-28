package dev.jeremydevv.exilesplus.navigation;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import java.util.IdentityHashMap;
import static dev.jeremydevv.exilesplus.navigation.WalkingTerrain.*;

/** Client-thread only. The mutable cursor never leaves this adapter. */
final class MinecraftCells implements WalkingTerrain.Cells {
    private static final int SIZE = 1024;
    private final ClientLevel level;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final long[] keys = new long[SIZE];
    private final int[] generation = new int[SIZE];
    private final byte[] values = new byte[SIZE];
    private final Surface[] materials = new Surface[SIZE];
    private final boolean[] climb = new boolean[SIZE];
    private final boolean[] water = new boolean[SIZE];
    private final IdentityHashMap<BlockState, Sample> types = new IdentityHashMap<>();
    private int tick = 1;

    MinecraftCells(ClientLevel level) { this.level = level; }

    @Override public RoutePlanner.Capture<Cells> capture(RoutePlanner.Position start, RoutePlanner.Position goal, int horizon) {
        return new RouteSnapshot.Builder(level, start, goal, horizon, types);
    }

    @Override public boolean climbable(int x, int y, int z) {
        return height(x, y, z) == CLEAR && climb[slot(x, y, z)];
    }

    @Override public boolean water(int x, int y, int z) {
        return !level.isOutsideBuildHeight(y) && height(x, y, z) == BLOCKED && water[slot(x, y, z)];
    }

    @Override public boolean loaded(int x, int z) { return level.hasChunk(x >> 4, z >> 4); }

    @Override public boolean uniformFloor(int x, int y, int z) {
        // The usual route is checked at cell centers. Fractional shortcuts require
        // a continuous top across every touched cell, including the player's shoulders.
        var state = level.getBlockState(cursor.set(x, y, z));
        return uniformFloor(state, level, cursor);
    }

    private static boolean uniformFloor(BlockState state, BlockGetter level, BlockPos cursor) {
        if (state.getBlock().hasDynamicShape()) return false;
        return state.isCollisionShapeFullBlock(level, cursor) || state.getBlock() instanceof SlabBlock
                || state.is(Blocks.DIRT_PATH) || state.is(Blocks.FARMLAND);
    }

    @Override public boolean sprintFloor(int x, int y, int z) {
        return loaded(x,z) && sprintFloor(level.getBlockState(cursor.set(x,y,z)));
    }

    private static boolean sprintFloor(BlockState state) {
        var block = state.getBlock();
        return block.getSpeedFactor() == 1 && block.getJumpFactor() == 1
                && block.getFriction() == Blocks.STONE.getFriction() && block != Blocks.SLIME_BLOCK;
    }

    @Override public int renderLift(int x, int y, int z, int fraction) {
        if (!loaded(x, z)) return 0;
        var state = level.getBlockState(cursor.set(x, y, z));
        // Snow's collision surface is one layer below its visible top. Keep the
        // collision height for pathfinding and raise only the rendered vertices.
        return state.is(Blocks.SNOW) ? Math.max(0, state.getValue(SnowLayerBlock.LAYERS) * 2 - fraction) : 0;
    }

    @Override public boolean stair(int x, int y, int z, int dx, int dz) {
        if (!loaded(x, z)) return false;
        var state = level.getBlockState(cursor.set(x, y, z));
        if (!(state.getBlock() instanceof StairBlock) || state.getValue(StairBlock.HALF) != Half.BOTTOM
                || state.getValue(StairBlock.SHAPE) != StairsShape.STRAIGHT) return false;
        var facing = state.getValue(StairBlock.FACING);
        return facing.getStepX() == dx && facing.getStepZ() == dz;
    }

    @Override public void beginTick() {
        // One client tick sees a consistent set of blocks. Always re-read on the next one.
        if (++tick == 0) {
            java.util.Arrays.fill(generation, 0);
            tick = 1;
        }
    }

    @Override public int height(int x, int y, int z) {
        if (level.isOutsideBuildHeight(y)) return BLOCKED;
        long key = BlockPos.asLong(x, y, z);
        int slot = slot(x, y, z);
        if (generation[slot] == tick && keys[slot] == key) return values[slot];
        Sample sample = Sample.BARRIER;
        if (loaded(x, z)) {
            var state = level.getBlockState(cursor.set(x, y, z));
            sample = types.computeIfAbsent(state, MinecraftCells::sample);
            if (sample == Sample.DYNAMIC) sample = classify(state, level, cursor);
        }
        materials[slot] = sample.material;
        climb[slot] = sample.climb;
        water[slot] = sample == Sample.WATER;
        generation[slot] = tick;
        keys[slot] = key;
        values[slot] = (byte) sample.height;
        return sample.height;
    }

    private static int slot(int x, int y, int z) {
        return (x * 73856093 ^ y * 19349663 ^ z * 83492791) & (SIZE - 1);
    }

    @Override public Surface material(int x, int y, int z) {
        if (height(x, y, z) <= 0) return Surface.OBSTACLE;
        return materials[slot(x,y,z)];
    }

    private static Surface classify(BlockState state) {
        var block = state.getBlock();
        if (block instanceof SlabBlock || block instanceof StairBlock || block == Blocks.DIRT_PATH || block == Blocks.GRAVEL || block == Blocks.COARSE_DIRT
                || block == Blocks.COBBLESTONE || block == Blocks.MOSSY_COBBLESTONE
                || block == Blocks.POLISHED_ANDESITE || block == Blocks.POLISHED_DIORITE
                || block == Blocks.POLISHED_GRANITE || block == Blocks.SMOOTH_STONE
                || block == Blocks.BRICKS || block == Blocks.MUD_BRICKS
                || state.is(BlockTags.STONE_BRICKS) || state.is(BlockTags.PLANKS)
                || state.is(BlockTags.SLABS) || state.is(BlockTags.STAIRS)) return Surface.ROAD;
        if (block == Blocks.STONE || block == Blocks.ANDESITE || block == Blocks.GRANITE
                || block == Blocks.DIORITE || block == Blocks.SANDSTONE || block == Blocks.SMOOTH_SANDSTONE
                || block == Blocks.PACKED_MUD) return Surface.PAVING;
        if (state.is(BlockTags.LEAVES)) return Surface.CANOPY;
        if (state.is(BlockTags.WALLS) || block == Blocks.HONEY_BLOCK) return Surface.OBSTACLE;
        if (block == Blocks.GRASS_BLOCK || block == Blocks.DIRT || block == Blocks.SAND
                || block == Blocks.PODZOL || block == Blocks.MOSS_BLOCK) return Surface.GROUND;
        return Surface.ROUGH;
    }

    record Sample(int height, Surface material, boolean climb, int stairX, int stairZ, boolean uniform, boolean sprintFloor) {
        static final Sample AIR = new Sample(CLEAR, Surface.OBSTACLE, false, 0, 0, false, false);
        static final Sample BARRIER = new Sample(BLOCKED, Surface.OBSTACLE, false, 0, 0, false, false);
        static final Sample WATER = new Sample(BLOCKED, Surface.OBSTACLE, false, 0, 0, false, false);
        static final Sample DYNAMIC = new Sample(BLOCKED, Surface.OBSTACLE, false, 0, 0, false, false);
        static final Sample LADDER = new Sample(CLEAR, Surface.OBSTACLE, true, 0, 0, false, false);
    }

    static Sample sample(BlockState state) {
        if (state.isAir()) return Sample.AIR;
        // Water below the continuous top face of an upper slab does not touch the player.
        // Submerged lower slabs and water in the body or takeoff space remain impassable.
        if (!state.getFluidState().isEmpty()) {
            if (state.is(Blocks.WATER) && state.getFluidState().isSource()) return Sample.WATER;
            if (state.getBlock() instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.TOP)
                return new Sample(FULL, Surface.ROAD, false, 0, 0, true, true);
            return Sample.BARRIER;
        }
        if (state.is(Blocks.LADDER) || state.is(Blocks.VINE) || state.is(Blocks.SCAFFOLDING)
                || state.is(BlockTags.CLIMBABLE)) return Sample.LADDER;
        if (state.getBlock().hasDynamicShape()) return Sample.DYNAMIC;
        return classify(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    private static Sample classify(BlockState state, BlockGetter level, BlockPos pos) {
        int height = read(state, level, pos);
        if (height == CLEAR) return Sample.AIR;
        if (height == BLOCKED) return Sample.BARRIER;
        if (state.getBlock() instanceof StairBlock && state.getValue(StairBlock.HALF) == Half.BOTTOM
                && state.getValue(StairBlock.SHAPE) == StairsShape.STRAIGHT) {
            var facing = state.getValue(StairBlock.FACING);
            return new Sample(height, Surface.ROAD, false, facing.getStepX(), facing.getStepZ(), false, false);
        }
        return new Sample(height, classify(state), false, 0, 0, uniformFloor(state, level, pos), sprintFloor(state));
    }

    private static int read(BlockState state, BlockGetter level, BlockPos cursor) {
        if (state.isAir()) return CLEAR;
        if (!state.getFluidState().isEmpty()) return BLOCKED;
        var block = state.getBlock();
        if (block == Blocks.FIRE || block == Blocks.SOUL_FIRE || block == Blocks.MAGMA_BLOCK
                || block == Blocks.CACTUS || block == Blocks.SWEET_BERRY_BUSH || block == Blocks.COBWEB
                || block == Blocks.POWDER_SNOW || block == Blocks.WITHER_ROSE || block == Blocks.CAMPFIRE
                || block == Blocks.SOUL_CAMPFIRE || block == Blocks.POINTED_DRIPSTONE
                || block == Blocks.END_PORTAL || block == Blocks.NETHER_PORTAL) return BLOCKED;
        if (state.isCollisionShapeFullBlock(level, cursor)) return FULL;
        // At the middle of a stair the player's footprint overlaps the upper tread even
        // when the center ray falls on the lower half of a north or west facing stair.
        if (block instanceof StairBlock) return FULL;
        var shape = state.getCollisionShape(level, cursor);
        if (shape.isEmpty()) return CLEAR;
        double height = shape.max(Direction.Axis.Y);
        if (height > 1 || height <= 0 || shape.max(Direction.Axis.Y, .5, .5) < height
                || shape.min(Direction.Axis.X) > .2 || shape.max(Direction.Axis.X) < .8
                || shape.min(Direction.Axis.Z) > .2 || shape.max(Direction.Axis.Z) < .8) return BLOCKED;
        return (int) Math.ceil(height * FULL);
    }
}
