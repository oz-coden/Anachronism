package com.oz_coden.anachronism.nature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

public class LeafLitterFeature extends Feature<NoneFeatureConfiguration> {
    private static final int PATCH_RADIUS = 3;
    private static final int MIN_ATTEMPTS = 6;
    private static final int EXTRA_ATTEMPTS = 7;

    public LeafLitterFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        if (!NatureKit.litterEnabled()) {
            return false;
        }

        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        ChunkPos chunkPos = new ChunkPos(origin);
        ChunkAccess chunk = level.getChunk(chunkPos.x, chunkPos.z, ChunkStatus.CARVERS, false);
        if (chunk == null) {
            return false;
        }

        RandomSource random = context.random();
        BlockState baseState = NatureKit.LEAF_LITTER.get().defaultBlockState();
        int attempts = MIN_ATTEMPTS + random.nextInt(EXTRA_ATTEMPTS + 1);
        boolean placed = false;

        for (int i = 0; i < attempts; i++) {
            int x = origin.getX() + random.nextInt(PATCH_RADIUS + 1)
                    - random.nextInt(PATCH_RADIUS + 1);
            int z = origin.getZ() + random.nextInt(PATCH_RADIUS + 1)
                    - random.nextInt(PATCH_RADIUS + 1);

            // Keep every terrain and biome lookup inside the existing origin chunk.
            if ((x >> 4) != chunkPos.x || (z >> 4) != chunkPos.z) {
                continue;
            }

            int groundY = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    x & 15, z & 15);
            int y = groundY + 1;
            if (groundY < level.getMinBuildHeight() || y >= level.getMaxBuildHeight()) {
                continue;
            }

            BlockPos target = new BlockPos(x, y, z);
            if (!level.ensureCanWrite(target)) {
                continue;
            }

            var biome = chunk.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y),
                    QuartPos.fromBlock(z));
            if (!biome.is(BiomeTags.IS_FOREST) && !biome.is(BiomeTags.IS_TAIGA)) {
                continue;
            }

            BlockState existing = chunk.getBlockState(target);
            if (!existing.isAir() || !existing.getFluidState().isEmpty()
                    || existing.hasBlockEntity() || chunk.getBlockEntity(target) != null) {
                continue;
            }

            BlockPos below = target.below();
            BlockState ground = chunk.getBlockState(below);
            if (!ground.is(BlockTags.DIRT) || ground.is(BlockTags.LOGS)
                    || ground.is(BlockTags.LEAVES) || ground.hasBlockEntity()
                    || !ground.getFluidState().isEmpty()) {
                continue;
            }

            if (!baseState.canSurvive(level, target)) {
                continue;
            }

            BlockState litter = baseState
                    .setValue(LeafLitterBlock.AMOUNT, 1 + random.nextInt(4))
                    .setValue(LeafLitterBlock.FACING, Direction.Plane.HORIZONTAL.getRandomDirection(random));

            if (level.setBlock(target, litter, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
                placed = true;
            }
        }
        return placed;
    }
}
