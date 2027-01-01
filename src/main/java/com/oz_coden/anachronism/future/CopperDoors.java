package com.oz_coden.anachronism.future;

import com.oz_coden.anachronism.ModAudio;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.loot.LootParams;

public final class CopperDoors {
    private static final BlockSetType METAL = BlockSetType.IRON;

    private static final BlockSetType COPPER_TYPE = new BlockSetType(
            "anachronism:copper",
            true,
            SoundType.METAL,
            ModAudio.get("block.copper_door.toggle"),
            ModAudio.get("block.copper_door.toggle"),
            ModAudio.get("block.copper_trapdoor.toggle"),
            ModAudio.get("block.copper_trapdoor.toggle"),
            METAL.pressurePlateClickOff(),
            METAL.pressurePlateClickOn(),
            METAL.buttonClickOff(),
            METAL.buttonClickOn());

    private static final int STAGED_UPDATE = Block.UPDATE_KNOWN_SHAPE
            | Block.UPDATE_SUPPRESS_DROPS;

    private CopperDoors() {
    }

    public static Block create(String base, Finish f) {
        return switch (base) {
            case "copper_door" -> {
                BlockBehaviour.Properties properties = properties(Blocks.IRON_DOOR, f);
                yield f.waxed() ? new CopperDoor(properties) : new AgingDoor(properties, f);
            }
            case "copper_trapdoor" -> {
                BlockBehaviour.Properties properties = properties(Blocks.IRON_TRAPDOOR, f);
                yield f.waxed() ? new CopperTrapDoor(properties) : new AgingTrapDoor(properties, f);
            }
            default -> throw new IllegalArgumentException("Unsupported copper door base: " + base);
        };
    }

    private static BlockBehaviour.Properties properties(Block template, Finish finish) {
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.copy(template)
                .strength(3.0F, 6.0F)
                .sound(SoundType.METAL)
                .noOcclusion();
        if (canAge(finish)) {
            properties.randomTicks();
        }
        return properties;
    }

    private static boolean canAge(Finish finish) {
        return !finish.waxed() && finish.age() != WeatheringCopper.WeatherState.OXIDIZED;
    }

    /**
     * Changes the finish of an intact copper door from either half.
     * The target supplies the destination block; the installed door supplies
     * facing, hinge, open and powered properties. Must run on the server thread.
     */
    public static boolean replace(ServerLevel level, BlockPos pos, BlockState target) {
        if (!(target.getBlock() instanceof CopperDoor destination)) {
            return false;
        }

        BlockState clicked = level.getBlockState(pos);
        if (!(clicked.getBlock() instanceof CopperDoor source) || source == destination) {
            return false;
        }

        BlockPos lowerPos = clicked.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
                ? pos.immutable() : pos.below();
        BlockPos upperPos = lowerPos.above();
        if (level.isOutsideBuildHeight(lowerPos) || level.isOutsideBuildHeight(upperPos)) {
            return false;
        }

        BlockState oldLower = level.getBlockState(lowerPos);
        BlockState oldUpper = level.getBlockState(upperPos);
        if (!oldLower.is(source) || !oldUpper.is(source)
                || oldLower.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER
                || oldUpper.getValue(DoorBlock.HALF) != DoubleBlockHalf.UPPER) {
            return false;
        }

        BlockState newLower = destination.withPropertiesOf(oldLower)
                .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
        BlockState newUpper = newLower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);

        // Suppress shape propagation, drops, client packets and neighbor notices
        // while the two positions temporarily contain different block types.
        if (!level.setBlock(lowerPos, newLower, STAGED_UPDATE)) {
            return false;
        }
        if (!level.setBlock(upperPos, newUpper, STAGED_UPDATE)) {
            level.setBlock(lowerPos, oldLower, STAGED_UPDATE);
            return false;
        }

        // Publish only after both halves have the same destination block.
        level.sendBlockUpdated(lowerPos, oldLower, newLower, Block.UPDATE_CLIENTS);
        level.sendBlockUpdated(upperPos, oldUpper, newUpper, Block.UPDATE_CLIENTS);
        level.blockUpdated(lowerPos, source);
        level.blockUpdated(upperPos, source);
        newLower.updateNeighbourShapes(level, lowerPos, Block.UPDATE_ALL);
        newUpper.updateNeighbourShapes(level, upperPos, Block.UPDATE_ALL);
        return true;
    }

    private static class CopperDoor extends DoorBlock {
        protected CopperDoor(BlockBehaviour.Properties properties) {
            super(properties, COPPER_TYPE);
        }

        @Override
        public boolean isRandomlyTicking(BlockState state) {
            return false;
        }

        @Override
        public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
            return state.getValue(HALF) == DoubleBlockHalf.LOWER
                    ? List.of(new ItemStack(this)) : List.of();
        }
    }

    private static final class AgingDoor extends CopperDoor implements Aging {
        private final boolean ticking;

        private AgingDoor(BlockBehaviour.Properties properties, Finish finish) {
            super(properties);
            this.ticking = canAge(finish);
        }

        @Override
        public boolean isRandomlyTicking(BlockState state) {
            return ticking && state.getValue(HALF) == DoubleBlockHalf.LOWER;
        }

        @Override
        public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (!isRandomlyTicking(state)) {
                return;
            }

            BlockState upper = level.getBlockState(pos.above());
            if (!upper.is(this) || upper.getValue(HALF) != DoubleBlockHalf.UPPER) {
                return;
            }

            DoorWeatheringTick tick = new DoorWeatheringTick(this);
            tick.onRandomTick(state, level, pos, random);
            if (tick.selected != null && level.getBlockState(pos) == state) {
                CopperDoors.replace(level, pos, tick.selected);
            }
        }
    }

    /**
     * Uses vanilla weathering probability and neighborhood evaluation without
     * allowing its final single-position write to split a double-height door.
     * Each invocation owns its selection, so no mutable state is shared between
     * blocks, dimensions or nested updates.
     */
    private static final class DoorWeatheringTick implements WeatheringCopper {
        private final AgingDoor door;
        private BlockState selected;

        private DoorWeatheringTick(AgingDoor door) {
            this.door = door;
        }

        @Override
        public WeatherState getAge() {
            return door.getAge();
        }

        @Override
        public float getChanceModifier() {
            return door.getChanceModifier();
        }

        @Override
        public Optional<BlockState> getNext(BlockState state) {
            // Vanilla requests the next state after its probability checks.
            // Defer the write to replace(), which commits both door halves.
            selected = door.getNext(state).orElse(null);
            return Optional.empty();
        }
    }

    private static class CopperTrapDoor extends TrapDoorBlock {
        protected CopperTrapDoor(BlockBehaviour.Properties properties) {
            super(properties, COPPER_TYPE);
        }

        @Override
        public boolean isRandomlyTicking(BlockState state) {
            return false;
        }

        @Override
        public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
            return List.of(new ItemStack(this));
        }
    }

    private static final class AgingTrapDoor extends CopperTrapDoor implements Aging {
        private final boolean ticking;

        private AgingTrapDoor(BlockBehaviour.Properties properties, Finish finish) {
            super(properties);
            this.ticking = canAge(finish);
        }

        @Override
        public boolean isRandomlyTicking(BlockState state) {
            return ticking;
        }

        @Override
        public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (ticking) {
                onRandomTick(state, level, pos, random);
            }
        }
    }
}
