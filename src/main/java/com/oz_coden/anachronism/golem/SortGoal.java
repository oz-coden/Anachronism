package com.oz_coden.anachronism.golem;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import com.oz_coden.anachronism.future.CopperChests.CopperChestEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/** Server-side sorting. A plan never owns an item; the hand is the only cargo. */
public final class SortGoal extends Goal {
    private static final Pattern SOURCE_NAME = Pattern.compile(
            "^(waxed_)?(exposed_|weathered_|oxidized_)?copper_chest$");
    private static final int HORIZONTAL = 6;
    private static final int VERTICAL = 3;
    private static final int MAX_CHESTS = 8;
    private static final int MAX_MOVE = 16;
    private static final int SEARCH_DELAY = 60;
    private static final int FAILURE_DELAY = 240;
    private static final int TRAVEL_LIMIT = 160;
    private static final int RETRY_LIMIT = 2;
    private static final double REACH_SQR = 5.0625D;

    private final CopperGolem mob;
    private final Map<BlockPos, Long> avoided = new HashMap<>();
    private long nextSearch;
    private long deadline;
    private long nextPath;
    private int attempts;
    private boolean running;
    private boolean collecting;
    private BlockPos source;
    private BlockPos target;
    private int sourceSlot;
    private ItemStack expected = ItemStack.EMPTY;

    private record Destination(int slot, int room, boolean matching) {}

    public SortGoal(CopperGolem mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!(mob.level() instanceof ServerLevel level) || !available(level)) {
            return false;
        }
        long now = level.getGameTime();
        if (now < nextSearch) {
            return false;
        }
        nextSearch = now + SEARCH_DELAY + mob.getRandom().nextInt(21);
        avoided.entrySet().removeIf(entry -> entry.getValue() <= now);
        clearPlan();

        ItemStack hand = mob.getMainHandItem();
        boolean needSource = hand.isEmpty();
        List<RandomizableContainerBlockEntity> sources = new ArrayList<>(MAX_CHESTS);
        List<RandomizableContainerBlockEntity> targets = new ArrayList<>(MAX_CHESTS);
        BlockPos origin = mob.blockPosition();
        for (BlockPos cursor : BlockPos.withinManhattan(origin, HORIZONTAL, VERTICAL, HORIZONTAL)) {
            if (targets.size() >= MAX_CHESTS && (!needSource || sources.size() >= MAX_CHESTS)) {
                break;
            }
            if (avoided.containsKey(cursor)) {
                continue;
            }
            LevelChunk chunk = loaded(level, cursor);
            if (chunk == null) {
                continue;
            }
            BlockState state = chunk.getBlockState(cursor);
            boolean vanilla = state.is(Blocks.CHEST);
            if (vanilla ? targets.size() >= MAX_CHESTS
                    : !needSource || sources.size() >= MAX_CHESTS || !isSource(state)) {
                continue;
            }
            RandomizableContainerBlockEntity chest = accessible(level, cursor.immutable(), !vanilla);
            if (chest != null) {
                (vanilla ? targets : sources).add(chest);
            }
        }
        if (targets.isEmpty()) {
            return false;
        }

