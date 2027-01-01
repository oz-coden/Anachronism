package com.oz_coden.anachronism.future;

import com.oz_coden.anachronism.ModAudio;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.RandomSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.Objects;

/**
 * Independent, single-container copper chests. All finishes share one block
 * entity type so a finish transition can retain the live inventory and menu.
 */
public final class CopperChests {
    private static final String BASE = "copper_chest";
    private static final String MOD_ID = "anachronism";

    private static final DeferredRegister<BlockEntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MOD_ID);

    public static final RegistryObject<BlockEntityType<CopperChestEntity>> TYPE =
            ENTITY_TYPES.register(BASE, () -> BlockEntityType.Builder.of(
                    CopperChestEntity::new, validBlocks()).build(null));

    private CopperChests() {
    }

    /** Register once on the mod event bus, alongside CopperSet.register. */
    public static void bind(IEventBus bus) {
        ENTITY_TYPES.register(Objects.requireNonNull(bus, "bus"));
    }

    private static Block[] validBlocks() {
        WeatheringCopper.WeatherState[] ages = WeatheringCopper.WeatherState.values();
        Block[] blocks = new Block[ages.length * 2];
        int index = 0;
        for (WeatheringCopper.WeatherState age : ages) {
            for (boolean waxed : new boolean[]{false, true}) {
                Finish finish = new Finish(age, waxed);
                blocks[index++] = Objects.requireNonNull(CopperSet.get(BASE, finish),
                        "Missing registered block: " + finish.id(BASE));
            }
        }
        return blocks;
    }

    public static Block create(String base, Finish finish) {
        if (!BASE.equals(base)) {
            throw new IllegalArgumentException("Unsupported copper chest base: " + base);
        }
        Objects.requireNonNull(finish, "finish");
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
                .mapColor(mapColor(finish.age()))
                .strength(2.5F, 6.0F)
                .sound(SoundType.COPPER)
                .noOcclusion();
        if (finish.waxed()) {
            return new StorageBlock(properties);
        }
        return new AgingStorageBlock(properties, finish.age());
    }

    private static MapColor mapColor(WeatheringCopper.WeatherState age) {
        return switch (age) {
            case UNAFFECTED -> MapColor.COLOR_ORANGE;
            case EXPOSED -> MapColor.TERRACOTTA_LIGHT_GRAY;
            case WEATHERED -> MapColor.WARPED_STEM;
            case OXIDIZED -> MapColor.WARPED_NYLIUM;
        };
    }

    /**
     * Changes only the finish. Facing and waterlogging belong to the existing
     * chest, not to the caller's target state. No inventory is copied or cleared.
     * Must be invoked on the server thread.
     */
    public static boolean replace(ServerLevel level, BlockPos pos, BlockState target) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(pos, "pos");
        Objects.requireNonNull(target, "target");
        if (!level.hasChunkAt(pos)) {
            return false;
        }
        BlockState current = level.getBlockState(pos);
        if (!(current.getBlock() instanceof StorageBlock)
                || !(target.getBlock() instanceof StorageBlock)
                || current.getBlock() == target.getBlock()) {
            return false;
        }
        if (!(level.getBlockEntity(pos) instanceof CopperChestEntity chest)
                || chest.isRemoved() || chest.getType() != TYPE.get()
                || !chest.getType().isValid(target)) {
            return false;
        }
        BlockState replacement = target
                .setValue(StorageBlock.FACING, current.getValue(StorageBlock.FACING))
                .setValue(StorageBlock.WATERLOGGED, current.getValue(StorageBlock.WATERLOGGED));
        if (!level.setBlock(pos, replacement, Block.UPDATE_ALL)) {
            return false;
        }
        if (level.getBlockEntity(pos) != chest || chest.isRemoved()
                || !level.getBlockState(pos).is(replacement.getBlock())) {
            return false;
        }
        chest.setChanged();
        level.updateNeighbourForOutputSignal(pos, replacement.getBlock());
        return true;
    }

    @SuppressWarnings("deprecation")
    private static class StorageBlock extends BaseEntityBlock implements SimpleWaterloggedBlock {
        private static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
        private static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
        private static final VoxelShape SHAPE = Block.box(1.0D, 0.0D, 1.0D,
                15.0D, 14.0D, 15.0D);

        private StorageBlock(BlockBehaviour.Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any()
                    .setValue(FACING, Direction.NORTH)
                    .setValue(WATERLOGGED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, WATERLOGGED);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            FluidState fluid = context.getLevel().getFluidState(context.getClickedPos());
            return defaultBlockState()
                    .setValue(FACING, context.getHorizontalDirection().getOpposite())
                    .setValue(WATERLOGGED, fluid.getType() == Fluids.WATER);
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
        public FluidState getFluidState(BlockState state) {
            return state.getValue(WATERLOGGED)
                    ? Fluids.WATER.getSource(false) : super.getFluidState(state);
        }

        @Override
        public BlockState updateShape(BlockState state, Direction direction,
                                      BlockState neighbour, LevelAccessor level,
                                      BlockPos pos, BlockPos neighbourPos) {
            if (state.getValue(WATERLOGGED)) {
                level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
            }
            return super.updateShape(state, direction, neighbour, level, pos, neighbourPos);
        }

        @Override
        public RenderShape getRenderShape(BlockState state) {
            return RenderShape.MODEL;
        }

        @Override
        public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos,
                                   CollisionContext context) {
            return SHAPE;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new CopperChestEntity(pos, state);
        }

        @Override
        public void setPlacedBy(Level level, BlockPos pos, BlockState state,
                                LivingEntity placer, ItemStack stack) {
            super.setPlacedBy(level, pos, state, placer, stack);
            if (!level.isClientSide && stack.hasCustomHoverName()
                    && level.getBlockEntity(pos) instanceof CopperChestEntity chest) {
                chest.setCustomName(stack.getHoverName());
                chest.setChanged();
            }
        }

        @Override
        public InteractionResult use(BlockState state, Level level, BlockPos pos,
                                     Player player, InteractionHand hand, BlockHitResult hit) {
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            BlockPos above = pos.above();
            if (level.getBlockState(above).isRedstoneConductor(level, above)) {
                return InteractionResult.CONSUME;
            }
            if (level.getBlockEntity(pos) instanceof CopperChestEntity chest
                    && player.openMenu(chest).isPresent()) {
                player.awardStat(Stats.OPEN_CHEST);
                net.minecraft.world.entity.monster.piglin.PiglinAi.angerNearbyPiglins(player, true);
            }
            return InteractionResult.CONSUME;
        }

        @Override
        public boolean hasAnalogOutputSignal(BlockState state) {
            return true;
        }

        @Override
        public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
            if (level.getBlockEntity(pos) instanceof CopperChestEntity chest) {
                return AbstractContainerMenu.getRedstoneSignalFromContainer(chest);
            }
            return 0;
        }

        @Override
        public void onRemove(BlockState state, Level level, BlockPos pos,
                             BlockState next, boolean moving) {
            // LevelChunk will update the retained entity's block state. Calling
            // the superclass for a different finish would invalidate that entity.
            // This path also covers WeatheringCopper's direct state replacement.
            if (next.getBlock() instanceof StorageBlock) {
                return;
            }
            if (!level.isClientSide
                    && level.getBlockEntity(pos) instanceof CopperChestEntity chest) {
                Containers.dropContents(level, pos, chest);
                level.updateNeighbourForOutputSignal(pos, this);
            }
            super.onRemove(state, level, pos, next, moving);
        }
    }

    private static final class AgingStorageBlock extends StorageBlock implements Aging {
        private final boolean canWeather;

        private AgingStorageBlock(BlockBehaviour.Properties properties,
                                  WeatheringCopper.WeatherState age) {
            super(properties);
            canWeather = age != WeatheringCopper.WeatherState.OXIDIZED;
        }

        @Override
        public boolean isRandomlyTicking(BlockState state) {
            return canWeather;
        }

        @Override
        public void randomTick(BlockState state, ServerLevel level, BlockPos pos,
                               RandomSource random) {
            if (canWeather && level.getBlockEntity(pos) instanceof CopperChestEntity chest
                    && !chest.isRemoved()) {
                onRandomTick(state, level, pos, random);
            }
        }
    }

    /**
     * Uses the standard container persistence, locking and loot-table contract.
     * The vanilla three-row menu operates directly on this live container.
     */
    public static final class CopperChestEntity extends RandomizableContainerBlockEntity {
        private static final int SIZE = 27;
        private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        private int viewers;
        public boolean isViewed() {
            if (viewers <= 0 || level == null) return false;
            for (Player viewer : level.players()) {
                if (!viewer.isSpectator() && viewer.containerMenu instanceof ChestMenu menu
                        && menu.getContainer() == this) return true;
            }
            viewers = 0;
            return false;
        }

        public CopperChestEntity(BlockPos pos, BlockState state) {
            super(TYPE.get(), pos, state);
        }

        @Override
        public int getContainerSize() {
            return SIZE;
        }

        @Override
        protected NonNullList<ItemStack> getItems() {
            return items;
        }

        @Override
        protected void setItems(NonNullList<ItemStack> items) {
            this.items = items;
        }

        @Override
        protected Component getDefaultName() {
            return getBlockState().getBlock().getName();
        }

        @Override
        protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
            return ChestMenu.threeRows(containerId, inventory, this);
        }

        @Override
        public boolean stillValid(Player player) {
            return !isRemoved() && level != null
                    && level.getBlockEntity(worldPosition) == this
                    && level.getBlockState(worldPosition).getBlock() instanceof StorageBlock
                    && player.distanceToSqr(worldPosition.getX() + 0.5D,
                            worldPosition.getY() + 0.5D,
                            worldPosition.getZ() + 0.5D) <= 64.0D;
        }

        @Override
        public void startOpen(Player player) {
            if (level == null || level.isClientSide || isRemoved() || player.isSpectator()) {
                return;
            }
            if (viewers++ == 0) {
                level.gameEvent(player, net.minecraft.world.level.gameevent.GameEvent.CONTAINER_OPEN, worldPosition);
                level.playSound(null, worldPosition, chestSound("open"),
                        SoundSource.BLOCKS, 0.5F, 0.9F + level.random.nextFloat() * 0.1F);
            }
        }

        private net.minecraft.sounds.SoundEvent chestSound(String action) {
            String id = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(getBlockState().getBlock()).getPath();
            String stage = id.contains("oxidized_") ? "oxidized_" : id.contains("weathered_") ? "weathered_" : "";
            return ModAudio.get("block.copper_chest.copper_chest_" + stage + action);
        }

        @Override
        public void stopOpen(Player player) {
            if (level == null || level.isClientSide || isRemoved()
                    || player.isSpectator() || viewers == 0) {
                return;
            }
            if (--viewers == 0) {
                level.gameEvent(player, net.minecraft.world.level.gameevent.GameEvent.CONTAINER_CLOSE, worldPosition);
                level.playSound(null, worldPosition, chestSound("close"),
                        SoundSource.BLOCKS, 0.5F, 0.9F + level.random.nextFloat() * 0.1F);
            }
        }

        @Override
        protected void saveAdditional(CompoundTag tag) {
            super.saveAdditional(tag);
            if (!trySaveLootTable(tag)) {
                ContainerHelper.saveAllItems(tag, items);
            }
        }

        @Override
        public void load(CompoundTag tag) {
            super.load(tag);
            items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
            lootTable = null;
            lootTableSeed = 0L;
            if (!tryLoadLootTable(tag)) {
                ContainerHelper.loadAllItems(tag, items);
            }
        }
    }
}
