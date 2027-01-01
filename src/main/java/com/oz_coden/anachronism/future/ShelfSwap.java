package com.oz_coden.anachronism.future;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

public final class ShelfSwap {
    private static final int SHELF_SIZE = 3;
    private static final int MAX_SHELVES = 3;

    private ShelfSwap() {
    }

    public static boolean use(ServerPlayer player, ShelfEntity shelf, int slot) {
        if (player == null || shelf == null || slot < 0 || slot >= SHELF_SIZE) {
            return false;
        }
        if (!(shelf.getLevel() instanceof ServerLevel level)
                || player.serverLevel() != level
                || !level.getServer().isSameThread()
                || !player.isAlive()
                || player.isSpectator()
                || shelf.isRemoved()) {
            return false;
        }

        BlockPos origin = shelf.getBlockPos();
        LevelChunk chunk = loadedChunk(level, origin);
        if (chunk == null || chunk.getBlockEntity(origin, LevelChunk.EntityCreationType.CHECK) != shelf) {
            return false;
        }

        BlockState state = chunk.getBlockState(origin);
        if (!(state.getBlock() instanceof ShelfBlock)
                || shelf.getContainerSize() != SHELF_SIZE
                || !shelf.stillValid(player)) {
            return false;
        }

        Inventory inventory = player.getInventory();
        if (!state.getValue(ShelfBlock.POWERED)) {
            int selected = inventory.selected;
            if (selected < 0 || selected >= 9) {
                return false;
            }
            return exchange(player, new ShelfEntity[] { shelf }, 1, slot, selected, 1);
        }

        Direction facing = state.getValue(ShelfBlock.FACING);
        Direction right = facing.getCounterClockWise();
        Direction left = right.getOpposite();
        ShelfEntity[] group = new ShelfEntity[MAX_SHELVES];
        ShelfEntity immediateLeft = poweredShelf(level, origin.relative(left), facing);
        ShelfEntity immediateRight = poweredShelf(level, origin.relative(right), facing);
        int count;

        // Prefer a centered three-shelf window, then extend toward the available side.
        if (immediateLeft != null && immediateRight != null) {
            group[0] = immediateLeft;
            group[1] = shelf;
            group[2] = immediateRight;
            count = 3;
        } else if (immediateLeft != null) {
            ShelfEntity farLeft = poweredShelf(level, origin.relative(left, 2), facing);
            if (farLeft != null) {
                group[0] = farLeft;
                group[1] = immediateLeft;
                group[2] = shelf;
                count = 3;
            } else {
                group[0] = immediateLeft;
                group[1] = shelf;
                count = 2;
            }
        } else if (immediateRight != null) {
            group[0] = shelf;
            group[1] = immediateRight;
            ShelfEntity farRight = poweredShelf(level, origin.relative(right, 2), facing);
            if (farRight != null) {
                group[2] = farRight;
                count = 3;
            } else {
                count = 2;
            }
        } else {
            group[0] = shelf;
            count = 1;
        }

        return exchange(player, group, count, 0, 0, count * SHELF_SIZE);
    }

    private static LevelChunk loadedChunk(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static ShelfEntity poweredShelf(ServerLevel level, BlockPos pos, Direction facing) {
        LevelChunk chunk = loadedChunk(level, pos);
        if (chunk == null) {
            return null;
        }
        BlockState state = chunk.getBlockState(pos);
        if (!(state.getBlock() instanceof ShelfBlock)
                || !state.getValue(ShelfBlock.POWERED)
                || state.getValue(ShelfBlock.FACING) != facing) {
            return null;
        }
        BlockEntity entity = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
        if (entity instanceof ShelfEntity shelf
                && !shelf.isRemoved()
                && shelf.getLevel() == level
                && shelf.getBlockPos().equals(pos)
                && shelf.getContainerSize() == SHELF_SIZE) {
            return shelf;
        }
        return null;
    }

    private static boolean exchange(ServerPlayer player, ShelfEntity[] shelves, int shelfCount,
                                    int firstShelfSlot, int firstHotbarSlot, int length) {
        Inventory inventory = player.getInventory();
        ItemStack[] fromShelves = new ItemStack[length];
        ItemStack[] fromHotbar = new ItemStack[length];

        // Validate every destination before modifying either inventory.
        for (int i = 0; i < length; i++) {
            int index = firstShelfSlot + i;
            ShelfEntity shelf = shelves[index / SHELF_SIZE];
            int shelfSlot = index % SHELF_SIZE;
            int hotbarSlot = firstHotbarSlot + i;
            ItemStack stored = shelf.getItem(shelfSlot);
            ItemStack carried = inventory.getItem(hotbarSlot);

            if (!carried.isEmpty() && (!shelf.canPlaceItem(shelfSlot, carried)
                    || carried.getCount() > shelf.getMaxStackSize()
                    || carried.getCount() > carried.getMaxStackSize())) {
                return false;
            }
            if (!stored.isEmpty() && (!inventory.canPlaceItem(hotbarSlot, stored)
                    || stored.getCount() > inventory.getMaxStackSize()
                    || stored.getCount() > stored.getMaxStackSize())) {
                return false;
            }
        }

        // Detach all original stacks before inserting any of them elsewhere.
        // No stack copies, merging, dropping or partial-stack transfers are used.
        for (int i = 0; i < length; i++) {
            int index = firstShelfSlot + i;
            ShelfEntity shelf = shelves[index / SHELF_SIZE];
            fromShelves[i] = shelf.removeItemNoUpdate(index % SHELF_SIZE);
            fromHotbar[i] = inventory.removeItemNoUpdate(firstHotbarSlot + i);
        }

        for (int i = 0; i < length; i++) {
            int index = firstShelfSlot + i;
            ShelfEntity shelf = shelves[index / SHELF_SIZE];
            shelf.setItem(index % SHELF_SIZE, fromHotbar[i]);
            inventory.setItem(firstHotbarSlot + i, fromShelves[i]);
        }

        inventory.setChanged();
        for (int i = 0; i < shelfCount; i++) {
            shelves[i].sync();
        }
        player.inventoryMenu.broadcastChanges();
        if (player.containerMenu != player.inventoryMenu) {
            player.containerMenu.broadcastChanges();
        }
        return true;
    }
}