        // Complete the matching pass before considering any empty chest.
        for (int pass = 0; pass < 2; pass++) {
            boolean matching = pass == 0;
            if (!needSource) {
                BlockPos destination = chooseTarget(targets, hand, matching, null, -1);
                if (destination != null) {
                    target = destination;
                    expected = hand.copy();
                    return true;
                }
                continue;
            }
            for (RandomizableContainerBlockEntity chest : sources) {
                for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                    ItemStack stack = chest.getItem(slot);
                    if (stack.isEmpty()) {
                        continue;
                    }
                    BlockPos destination = chooseTarget(targets, stack, matching, chest, slot);
                    if (destination != null) {
                        source = chest.getBlockPos().immutable();
                        sourceSlot = slot;
                        target = destination;
                        expected = stack.copy();
                        collecting = true;
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static BlockPos chooseTarget(List<RandomizableContainerBlockEntity> targets, ItemStack stack,
            boolean matching, RandomizableContainerBlockEntity from, int sourceSlot) {
        for (RandomizableContainerBlockEntity chest : targets) {
            Destination destination = destination(chest, stack);
            if (destination == null || destination.matching() != matching) {
                continue;
            }
            if (from != null && !from.canTakeItem(chest, sourceSlot, stack)) {
                continue;
            }
            return chest.getBlockPos().immutable();
        }
        return null;
    }

    @Override
    public void start() {
        running = true;
        beginLeg();
    }

    private void beginLeg() {
        long now = mob.level().getGameTime();
        deadline = now + TRAVEL_LIMIT;
        nextPath = now;
        attempts = 0;
    }

    @Override
    public boolean canContinueToUse() {
        if (!running || !(mob.level() instanceof ServerLevel level) || !available(level)) {
            return false;
        }
        return collecting ? mob.getMainHandItem().isEmpty()
                : ItemStack.matches(expected, mob.getMainHandItem());
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (!canContinueToUse() || !(mob.level() instanceof ServerLevel level)) {
            return;
        }
        BlockPos goal = collecting ? source : target;
        long now = level.getGameTime();
        if (now >= deadline || loaded(level, goal) == null) {
            fail(goal);
            return;
        }
        Vec3 center = Vec3.atCenterOf(goal);
        mob.getLookControl().setLookAt(center.x, center.y, center.z);
        if (mob.distanceToSqr(center) <= REACH_SQR && visible(level, goal)) {
            mob.getNavigation().stop();
            if (collecting) {
                if (!collect(level)) {
                    fail(goal);
                    return;
                }
                collecting = false;
                beginLeg();
            } else {
                if (!deposit(level)) {
                    fail(goal);
                    return;
                }
                running = false;
            }
            return;
        }

        // PathNavigation builds a region wider than the requested search radius.
        if (!navigationAreaLoaded(level)) {
            fail(goal);
            return;
        }
        if (!mob.getNavigation().isDone() || now < nextPath) {
            return;
        }
        if (attempts >= RETRY_LIMIT) {
            fail(goal);
            return;
        }
        attempts++;
        nextPath = now + 20;
        Path path = mob.getNavigation().createPath(goal, 1);
        if (path == null || !path.canReach() || !mob.getNavigation().moveTo(path, 1.0D)) {
            if (attempts >= RETRY_LIMIT) {
                fail(goal);
            }
        }
    }

    private boolean collect(ServerLevel level) {
        if (!mob.getMainHandItem().isEmpty()) {
            return false;
        }
        RandomizableContainerBlockEntity from = accessible(level, source, true);
        RandomizableContainerBlockEntity to = accessible(level, target, false);
        if (from == null || to == null || sourceSlot < 0 || sourceSlot >= from.getContainerSize()) {
            return false;
        }
        ItemStack live = from.getItem(sourceSlot);
        if (live.isEmpty() || !ItemStack.matches(expected, live)) {
            return false;
        }
        Destination destination = destination(to, live);
        if (destination == null || !from.canTakeItem(to, sourceSlot, live)) {
            return false;
        }
        int count = Math.min(MAX_MOVE, Math.min(live.getCount(), destination.room()));
        if (count <= 0 || from.getItem(sourceSlot) != live
                || !ItemStack.matches(expected, live) || !mob.getMainHandItem().isEmpty()) {
            return false;
        }

        // Split the live copper chest stack, not the planning snapshot.
        // No deferred removal, reservation or inventory rollback is needed.
        ItemStack cargo = live.split(count);
        mob.setItemSlot(EquipmentSlot.MAINHAND, cargo);
        from.setChanged();
        expected = cargo.copy();
        return true;
    }

    private boolean deposit(ServerLevel level) {
        RandomizableContainerBlockEntity chest = accessible(level, target, false);
        ItemStack hand = mob.getMainHandItem();
        if (chest == null || hand.isEmpty() || !ItemStack.matches(expected, hand)) {
            return false;
        }
        Destination destination = destination(chest, hand);
        if (destination == null) {
            return false;
        }
        int slot = destination.slot();
        ItemStack current = chest.getItem(slot);
        if (!current.isEmpty() && !ItemStack.isSameItemSameTags(current, hand)) {
            return false;
        }
        int limit = Math.min(chest.getMaxStackSize(), hand.getMaxStackSize());
        int room = limit - current.getCount();
        int count = Math.min(MAX_MOVE, Math.min(hand.getCount(), Math.min(room, destination.room())));
        if (count <= 0 || !chest.canPlaceItem(slot, hand)
                || chest.getItem(slot) != current || mob.getMainHandItem() != hand
                || !ItemStack.matches(expected, hand)) {
            return false;
        }

        // The destination is an ordinary vanilla ChestBlockEntity. Mutate the
        // live stacks on the server thread before notifying block observers.
        if (current.isEmpty()) {
            ItemStack moved = hand.split(count);
            chest.setItem(slot, moved);
        } else {
            hand.shrink(count);
            current.grow(count);
            chest.setChanged();
        }
        if (hand.isEmpty() && mob.getMainHandItem() == hand) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
        return true;
    }

    private static Destination destination(RandomizableContainerBlockEntity chest, ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        int limit = Math.min(chest.getMaxStackSize(), stack.getMaxStackSize());
        int emptySlot = -1;
        boolean occupied = false;
        boolean matching = false;
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            ItemStack entry = chest.getItem(slot);
            if (entry.isEmpty()) {
                if (emptySlot < 0 && chest.canPlaceItem(slot, stack)) {
                    emptySlot = slot;
                }
                continue;
            }
            occupied = true;
            if (!ItemStack.isSameItemSameTags(entry, stack)) {
                continue;
            }
            matching = true;
            int room = Math.min(limit, entry.getMaxStackSize()) - entry.getCount();
            if (room > 0 && chest.canPlaceItem(slot, stack)) {
                return new Destination(slot, room, true);
            }
        }
        if (emptySlot >= 0 && limit > 0 && (matching || !occupied)) {
            return new Destination(emptySlot, limit, matching);
        }
        return null;
    }

    private static RandomizableContainerBlockEntity accessible(ServerLevel level, BlockPos pos, boolean source) {
        LevelChunk chunk = loaded(level, pos);
        if (chunk == null || !level.getWorldBorder().isWithinBounds(pos)) {
            return null;
        }
        BlockState state = chunk.getBlockState(pos);
        if (source ? !isSource(state)
                : !state.is(Blocks.CHEST) || state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            return null;
        }
        BlockEntity entity = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
        if (!(entity instanceof RandomizableContainerBlockEntity chest) || chest.isRemoved()
                || chest.getLevel() != level || !chest.getBlockState().equals(state)
                || (source ? !(chest instanceof CopperChestEntity copper) || copper.isViewed()
                    : chest.getType() != BlockEntityType.CHEST)) {
            return null;
        }

        // Vanilla serializes a pending loot table without unpacking it. Check
        // both access restrictions before any inventory getter is invoked.
        CompoundTag data = chest.saveWithoutMetadata();
        if (data.contains("LootTable") || data.contains("Lock")
                || chest.getContainerSize() != 27
                || (!source && ChestBlockEntity.getOpenCount(level, pos) != 0)
                || ChestBlock.isChestBlockedAt(level, pos)) {
            return null;
        }
        return chest;
    }

    private static boolean isSource(BlockState state) {
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        return id != null && "anachronism".equals(id.getNamespace())
                && SOURCE_NAME.matcher(id.getPath()).matches();
    }

    private static LevelChunk loaded(ServerLevel level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos)) {
            return null;
        }
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private boolean visible(ServerLevel level, BlockPos goal) {
        BlockPos origin = mob.blockPosition();
        int minX = (Math.min(origin.getX(), goal.getX()) - 1) >> 4;
        int maxX = (Math.max(origin.getX(), goal.getX()) + 1) >> 4;
        int minZ = (Math.min(origin.getZ(), goal.getZ()) - 1) >> 4;
        int maxZ = (Math.max(origin.getZ(), goal.getZ()) + 1) >> 4;
        if (!chunksLoaded(level, minX, maxX, minZ, maxZ)) {
            return false;
        }
        BlockHitResult hit = level.clip(new ClipContext(mob.getEyePosition(),
                Vec3.atCenterOf(goal), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(goal);
    }

    private boolean navigationAreaLoaded(ServerLevel level) {
        double range = mob.getAttributeValue(Attributes.FOLLOW_RANGE);
        if (!Double.isFinite(range) || range < 0.0D || range > 48.0D) {
            return false;
        }
        int radius = (int) Math.ceil(range) + 10;
        BlockPos origin = mob.blockPosition();
        return chunksLoaded(level, (origin.getX() - radius) >> 4,
                (origin.getX() + radius) >> 4, (origin.getZ() - radius) >> 4,
                (origin.getZ() + radius) >> 4);
    }

    private static boolean chunksLoaded(ServerLevel level, int minX, int maxX, int minZ, int maxZ) {
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (level.getChunkSource().getChunkNow(x, z) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean available(ServerLevel level) {
        return level.getServer().isSameThread() && mob.isAlive() && !mob.isNoAi()
                && !mob.isPassenger() && mob.stage() < 3 && GolemKit.enabled();
    }

    private void fail(BlockPos pos) {
        avoided.put(pos.immutable(), mob.level().getGameTime() + FAILURE_DELAY);
        mob.getNavigation().stop();
        running = false;
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        running = false;
        nextSearch = Math.max(nextSearch, mob.level().getGameTime() + 20);
        clearPlan();
    }

    private void clearPlan() {
        collecting = false;
        source = null;
        target = null;
        sourceSlot = -1;
        expected = ItemStack.EMPTY;
    }
}
