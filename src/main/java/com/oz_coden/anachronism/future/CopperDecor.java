package com.oz_coden.anachronism.future;

import com.oz_coden.anachronism.ModAudio;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

public final class CopperDecor {
    private CopperDecor() {
    }

    public static Block create(String base, Finish f) {
        boolean waxed = f.waxed();
        BlockBehaviour.Properties properties = properties(base, f);

        if (!waxed && f.age() != WeatheringCopper.WeatherState.OXIDIZED) {
            properties.randomTicks();
        }

        return switch (base) {
            case "copper_grate" -> waxed
                    ? new Grate(properties)
                    : new AgingGrate(properties);
            case "chiseled_copper" -> waxed
                    ? new Block(properties)
                    : new AgingChiseledCopper(properties);
            case "copper_chain" -> waxed
                    ? new CopperChain(properties)
                    : new AgingChain(properties);
            case "copper_bars" -> waxed
                    ? new CopperBars(properties)
                    : new AgingBars(properties);
            case "copper_lantern" -> waxed
                    ? new CopperLantern(properties)
                    : new AgingLantern(properties);
            default -> throw new IllegalArgumentException("Unsupported copper decoration: " + base);
        };
    }

    public static Block torch(boolean wall) {
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_ORANGE)
                .noCollission()
                .instabreak()
                .lightLevel(state -> 14)
                .sound(SoundType.WOOD)
                .pushReaction(PushReaction.DESTROY);
        return wall ? new CopperWallTorch(properties) : new CopperTorch(properties);
    }

    private static BlockBehaviour.Properties properties(String base, Finish f) {
        MapColor color = switch (f.age()) {
            case UNAFFECTED -> MapColor.COLOR_ORANGE;
            case EXPOSED -> MapColor.TERRACOTTA_LIGHT_GRAY;
            case WEATHERED -> MapColor.WARPED_STEM;
            case OXIDIZED -> MapColor.WARPED_NYLIUM;
        };

        return switch (base) {
            case "copper_grate" -> BlockBehaviour.Properties.of()
                    .mapColor(color)
                    .requiresCorrectToolForDrops()
                    .strength(3.0F, 6.0F)
                    .sound(ModAudio.type("block.copper_grate", SoundType.COPPER))
                    .noOcclusion()
                    .isValidSpawn((state, level, pos, type) -> false)
                    .isRedstoneConductor((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false)
                    .isViewBlocking((state, level, pos) -> false);
            case "chiseled_copper" -> BlockBehaviour.Properties.of()
                    .mapColor(color)
                    .requiresCorrectToolForDrops()
                    .strength(3.0F, 6.0F)
                    .sound(SoundType.COPPER);
            case "copper_chain" -> BlockBehaviour.Properties.copy(Blocks.CHAIN)
                    .mapColor(color)
                    .sound(SoundType.CHAIN)
                    .noOcclusion();
            case "copper_bars" -> BlockBehaviour.Properties.copy(Blocks.IRON_BARS)
                    .mapColor(color)
                    .sound(ModAudio.type("block.copper_grate", SoundType.COPPER))
                    .noOcclusion();
            case "copper_lantern" -> BlockBehaviour.Properties.copy(Blocks.LANTERN)
                    .mapColor(color)
                    .sound(SoundType.LANTERN)
                    .lightLevel(state -> 15)
                    .noOcclusion()
                    .pushReaction(PushReaction.DESTROY);
            default -> throw new IllegalArgumentException("Unsupported copper decoration: " + base);
        };
    }

    private static class Grate extends Block implements SimpleWaterloggedBlock {
        private static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

        protected Grate(BlockBehaviour.Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(WATERLOGGED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(WATERLOGGED);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            FluidState fluid = context.getLevel().getFluidState(context.getClickedPos());
            return defaultBlockState().setValue(WATERLOGGED, fluid.getType() == Fluids.WATER);
        }

        @Override
        public FluidState getFluidState(BlockState state) {
            return state.getValue(WATERLOGGED)
                    ? Fluids.WATER.getSource(false)
                    : super.getFluidState(state);
        }

        @Override
        public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor,
                                      LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
            if (state.getValue(WATERLOGGED)) {
                level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
            }
            return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
        }

        @Override
        public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
            return !state.getValue(WATERLOGGED);
        }

        @Override
        public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
            return 1.0F;
        }

        @Override
        public boolean skipRendering(BlockState state, BlockState adjacent, Direction direction) {
            return adjacent.is(this) || super.skipRendering(state, adjacent, direction);
        }
    }

    private static final class AgingGrate extends Grate implements Aging {
        private AgingGrate(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            onRandomTick(state, level, pos, random);
        }
    }

    private static final class AgingChiseledCopper extends Block implements Aging {
        private AgingChiseledCopper(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            onRandomTick(state, level, pos, random);
        }
    }

    private static class CopperChain extends ChainBlock {
        protected CopperChain(BlockBehaviour.Properties properties) {
            super(properties);
        }
    }

    private static final class AgingChain extends CopperChain implements Aging {
        private AgingChain(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            onRandomTick(state, level, pos, random);
        }
    }

    private static class CopperBars extends IronBarsBlock {
        protected CopperBars(BlockBehaviour.Properties properties) {
            super(properties);
        }
    }

    private static final class AgingBars extends CopperBars implements Aging {
        private AgingBars(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            onRandomTick(state, level, pos, random);
        }
    }

    private static class CopperLantern extends LanternBlock {
        protected CopperLantern(BlockBehaviour.Properties properties) {
            super(properties);
        }
    }

    private static final class AgingLantern extends CopperLantern implements Aging {
        private AgingLantern(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            onRandomTick(state, level, pos, random);
        }
    }

    private static final class CopperTorch extends TorchBlock {
        private CopperTorch(BlockBehaviour.Properties properties) {
            super(properties, ParticleTypes.FLAME);
        }
    }

    private static final class CopperWallTorch extends WallTorchBlock {
        private CopperWallTorch(BlockBehaviour.Properties properties) {
            super(properties, ParticleTypes.FLAME);
        }
    }
}
