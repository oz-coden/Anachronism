package com.oz_coden.anachronism.nature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

public final class FallenLogFeature extends Feature<NoneFeatureConfiguration> {
    private static final int UPDATE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    public FallenLogFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        if (!NatureKit.logsEnabled()) {
            return false;
        }

        WorldGenLevel level = context.level();
        BlockPos stump = context.origin().immutable();
        if (stump.getY() <= level.getMinBuildHeight()
                || stump.getY() >= level.getMaxBuildHeight() - 1) {
            return false;
        }

        ChunkPos bounds = new ChunkPos(stump);
        ChunkAccess chunk = loadedChunk(level, bounds);
        if (chunk == null || !chunk.getAllReferences().isEmpty()
                || !chunk.getAllStarts().isEmpty()) {
            return false;
        }

        if (!validColumn(level, chunk, bounds, stump)) {
            return false;
        }

        RandomSource random = context.random();
        Holder<Biome> biome = chunk.getNoiseBiome(
                QuartPos.fromBlock(stump.getX()),
                QuartPos.fromBlock(stump.getY()),
                QuartPos.fromBlock(stump.getZ()));
        Block wood = selectWood(biome, random);
        if (wood == null) {
            return false;
        }

        Direction direction = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        int length = 2 + random.nextInt(4);
        BlockPos[] trunk = new BlockPos[length];

        // Validate the entire footprint before placing any part of the tree.
        // Requiring soil at one common height rejects slopes and unsupported spans.
        for (int i = 0; i < length; i++) {
            BlockPos pos = stump.relative(direction, i + 1);
            if (!validColumn(level, chunk, bounds, pos)) {
                return false;
            }
            trunk[i] = pos;
        }

        BlockPos mushroom = null;
        BlockState mushroomState = null;
        if (random.nextInt(4) == 0) {
            Direction side = random.nextBoolean()
                    ? direction.getClockWise() : direction.getCounterClockWise();
            BlockPos candidate = trunk[random.nextInt(length)].relative(side);
            if (validColumn(level, chunk, bounds, candidate)) {
                BlockState soil = chunk.getBlockState(candidate.below());
                // These substrates support mushrooms independently of skylight.
                if (soil.is(Blocks.PODZOL) || soil.is(Blocks.MYCELIUM)) {
                    mushroom = candidate;
                    mushroomState = (random.nextBoolean()
                            ? Blocks.BROWN_MUSHROOM : Blocks.RED_MUSHROOM).defaultBlockState();
                }
            }
        }

        BlockState stumpState = wood.defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        BlockState trunkState = wood.defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, direction.getAxis());

        if (!level.setBlock(stump, stumpState, UPDATE_FLAGS)) {
            return false;
        }
        for (BlockPos pos : trunk) {
            if (!level.setBlock(pos, trunkState, UPDATE_FLAGS)) {
                return false;
            }
        }
        if (mushroom != null && mushroomState != null) {
            level.setBlock(mushroom, mushroomState, UPDATE_FLAGS);
        }
        return true;
    }

    private static ChunkAccess loadedChunk(WorldGenLevel level, ChunkPos pos) {
        if (level instanceof WorldGenRegion region) {
            if (!region.hasChunk(pos.x, pos.z)) {
                return null;
            }
            return region.getChunk(pos.x, pos.z, ChunkStatus.STRUCTURE_REFERENCES, false);
        }
        if (level instanceof ServerLevel server) {
            return server.getChunkSource().getChunkNow(pos.x, pos.z);
        }
        return null;
    }

    private static boolean validColumn(WorldGenLevel level, ChunkAccess chunk,
                                       ChunkPos bounds, BlockPos pos) {
        // Retain a one-block margin so immediate neighbors stay in the same chunk.
        if (pos.getX() <= bounds.getMinBlockX() || pos.getX() >= bounds.getMaxBlockX()
                || pos.getZ() <= bounds.getMinBlockZ() || pos.getZ() >= bounds.getMaxBlockZ()) {
            return false;
        }
        if (pos.getY() <= level.getMinBuildHeight()
                || pos.getY() >= level.getMaxBuildHeight() - 1
                || !level.getWorldBorder().isWithinBounds(pos)
                || !level.ensureCanWrite(pos)) {
            return false;
        }

        BlockPos below = pos.below();
        BlockState soil = chunk.getBlockState(below);
        if (!isNaturalSoil(soil) || !soil.getFluidState().isEmpty()
                || soil.hasBlockEntity() || !soil.isFaceSturdy(chunk, below, Direction.UP)) {
            return false;
        }
        return clearAir(chunk, pos) && clearAir(chunk, pos.above());
    }

    private static boolean clearAir(ChunkAccess chunk, BlockPos pos) {
        BlockState state = chunk.getBlockState(pos);
        return state.is(Blocks.AIR)
                && state.getFluidState().isEmpty()
                && !state.hasBlockEntity()
                && chunk.getBlockEntityNbt(pos) == null
                && chunk.getBlockEntity(pos) == null;
    }

    private static boolean isNaturalSoil(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK)
                || state.is(Blocks.DIRT)
                || state.is(Blocks.COARSE_DIRT)
                || state.is(Blocks.ROOTED_DIRT)
                || state.is(Blocks.PODZOL)
                || state.is(Blocks.MYCELIUM)
                || state.is(Blocks.MOSS_BLOCK);
    }

    private static Block selectWood(Holder<Biome> biome, RandomSource random) {
        if (biome.is(Biomes.BIRCH_FOREST) || biome.is(Biomes.OLD_GROWTH_BIRCH_FOREST)) {
            return Blocks.BIRCH_LOG;
        }
        if (biome.is(Biomes.TAIGA) || biome.is(Biomes.SNOWY_TAIGA)
                || biome.is(Biomes.OLD_GROWTH_PINE_TAIGA)
                || biome.is(Biomes.OLD_GROWTH_SPRUCE_TAIGA)
                || biome.is(Biomes.GROVE)) {
            return Blocks.SPRUCE_LOG;
        }
        if (biome.is(Biomes.DARK_FOREST)) {
            return Blocks.DARK_OAK_LOG;
        }
        if (biome.is(Biomes.JUNGLE) || biome.is(Biomes.SPARSE_JUNGLE)
                || biome.is(Biomes.BAMBOO_JUNGLE)) {
            return Blocks.JUNGLE_LOG;
        }
        if (biome.is(Biomes.SAVANNA) || biome.is(Biomes.SAVANNA_PLATEAU)
                || biome.is(Biomes.WINDSWEPT_SAVANNA)) {
            return Blocks.ACACIA_LOG;
        }
        if (biome.is(Biomes.CHERRY_GROVE)) {
            return Blocks.CHERRY_LOG;
        }
        if (biome.is(Biomes.MANGROVE_SWAMP)) {
            return Blocks.MANGROVE_LOG;
        }
        if (biome.is(Biomes.FOREST) || biome.is(Biomes.FLOWER_FOREST)) {
            return random.nextInt(5) == 0 ? Blocks.BIRCH_LOG : Blocks.OAK_LOG;
        }
        if (biome.is(Biomes.WINDSWEPT_FOREST)) {
            return random.nextBoolean() ? Blocks.SPRUCE_LOG : Blocks.OAK_LOG;
        }
        if (biome.is(Biomes.SWAMP)) {
            return Blocks.OAK_LOG;
        }
        return null;
    }
}
