package com.oz_coden.anachronism.world;

import com.oz_coden.anachronism.wind.WindKit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import java.util.ArrayList;

public final class BreezeRoomFeature extends Feature<NoneFeatureConfiguration> {
    private static final ResourceLocation LOOT_TABLE =
            new ResourceLocation("anachronism", "chests/breeze_room");
    private static final int WALL_RADIUS = 5;
    private static final int INTERIOR_HEIGHT = 6;
    private static final int CHECK_RADIUS = WALL_RADIUS + 1;
    private static final int MIN_CAVE_SPACES = 6;
    private static final int WRITE_FLAGS = Block.UPDATE_CLIENTS;

    public BreezeRoomFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        if (!RoomKit.enabled()) {
            return false;
        }

        WorldGenLevel level = context.level();
        if (!Level.OVERWORLD.equals(level.getLevel().dimension())) {
            return false;
        }

        BlockPos origin = context.origin();
        int chunkX = origin.getX() >> 4;
        int chunkZ = origin.getZ() >> 4;
        if (!level.hasChunk(chunkX, chunkZ)) {
            return false;
        }

        // Keep the shell and all entrance probes inside the supplied chunk.
        int minX = chunkX << 4;
        int minZ = chunkZ << 4;
        BlockPos center = new BlockPos(
                Mth.clamp(origin.getX(), minX + CHECK_RADIUS, minX + 15 - CHECK_RADIUS),
                origin.getY(),
                Mth.clamp(origin.getZ(), minZ + CHECK_RADIUS, minZ + 15 - CHECK_RADIUS));

        // The origin Y is the lowest interior air layer, not the floor block.
        int y = center.getY();
        if (y < level.getMinBuildHeight() + 2
                || y >= level.getMaxBuildHeight() - INTERIOR_HEIGHT - 1
                || y >= level.getSeaLevel() - INTERIOR_HEIGHT - 1) {
            return false;
        }

