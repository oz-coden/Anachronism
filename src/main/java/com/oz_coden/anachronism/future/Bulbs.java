package com.oz_coden.anachronism.future;

import com.oz_coden.anachronism.ModAudio;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

public final class Bulbs {
    private Bulbs() {
    }

    public static Block create(String base, Finish f) {
        if (!"copper_bulb".equals(base)) {
            throw new IllegalArgumentException("Unsupported bulb base: " + base);
        }

        int brightness = switch (f.age()) {
            case UNAFFECTED -> 15;
            case EXPOSED -> 12;
            case WEATHERED -> 8;
            case OXIDIZED -> 4;
        };

        BlockBehaviour.Properties properties = BlockBehaviour.Properties
                .copy(Blocks.WAXED_COPPER_BLOCK)
                .sound(ModAudio.type("block.copper_bulb", net.minecraft.world.level.block.SoundType.COPPER))
                .lightLevel(state -> state.getValue(BulbBlock.LIT) ? brightness : 0)
                .isRedstoneConductor((state, level, pos) -> false);

        if (f.waxed()) {
            return new BulbBlock(properties);
        }

        if (f.age() != WeatheringCopper.WeatherState.OXIDIZED) {
            properties.randomTicks();
        }
        return new AgingBulbBlock(properties);
    }

    private static class BulbBlock extends Block {
        public static final BooleanProperty LIT = BlockStateProperties.LIT;
        public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

        protected BulbBlock(BlockBehaviour.Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any()
                    .setValue(LIT, false)
                    .setValue(POWERED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(LIT, POWERED);
        }

        @Override
        public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
            super.onPlace(state, level, pos, oldState, isMoving);
            if (level.isClientSide || oldState.getBlock() instanceof BulbBlock) {
                return;
            }
            updatePower(state, level, pos);
        }

        @Override
        public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                    BlockPos neighborPos, boolean isMoving) {
            if (!level.isClientSide) {
                updatePower(state, level, pos);
            }
        }

        private void updatePower(BlockState state, Level level, BlockPos pos) {
            boolean powered = level.hasNeighborSignal(pos);
            if (powered == state.getValue(POWERED)) {
                return;
            }

            BlockState next = state.setValue(POWERED, powered);
            if (powered) {
                next = next.cycle(LIT);
            }

            if (level.setBlock(pos, next, Block.UPDATE_ALL) && powered) {
                level.playSound(null, pos, ModAudio.get("block.copper_bulb.toggle"), SoundSource.BLOCKS,
                        0.3F, next.getValue(LIT) ? 0.6F : 0.5F);
            }
        }

        @Override
        public boolean hasAnalogOutputSignal(BlockState state) {
            return true;
        }

        @Override
        public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
            return state.getValue(LIT) ? 15 : 0;
        }
    }

    private static final class AgingBulbBlock extends BulbBlock implements Aging {
        private AgingBulbBlock(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            onRandomTick(state, level, pos, random);
        }
    }
}
