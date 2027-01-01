package com.oz_coden.anachronism.future;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class CrafterMenu extends AbstractContainerMenu {
    static final int GRID_SIZE = 9;
    static final int GRID_X = 62;
    static final int GRID_Y = 18;
    static final int INVENTORY_X = 8;
    static final int INVENTORY_Y = 84;
    static final int HOTBAR_Y = 142;
    static final int SLOT_SPACING = 18;

    private static final int INVENTORY_START = GRID_SIZE;
    private static final int HOTBAR_START = INVENTORY_START + 27;
    private static final int SLOT_COUNT = HOTBAR_START + 9;
    private static final int DISABLED_MASK = (1 << GRID_SIZE) - 1;

    private final Container container;
    private final CrafterEntity entity;
    private int clientDisabledMask;

    public CrafterMenu(int containerId, Inventory inventory, CrafterEntity entity) {
        this(containerId, inventory, entity, entity);
    }

    public CrafterMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainer(GRID_SIZE), null);
    }

    private CrafterMenu(int containerId, Inventory inventory, Container container, CrafterEntity entity) {
        super(CrafterKit.MENU.get(), containerId);
        checkContainerSize(container, GRID_SIZE);
        this.container = container;
        this.entity = entity;
        container.startOpen(inventory.player);

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                int index = row * 3 + column;
                addSlot(new CrafterSlot(container, index,
                        GRID_X + column * SLOT_SPACING,
                        GRID_Y + row * SLOT_SPACING));
            }
        }

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9,
                        INVENTORY_X + column * SLOT_SPACING,
                        INVENTORY_Y + row * SLOT_SPACING));
            }
        }

        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column,
                    INVENTORY_X + column * SLOT_SPACING, HOTBAR_Y));
        }

        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                if (CrafterMenu.this.entity == null) {
                    return clientDisabledMask;
                }

                int mask = 0;
                for (int i = 0; i < GRID_SIZE; i++) {
                    if (CrafterMenu.this.entity.disabled(i)) {
                        mask |= 1 << i;
                    }
                }
                return mask;
            }

            @Override
            public void set(int value) {
                if (CrafterMenu.this.entity == null) {
                    clientDisabledMask = value & DISABLED_MASK;
                }
            }
        });
    }

    public boolean disabled(int index) {
        if (index < 0 || index >= GRID_SIZE) {
            return false;
        }
        return entity != null
                ? entity.disabled(index)
                : (clientDisabledMask & (1 << index)) != 0;
    }

    @Override
    public boolean stillValid(Player player) {
        if (entity == null) {
            return player.level().isClientSide;
        }

        return !entity.isRemoved()
                && entity.getLevel() == player.level()
                && player.level().getBlockEntity(entity.getBlockPos()) == entity
                && player.distanceToSqr(
                        entity.getBlockPos().getX() + 0.5D,
                        entity.getBlockPos().getY() + 0.5D,
                        entity.getBlockPos().getZ() + 0.5D) <= 64.0D
                && entity.stillValid(player);
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (entity == null || player.level().isClientSide
                || player.containerMenu != this || player.isSpectator()
                || buttonId < 0 || buttonId >= GRID_SIZE
                || !stillValid(player) || !getCarried().isEmpty()
                || !container.getItem(buttonId).isEmpty()) {
            return false;
        }

        entity.toggle(buttonId);
        entity.setChanged();
        broadcastChanges();
        return true;
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return (!(slot instanceof CrafterSlot crafterSlot)
                || !disabled(crafterSlot.gridIndex)) && super.canDragTo(slot);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= SLOT_COUNT || !stillValid(player)) {
            return ItemStack.EMPTY;
        }

        Slot source = slots.get(index);
        if (!source.hasItem() || !source.mayPickup(player)) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = source.getItem();
        ItemStack original = stack.copy();

        if (index < GRID_SIZE) {
            if (!moveItemStackTo(stack, INVENTORY_START, SLOT_COUNT, true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveIntoCrafter(stack)) {
            if (index < HOTBAR_START) {
                if (!moveItemStackTo(stack, HOTBAR_START, SLOT_COUNT, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stack, INVENTORY_START, HOTBAR_START, false)) {
                return ItemStack.EMPTY;
            }
        }

        if (stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) {
            source.set(ItemStack.EMPTY);
        } else {
            source.setChanged();
        }
        source.onTake(player, stack);
        return original;
    }

    private boolean moveIntoCrafter(ItemStack stack) {
        int initialCount = stack.getCount();

        // Check placement rules for both merging and filling empty slots.
        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int i = 0; i < GRID_SIZE && !stack.isEmpty(); i++) {
                Slot target = slots.get(i);
                if (disabled(i) || !target.mayPlace(stack)) {
                    continue;
                }

                ItemStack existing = target.getItem();
                if (pass == 0) {
                    if (existing.isEmpty() || !ItemStack.isSameItemSameTags(existing, stack)) {
                        continue;
                    }

                    int limit = Math.min(target.getMaxStackSize(stack), stack.getMaxStackSize());
                    int amount = Math.min(stack.getCount(), limit - existing.getCount());
                    if (amount > 0) {
                        existing.grow(amount);
                        stack.shrink(amount);
                        target.setChanged();
                    }
                } else if (existing.isEmpty()) {
                    int amount = Math.min(stack.getCount(),
                            Math.min(target.getMaxStackSize(stack), stack.getMaxStackSize()));
                    if (amount > 0) {
                        target.set(stack.split(amount));
                    }
                }
            }
        }

        return stack.getCount() != initialCount;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
    }

    private final class CrafterSlot extends Slot {
        private final int gridIndex;

        private CrafterSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
            this.gridIndex = index;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return !disabled(gridIndex) && container.canPlaceItem(gridIndex, stack);
        }

        @Override
        public boolean mayPickup(Player player) {
            return !disabled(gridIndex) && super.mayPickup(player);
        }
    }
}