        if (y > level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,
                center.getX(), center.getZ()) - 12) {
            return false;
        }

        // Reject solid terrain before the more expensive volume inspection.
        RandomSource random = context.random();
        Entrance entrance = findEntrance(level, center, random);
        if (entrance == null || !validateVolume(level, center)) {
            return false;
        }

        Direction back = entrance.outward().getOpposite();
        Direction side = back.getClockWise();
        BlockPos chestBase = center.relative(back, 4);
        int firstSide = random.nextBoolean() ? 3 : -3;
        BlockPos firstChest = chestBase.relative(side, firstSide);
        BlockPos secondChest = random.nextBoolean()
                ? chestBase.relative(side, -firstSide) : null;

        BlockState tuff = Blocks.TUFF.defaultBlockState();
        BlockState air = Blocks.CAVE_AIR.defaultBlockState();

        // The complete 11x11x8 shell encloses a 9x9x6 interior.
        // Leave the special block positions untouched until their final writes.
        for (int dy = -1; dy <= INTERIOR_HEIGHT; dy++) {
            for (int dx = -WALL_RADIUS; dx <= WALL_RADIUS; dx++) {
                for (int dz = -WALL_RADIUS; dz <= WALL_RADIUS; dz++) {
                    BlockPos pos = center.offset(dx, dy, dz);
                    if (pos.equals(center) || pos.equals(firstChest)
                            || pos.equals(secondChest)) {
                        continue;
                    }

                    boolean shell = dy == -1 || dy == INTERIOR_HEIGHT
                            || Math.abs(dx) == WALL_RADIUS
                            || Math.abs(dz) == WALL_RADIUS;
                    boolean doorway = dy >= 0 && dy < 3
                            && pos.getX() == entrance.door().getX()
                            && pos.getZ() == entrance.door().getZ();
                    BlockState target = shell && !doorway ? tuff : air;
                    if (!writeBlock(level, pos, target)) {
                        return false;
                    }
                }
            }
        }

        // A standard spawner with an unobstructed central spawning area.
        if (!level.setBlock(center, Blocks.SPAWNER.defaultBlockState(), WRITE_FLAGS)) {
            return false;
        }
        if (!(level.getBlockEntity(center) instanceof SpawnerBlockEntity spawner)) {
            return false;
        }
        spawner.setEntityId(WindKit.BREEZE.get(), random);
        spawner.setChanged();

        Direction chestFacing = entrance.outward();
        if (!placeChest(level, firstChest, chestFacing, random)) {
            return false;
        }
        return secondChest == null || placeChest(level, secondChest, chestFacing, random);
    }

    private static boolean validateVolume(WorldGenLevel level, BlockPos center) {
        for (int dx = -WALL_RADIUS; dx <= WALL_RADIUS; dx++) {
            for (int dz = -WALL_RADIUS; dz <= WALL_RADIUS; dz++) {
                BlockPos column = center.offset(dx, 0, dz);

                // Require natural support and rock cover beyond the new shell.
                if (!isNaturalRock(level.getBlockState(column.below(2)))
                        || !isNaturalRock(level.getBlockState(
                                column.above(INTERIOR_HEIGHT + 1)))) {
                    return false;
                }

                for (int dy = -1; dy <= INTERIOR_HEIGHT; dy++) {
                    BlockPos pos = column.above(dy);
                    if (!level.ensureCanWrite(pos)) {
                        return false;
                    }

                    BlockState state = level.getBlockState(pos);
                    if (state.hasBlockEntity() || !state.getFluidState().isEmpty()) {
                        return false;
                    }
                    if (level.getBlockEntity(pos) != null) {
                        return false;
                    }

                    if (dy == -1 || dy == INTERIOR_HEIGHT) {
                        if (!isNaturalRock(state)) {
                            return false;
                        }
                    } else if (!state.isAir() && !isNaturalRock(state)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static boolean isNaturalRock(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD)
                && !state.hasBlockEntity()
                && state.getFluidState().isEmpty();
    }

    private static Entrance findEntrance(WorldGenLevel level, BlockPos center,
                                         RandomSource random) {
        ArrayList<Entrance> candidates = new ArrayList<>();
        for (Direction outward : Direction.Plane.HORIZONTAL) {
            Direction tangent = outward.getClockWise();
            for (int offset = -3; offset <= 3; offset++) {
                BlockPos door = center.relative(outward, WALL_RADIUS)
                        .relative(tangent, offset);
                BlockPos outside = door.relative(outward);
                if (canStand(level, outside)
                        && level.getBlockState(outside.above(2)).isAir()) {
                    candidates.add(new Entrance(door, outward));
                }
            }
        }

        // Random order keeps valid doorways equiprobable without probing them all.
        while (!candidates.isEmpty()) {
            Entrance candidate = candidates.remove(random.nextInt(candidates.size()));
            BlockPos outside = candidate.door().relative(candidate.outward());
            if (hasCaveSpace(level, center, outside)) {
                return candidate;
            }
        }
        return null;
    }

    private static boolean canStand(WorldGenLevel level, BlockPos pos) {
        if (pos.getY() <= level.getMinBuildHeight()
                || pos.getY() >= level.getMaxBuildHeight() - 1
                || !level.getBlockState(pos).isAir()
                || !level.getBlockState(pos.above()).isAir()) {
            return false;
        }
        BlockPos footing = pos.below();
        BlockState ground = level.getBlockState(footing);
        return !ground.hasBlockEntity() && ground.getFluidState().isEmpty()
                && ground.isFaceSturdy(level, footing, Direction.UP);
    }

    private static boolean hasCaveSpace(WorldGenLevel level, BlockPos center,
                                        BlockPos outside) {
        ArrayList<BlockPos> reached = new ArrayList<>(MIN_CAVE_SPACES);
        reached.add(outside);
        for (int i = 0; i < reached.size(); i++) {
            BlockPos current = reached.get(i);
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos adjacent = current.relative(direction);
                // Treat chunk edges and the entire future room footprint as walls.
                if ((adjacent.getX() >> 4) != (center.getX() >> 4)
                        || (adjacent.getZ() >> 4) != (center.getZ() >> 4)
                        || (Math.abs(adjacent.getX() - center.getX()) <= WALL_RADIUS
                        && Math.abs(adjacent.getZ() - center.getZ()) <= WALL_RADIUS)) {
                    continue;
                }
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos next = adjacent.above(dy);
                    if (reached.contains(next) || !canStand(level, next)) {
                        continue;
                    }
                    // A one-block step needs clearance above the lower position.
                    if (dy != 0 && !level.getBlockState(
                            (dy > 0 ? current : next).above(2)).isAir()) {
                        continue;
                    }
                    reached.add(next);
                    if (reached.size() >= MIN_CAVE_SPACES) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean writeBlock(WorldGenLevel level, BlockPos pos,
                                      BlockState target) {
        BlockState current = level.getBlockState(pos);
        if (current == target || (current.isAir() && target.isAir())) {
            return true;
        }
        return level.setBlock(pos, target, WRITE_FLAGS);
    }

    private static boolean placeChest(WorldGenLevel level, BlockPos pos,
                                      Direction facing, RandomSource random) {
        BlockState state = Blocks.CHEST.defaultBlockState()
                .setValue(ChestBlock.FACING, facing);
        if (!level.setBlock(pos, state, WRITE_FLAGS)) {
            return false;
        }
        if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) {
            return false;
        }
        chest.setLootTable(LOOT_TABLE, random.nextLong());
        chest.setChanged();
        return true;
    }

    private record Entrance(BlockPos door, Direction outward) {
    }
}
