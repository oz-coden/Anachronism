package com.oz_coden.anachronism.future;

import com.oz_coden.anachronism.ModAudio;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.PositionImpl;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;

public final class CraftLogic {
    private static final int SIZE = 9;
    private static final ThreadLocal<Boolean> RUNNING = new ThreadLocal<>();

    private CraftLogic() {
    }

    public static void run(ServerLevel level, CrafterEntity crafter) {
        if (!level.getServer().isSameThread() || Boolean.TRUE.equals(RUNNING.get())) {
            return;
        }

        RUNNING.set(Boolean.TRUE);
        try {
            boolean success = craftOnce(level, crafter);
            ModAudio.block(level, crafter.getBlockPos(), success ? "block.crafter.craft" : "block.crafter.fail");
        } finally {
            RUNNING.remove();
        }
    }

    private static boolean craftOnce(ServerLevel level, CrafterEntity crafter) {
        BlockPos origin = crafter.getBlockPos();
        if (!isCurrent(level, origin, crafter)) {
            return false;
        }

        BlockState state = level.getBlockState(origin);
        if (!(state.getBlock() instanceof CrafterBlock)) {
            return false;
        }

        Direction facing = state.getValue(CrafterBlock.FACING);
        BlockPos destination = origin.relative(facing);
        if (!level.hasChunkAt(destination)) {
            return false;
        }

        NonNullList<ItemStack> snapshot = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        boolean[] disabled = new boolean[SIZE];
        CraftingContainer grid = new TransientCraftingContainer(new GridMenu(), 3, 3);
        boolean occupied = false;

        for (int slot = 0; slot < SIZE; slot++) {
            disabled[slot] = crafter.disabled(slot);
            ItemStack input = crafter.getItem(slot);
            if (input.isEmpty()) {
                continue;
            }
            if (disabled[slot]) {
                return false;
            }

            occupied = true;
            snapshot.set(slot, input.copy());
            grid.setItem(slot, input.copy());
        }

        if (!occupied) {
            return false;
        }

        Optional<CraftingRecipe> match = level.getRecipeManager().getRecipeFor(
                RecipeType.CRAFTING, grid, level);
        if (match.isEmpty() || !matchesSnapshot(grid, snapshot)) {
            return false;
        }

        CraftingRecipe recipe = match.get();
        // Map scaling needs the player crafting callback to finalize the map.
        if (recipe instanceof net.minecraft.world.item.crafting.MapExtendingRecipe) return false;
        ItemStack result = recipe.assemble(grid, level.registryAccess()).copy();
        if (result.isEmpty() || !result.getItem().isEnabled(level.enabledFeatures())
                || !matchesSnapshot(grid, snapshot)) {
            return false;
        }

        NonNullList<ItemStack> remaining = recipe.getRemainingItems(grid);
        if (remaining.size() != SIZE || !matchesSnapshot(grid, snapshot)) {
            return false;
        }

        NonNullList<ItemStack> remainders = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        for (int slot = 0; slot < SIZE; slot++) {
            ItemStack remainder = remaining.get(slot);
            if (!remainder.isEmpty()) {
                if (!remainder.getItem().isEnabled(level.enabledFeatures())) {
                    return false;
                }
                remainders.set(slot, remainder.copy());
            }
        }

        // Recipe callbacks have finished. Revalidate all live inputs before committing.
        if (!isCurrent(level, origin, crafter) || !level.hasChunkAt(destination)) {
            return false;
        }
        BlockState current = level.getBlockState(origin);
        if (current.getBlock() != state.getBlock()
                || current.getValue(CrafterBlock.FACING) != facing) {
            return false;
        }

        ItemStack[] live = new ItemStack[SIZE];
        for (int slot = 0; slot < SIZE; slot++) {
            ItemStack input = crafter.getItem(slot);
            if (crafter.disabled(slot) != disabled[slot]
                    || !ItemStack.matches(input, snapshot.get(slot))) {
                return false;
            }
            if (!input.isEmpty()) {
                // Reject accidentally shared mutable stacks rather than consuming twice.
                for (int previous = 0; previous < slot; previous++) {
                    if (live[previous] == input) {
                        return false;
                    }
                }
                live[slot] = input;
            }
        }

        // Commit without invoking a container callback between individual ingredients.
        // No output is exposed until every occupied slot has paid for this craft.
        for (ItemStack input : live) {
            if (input != null) {
                input.shrink(1);
            }
        }
        crafter.setChanged();

        emit(level, crafter, origin, destination, facing, result);
        for (ItemStack remainder : remainders) {
            if (!remainder.isEmpty()) {
                emit(level, crafter, origin, destination, facing, remainder);
            }
        }
        return true;
    }

