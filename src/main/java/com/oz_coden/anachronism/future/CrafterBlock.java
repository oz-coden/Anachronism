package com.oz_coden.anachronism.future;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

public final class CrafterBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final BooleanProperty TRIGGERED = BlockStateProperties.TRIGGERED;
    public static final BooleanProperty CRAFTING = BooleanProperty.create("crafting");

    private static final int CRAFT_DELAY = 4;
    private static final int ANIMATION_DURATION = 6;
    private static final String PENDING_KEY = "anachronism:pending_crafts";
    private static final String RESET_KEY = "anachronism:crafting_reset";

    public CrafterBlock() {
        super(BlockBehaviour.Properties.of()
                .strength(1.5F, 3.5F)
                .sound(SoundType.METAL));
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(TRIGGERED, false)
                .setValue(CRAFTING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, TRIGGERED, CRAFTING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING,
                context.getNearestLookingDirection().getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CrafterEntity(pos, state);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos,
                        BlockState oldState, boolean moving) {
        super.onPlace(state, level, pos, oldState, moving);
        if (!oldState.is(this) && level instanceof ServerLevel server) {
            updatePower(server, pos, state);
        }
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos,
                                Block neighborBlock, BlockPos neighborPos, boolean moving) {
        if (level instanceof ServerLevel server) {
            updatePower(server, pos, state);
        }
    }

    private void updatePower(ServerLevel level, BlockPos pos, BlockState state) {
        boolean powered = level.hasNeighborSignal(pos);
        if (powered == state.getValue(TRIGGERED)) {
            return;
        }

        level.setBlock(pos, state.setValue(TRIGGERED, powered), Block.UPDATE_CLIENTS);
        if (!powered || !(level.getBlockEntity(pos) instanceof CrafterEntity crafter)) {
            return;
        }

        // Vanilla coalesces scheduled ticks for the same block and position.
        // Keep each rising edge separately so short pulses are not lost.
        CompoundTag data = crafter.getPersistentData();
        long[] pending = data.getLongArray(PENDING_KEY);
        long[] updated = Arrays.copyOf(pending, pending.length + 1);
        updated[pending.length] = level.getGameTime() + CRAFT_DELAY;
        data.putLongArray(PENDING_KEY, updated);
        level.scheduleTick(pos, this, CRAFT_DELAY);
        crafter.setChanged();
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof CrafterEntity crafter)) {
            return;
        }

        CompoundTag data = crafter.getPersistentData();
        long now = level.getGameTime();
        long[] pending = data.getLongArray(PENDING_KEY);
        boolean changed = false;

        if (pending.length > 0 && pending[0] <= now) {
            if (pending.length == 1) {
                data.remove(PENDING_KEY);
            } else {
                data.putLongArray(PENDING_KEY, Arrays.copyOfRange(pending, 1, pending.length));
            }

            data.putLong(RESET_KEY, now + ANIMATION_DURATION);
            if (!state.getValue(CRAFTING)) {
                level.setBlock(pos, state.setValue(CRAFTING, true), Block.UPDATE_CLIENTS);
            }

            crafter.craft(level);
            if (level.getBlockEntity(pos) != crafter) {
                return;
            }
            changed = true;
        } else if (data.contains(RESET_KEY) && data.getLong(RESET_KEY) <= now) {
            data.remove(RESET_KEY);
            if (state.getValue(CRAFTING)) {
                level.setBlock(pos, state.setValue(CRAFTING, false), Block.UPDATE_CLIENTS);
            }
            changed = true;
        }

        if (changed) {
            crafter.setChanged();
        }

        scheduleNext(level, pos, data);
    }

    private void scheduleNext(ServerLevel level, BlockPos pos, CompoundTag data) {
        long[] pending = data.getLongArray(PENDING_KEY);
        long next = pending.length == 0 ? Long.MAX_VALUE : pending[0];
        if (data.contains(RESET_KEY)) {
            next = Math.min(next, data.getLong(RESET_KEY));
        }
        if (next == Long.MAX_VALUE) {
            return;
        }

        // Limit the delay so a later rising edge cannot be blocked by a
        // previously scheduled animation reset.
        int delay = (int) Math.max(1L, Math.min((long) CRAFT_DELAY,
                next - level.getGameTime()));
        level.scheduleTick(pos, this, delay);
    }

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof CrafterEntity crafter) {
            return crafter.signal();
        }
        return 0;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos,
                                 Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof CrafterEntity crafter) {
            player.openMenu(crafter);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos,
                         BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock())) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof CrafterEntity crafter) {
                Containers.dropContents(level, pos, crafter);
                level.updateNeighbourForOutputSignal(pos, this);
            }
            super.onRemove(state, level, pos, newState, moving);
        }
    }
}
