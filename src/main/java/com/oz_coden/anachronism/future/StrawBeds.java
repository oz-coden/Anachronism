package com.oz_coden.anachronism.future;

import com.oz_coden.anachronism.ModAudio;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BedItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerSetSpawnEvent;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.level.SleepFinishedTimeEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class StrawBeds {
    private static final String MOD_ID = "anachronism";

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);

    public static final RegistryObject<Block> STRAW_BED = BLOCKS.register(
            "straw_bed", StrawBedBlock::new);

    public static final RegistryObject<Item> STRAW_BED_ITEM = ITEMS.register(
            "straw_bed", () -> new BedItem(STRAW_BED.get(),
                    new Item.Properties().stacksTo(1)));

    private static final ThreadLocal<SpawnGuard> SPAWN_GUARD = new ThreadLocal<>();

    // Accessed only from logical-server events.
    private static final Map<ServerLevel, Map<UUID, SleepCandidate>> PENDING =
            new IdentityHashMap<>();

    private static boolean registered;

    private StrawBeds() {
    }

    public static void register(IEventBus modBus) {
        if (registered) {
            return;
        }
        registered = true;

        BLOCKS.register(modBus);
        ITEMS.register(modBus);

        IEventBus forgeBus = MinecraftForge.EVENT_BUS;
        forgeBus.addListener(EventPriority.HIGHEST, StrawBeds::onSetSpawn);
        forgeBus.addListener(EventPriority.LOWEST, StrawBeds::onSleepFinished);
        forgeBus.addListener(StrawBeds::onWakeUp);
        forgeBus.addListener(EventPriority.LOWEST, StrawBeds::onLevelTick);
        forgeBus.addListener(StrawBeds::onLevelUnload);
    }

    public static void display(CreativeModeTab.Output output) {
        output.accept(STRAW_BED_ITEM.get());
    }

    private static void onSetSpawn(PlayerSetSpawnEvent event) {
        SpawnGuard guard = SPAWN_GUARD.get();
        if (guard == null || event.getEntity() != guard.player()) {
            return;
        }

        if (guard.head().equals(event.getNewSpawn())
                && guard.player().level().dimension().equals(event.getSpawnLevel())) {
            // Veto the write itself, rather than restoring an incomplete snapshot.
            event.setCanceled(true);
        }
    }

    private static void onSleepFinished(SleepFinishedTimeEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        PENDING.remove(level);
        long oldTime = level.getDayTime();
        if (event.getNewTime() <= oldTime) {
            return;
        }

        Map<UUID, SleepCandidate> candidates = new HashMap<>();
        for (ServerPlayer player : level.players()) {
            if (!player.isSleeping()) {
                continue;
            }

            BlockPos head = player.getSleepingPos().orElse(null);
            if (head == null || !isIntactBed(level, head)) {
                continue;
            }

            BlockState state = level.getBlockState(head);
            if (!state.getValue(BedBlock.OCCUPIED)) {
                continue;
            }

            candidates.put(player.getUUID(), new SleepCandidate(
                    head.immutable(), state.getValue(BedBlock.FACING), oldTime));
        }

        if (!candidates.isEmpty()) {
            PENDING.put(level, candidates);
        }
    }

    private static void onWakeUp(PlayerWakeUpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        ServerLevel level = player.serverLevel();
        Map<UUID, SleepCandidate> candidates = PENDING.get(level);
        if (candidates == null) {
            return;
        }

        SleepCandidate candidate = candidates.get(player.getUUID());
        if (candidate == null) {
            return;
        }

        // Vanilla applies the sleep time before waking the sleepers.
        if (level.getDayTime() <= candidate.oldTime
                || !player.getSleepingPos().filter(candidate.head::equals).isPresent()) {
            candidates.remove(player.getUUID());
            return;
        }

        candidate.wokeAfterTimeChange = true;
    }

    private static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (!(event.level instanceof ServerLevel level)) {
            return;
        }

        if (event.phase == TickEvent.Phase.START) {
            PENDING.remove(level);
            return;
        }

        Map<UUID, SleepCandidate> candidates = PENDING.get(level);
        if (candidates == null) {
            return;
        }

        for (SleepCandidate candidate : candidates.values()) {
            if (candidate.invalidated || !candidate.wokeAfterTimeChange
                    || level.getDayTime() <= candidate.oldTime) {
                continue;
            }

            BlockPos head = candidate.head;
            if (!isIntactBed(level, head)) {
                continue;
            }

            BlockState headState = level.getBlockState(head);
            if (headState.getValue(BedBlock.FACING) != candidate.facing
                    || headState.getValue(BedBlock.OCCUPIED)) {
                continue;
            }

            consumeBed(level, head, candidate.facing);
        }
        PENDING.remove(level);
    }

    private static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            PENDING.remove(level);
        }
    }

    private static boolean isIntactBed(ServerLevel level, BlockPos head) {
        if (!level.hasChunkAt(head)) {
            return false;
        }

        BlockState headState = level.getBlockState(head);
        if (!headState.is(STRAW_BED.get())
                || headState.getValue(BedBlock.PART) != BedPart.HEAD) {
            return false;
        }

        Direction facing = headState.getValue(BedBlock.FACING);
        BlockPos foot = head.relative(facing.getOpposite());
        if (!level.hasChunkAt(foot)) {
            return false;
        }

        BlockState footState = level.getBlockState(foot);
        return footState.is(STRAW_BED.get())
                && footState.getValue(BedBlock.PART) == BedPart.FOOT
                && footState.getValue(BedBlock.FACING) == facing;
    }

    private static void consumeBed(ServerLevel level, BlockPos head, Direction facing) {
        BlockPos foot = head.relative(facing.getOpposite());
        BlockState air = Blocks.AIR.defaultBlockState();
        Block bed = STRAW_BED.get();

        // Suppress shape propagation until both halves have been removed.
        // Neither half may produce a loot-table drop during consumption.
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE
                | Block.UPDATE_SUPPRESS_DROPS;

        if (!level.setBlock(head, air, flags)) {
            return;
        }

        ModAudio.block(level, head, "block.straw_bed.break_leave");
        BlockState footState = level.getBlockState(foot);
        if (footState.is(bed)
                && footState.getValue(BedBlock.PART) == BedPart.FOOT
                && footState.getValue(BedBlock.FACING) == facing) {
            level.setBlock(foot, air, flags);
        }

        level.updateNeighborsAt(head, bed);
        level.updateNeighborsAt(foot, bed);
        level.getBlockState(head).updateNeighbourShapes(level, head, Block.UPDATE_ALL);
        level.getBlockState(foot).updateNeighbourShapes(level, foot, Block.UPDATE_ALL);
    }

    private record SpawnGuard(ServerPlayer player, BlockPos head) {
    }

    private static final class SleepCandidate {
        private final BlockPos head;
        private final Direction facing;
        private final long oldTime;
        private boolean wokeAfterTimeChange;
        private boolean invalidated;

        private SleepCandidate(BlockPos head, Direction facing, long oldTime) {
            this.head = head;
            this.facing = facing;
            this.oldTime = oldTime;
        }
    }

    private static final class StrawBedBlock extends BedBlock {
        private StrawBedBlock() {
            super(DyeColor.YELLOW, BlockBehaviour.Properties.copy(Blocks.WHITE_BED)
                    .strength(0.2F)
                    .sound(ModAudio.type("block.straw_bed", SoundType.GRASS))
                    .noOcclusion());
        }

        @Override
        public InteractionResult use(BlockState state, Level level, BlockPos pos,
                                     Player player, InteractionHand hand,
                                     BlockHitResult hit) {
            if (level.isClientSide || !(player instanceof ServerPlayer serverPlayer)) {
                return super.use(state, level, pos, player, hand, hit);
            }

            Direction facing = state.getValue(FACING);
            BlockPos head = state.getValue(PART) == BedPart.HEAD
                    ? pos : pos.relative(facing);

            if (!isIntactBed(serverPlayer.serverLevel(), head)) {
                return InteractionResult.FAIL;
            }

            SpawnGuard previous = SPAWN_GUARD.get();
            SPAWN_GUARD.set(new SpawnGuard(serverPlayer, head.immutable()));
            try {
                return super.use(state, level, pos, player, hand, hit);
            } finally {
                if (previous == null) {
                    SPAWN_GUARD.remove();
                } else {
                    SPAWN_GUARD.set(previous);
                }
            }
        }

        @Override
        public void onRemove(BlockState state, Level level, BlockPos pos,
                             BlockState newState, boolean isMoving) {
            if (level instanceof ServerLevel serverLevel
                    && (!newState.is(this)
                    || state.getValue(PART) != newState.getValue(PART)
                    || state.getValue(FACING) != newState.getValue(FACING))) {
                Map<UUID, SleepCandidate> candidates = PENDING.get(serverLevel);
                if (candidates != null) {
                    for (SleepCandidate candidate : candidates.values()) {
                        if (candidate.head.equals(pos)
                                || candidate.head.relative(candidate.facing.getOpposite()).equals(pos)) {
                            candidate.invalidated = true;
                        }
                    }
                }
            }
            super.onRemove(state, level, pos, newState, isMoving);
        }

        @Override
        public RenderShape getRenderShape(BlockState state) {
            return RenderShape.MODEL;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            // Geometry is supplied by ordinary block models, not a bed renderer.
            return null;
        }
    }
}