    private static boolean isCurrent(ServerLevel level, BlockPos pos, CrafterEntity crafter) {
        return !crafter.isRemoved()
                && crafter.getLevel() == level
                && level.hasChunkAt(pos)
                && level.getBlockEntity(pos) == crafter
                && crafter.getContainerSize() == SIZE;
    }

    private static boolean matchesSnapshot(CraftingContainer grid, NonNullList<ItemStack> snapshot) {
        for (int slot = 0; slot < SIZE; slot++) {
            if (!ItemStack.matches(grid.getItem(slot), snapshot.get(slot))) {
                return false;
            }
        }
        return true;
    }

    private static void emit(ServerLevel level, CrafterEntity source, BlockPos origin,
            BlockPos destination, Direction facing, ItemStack stack) {
        Direction accessSide = facing.getOpposite();
        ItemStack leftover = stack;

        if (level.hasChunkAt(destination)) {
            Container target = HopperBlockEntity.getContainerAt(level, destination);
            if (target instanceof CrafterEntity next && next != source) {
                while (!leftover.isEmpty() && isCurrent(level, destination, next)) {
                    ItemStack one = leftover.copyWithCount(1);
                    if (!insertContainer(next, accessSide, one).isEmpty()) break;
                    leftover.shrink(1);
                }
            } else if (target != null) {
                if (target != source) {
                    leftover = insertContainer(target, accessSide, leftover);
                }
            } else {
                BlockEntity blockEntity = level.getBlockEntity(destination);
                if (blockEntity != null && blockEntity != source && !blockEntity.isRemoved()) {
                    IItemHandler handler = blockEntity.getCapability(
                            ForgeCapabilities.ITEM_HANDLER, accessSide).resolve().orElse(null);
                    if (handler != null) {
                        leftover = insertHandler(handler, leftover);
                    }
                }
            }
        }

        if (!leftover.isEmpty()) {
            PositionImpl mouth = new PositionImpl(
                    origin.getX() + 0.5D + facing.getStepX() * 0.85D,
                    origin.getY() + 0.5D + facing.getStepY() * 0.85D,
                    origin.getZ() + 0.5D + facing.getStepZ() * 0.85D);
            while (!leftover.isEmpty()) {
                int amount = Math.min(leftover.getCount(), Math.max(1, leftover.getMaxStackSize()));
                ItemStack drop = leftover.split(amount);
                DefaultDispenseItemBehavior.spawnItem(level, drop, 6, facing, mouth);
            }
        }
    }

    private static ItemStack insertContainer(Container target, Direction side, ItemStack incoming) {
        WorldlyContainer sided = target instanceof WorldlyContainer worldly ? worldly : null;
        int[] accessible = sided == null ? null : sided.getSlotsForFace(side);
        int slots = accessible == null ? target.getContainerSize() : accessible.length;
        boolean changed = false;

        for (int index = 0; index < slots && !incoming.isEmpty(); index++) {
            int slot = accessible == null ? index : accessible[index];
            if (slot < 0 || slot >= target.getContainerSize()) {
                continue;
            }
            if (!target.canPlaceItem(slot, incoming)
                    || (sided != null && !sided.canPlaceItemThroughFace(slot, incoming, side))) {
                continue;
            }

            ItemStack existing = target.getItem(slot);
            if (!existing.isEmpty() && !ItemStack.isSameItemSameTags(existing, incoming)) {
                continue;
            }

            int limit = Math.min(target.getMaxStackSize(), incoming.getMaxStackSize());
            if (!existing.isEmpty()) {
                limit = Math.min(limit, existing.getMaxStackSize());
            }
            int space = limit - existing.getCount();
            if (space <= 0) {
                continue;
            }

            int amount = Math.min(space, incoming.getCount());
            ItemStack replacement = existing.isEmpty() ? incoming.copy() : existing.copy();
            replacement.setCount(existing.getCount() + amount);
            target.setItem(slot, replacement);
            incoming.shrink(amount);
            changed = true;
        }

        if (changed) {
            target.setChanged();
        }
        return incoming;
    }

    private static ItemStack insertHandler(IItemHandler handler, ItemStack incoming) {
        for (int slot = 0; slot < handler.getSlots() && !incoming.isEmpty(); slot++) {
            incoming = handler.insertItem(slot, incoming, false);
        }
        return incoming;
    }

    // TransientCraftingContainer requires a menu for change notifications, but this
    // private recipe grid has no player, network synchronization or backing inventory.
    private static final class GridMenu extends AbstractContainerMenu {
        private GridMenu() {
            super(null, -1);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return false;
        }
    }
}
