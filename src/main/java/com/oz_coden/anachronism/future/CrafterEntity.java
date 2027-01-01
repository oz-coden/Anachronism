package com.oz_coden.anachronism.future;

import java.util.function.IntPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;

public final class CrafterEntity extends BlockEntity implements WorldlyContainer, MenuProvider {
    private static final int SLOT_COUNT = 9;
    private static final int ALL_SLOTS_MASK = (1 << SLOT_COUNT) - 1;
    private static final String DISABLED_KEY = "DisabledSlots";
    private static final int[] SLOTS = {0, 1, 2, 3, 4, 5, 6, 7, 8};

    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
    private int disabledMask;
    private AutomationHandler automation = new AutomationHandler();
    private LazyOptional<IItemHandler> itemCapability = LazyOptional.of(() -> automation);

    public CrafterEntity(BlockPos pos, BlockState state) {
        super(CrafterKit.ENTITY.get(), pos, state);
    }

    private static boolean validSlot(int slot) {
        return slot >= 0 && slot < SLOT_COUNT;
    }

    private boolean activeOnServer() {
        return level instanceof ServerLevel && !isRemoved();
    }

    public boolean disabled(int slot) {
        return validSlot(slot) && (disabledMask & (1 << slot)) != 0;
    }

    public void toggle(int slot) {
        if (!activeOnServer() || !validSlot(slot) || !items.get(slot).isEmpty()) {
            return;
        }

        disabledMask ^= 1 << slot;
        setChanged();
    }

    public int signal() {
        int strength = 0;
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            if (disabled(slot) || !items.get(slot).isEmpty()) {
                strength++;
            }
        }
        return strength;
    }

    public void craft(ServerLevel serverLevel) {
        if (serverLevel == level && !isRemoved()
                && serverLevel.getBlockEntity(worldPosition) == this) {
            CraftLogic.run(serverLevel, this);
        }
    }

    @Override
    public int getContainerSize() {
        return SLOT_COUNT;
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        return validSlot(slot) ? items.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (!validSlot(slot) || amount <= 0) {
            return ItemStack.EMPTY;
        }

        ItemStack removed = ContainerHelper.removeItem(items, slot, amount);
        if (!removed.isEmpty()) {
            setChanged();
        }
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return validSlot(slot) ? ContainerHelper.takeItem(items, slot) : ItemStack.EMPTY;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (!validSlot(slot) || (disabled(slot) && !stack.isEmpty())) {
            return;
        }

        if (!stack.isEmpty()) {
            int limit = Math.min(getMaxStackSize(), stack.getMaxStackSize());
            if (stack.getCount() > limit) {
                stack = stack.copy();
                stack.setCount(limit);
            }
        }

        items.set(slot, stack);
        setChanged();
    }

    @Override
    public void clearContent() {
        if (!isEmpty()) {
            items.clear();
            setChanged();
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return level != null && !isRemoved()
                && level.getBlockEntity(worldPosition) == this
                && player.distanceToSqr(worldPosition.getX() + 0.5D,
                        worldPosition.getY() + 0.5D,
                        worldPosition.getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public CrafterMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new CrafterMenu(containerId, inventory, this);
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        return SLOTS.clone();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return canPlaceBalanced(this, this::disabled, slot, stack);
    }

    static boolean canPlaceBalanced(Container container, IntPredicate disabled,
            int slot, ItemStack stack) {
        if (!validSlot(slot) || disabled.test(slot) || stack.isEmpty()) {
            return false;
        }

        ItemStack target = container.getItem(slot);
        if (target.isEmpty()) {
            return true;
        }

        if (!ItemStack.isSameItemSameTags(target, stack)
                || target.getCount() >= Math.min(container.getMaxStackSize(), target.getMaxStackSize())) {
            return false;
        }

        for (int other = 0; other < SLOT_COUNT; other++) {
            if (other == slot || disabled.test(other)) {
                continue;
            }

            ItemStack candidate = container.getItem(other);
            if (candidate.isEmpty()) {
                return false;
            }
            if (ItemStack.isSameItemSameTags(candidate, stack)
                    && candidate.getCount() < target.getCount()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
        return canPlaceItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return validSlot(slot) && !disabled(slot) && !stack.isEmpty();
    }

    @Override
    public void setChanged() {
        if (activeOnServer()) {
            // BlockEntity also notifies neighboring comparator outputs in 1.20.1.
            super.setChanged();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ContainerHelper.saveAllItems(tag, items);
        tag.putInt(DISABLED_KEY, disabledMask & ALL_SLOTS_MASK);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        items.clear();
        ContainerHelper.loadAllItems(tag, items);
        disabledMask = tag.getInt(DISABLED_KEY) & ALL_SLOTS_MASK;

        // Preserve stored items if older or inconsistent data disables an occupied slot.
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            if (!items.get(slot).isEmpty()) {
                disabledMask &= ~(1 << slot);
            }
        }
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
        if (capability == ForgeCapabilities.ITEM_HANDLER) {
            return isRemoved() ? LazyOptional.empty() : itemCapability.cast();
        }
        return super.getCapability(capability, side);
    }

    @Override
    public void invalidateCaps() {
        automation.invalidate();
        itemCapability.invalidate();
        super.invalidateCaps();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        automation.invalidate();
        itemCapability.invalidate();
        automation = new AutomationHandler();
        itemCapability = LazyOptional.of(() -> automation);
    }

    private final class AutomationHandler implements IItemHandler {
        private boolean valid = true;

        private void invalidate() {
            valid = false;
        }

        private boolean accessible() {
            return valid && !CrafterEntity.this.isRemoved();
        }

        @Override
        public int getSlots() {
            return SLOT_COUNT;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            if (!accessible() || !validSlot(slot)) {
                return ItemStack.EMPTY;
            }
            return items.get(slot).copy();
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!accessible() || !activeOnServer() || !canPlaceItem(slot, stack)) {
                return stack;
            }

            // Accept one unit per call so bulk insertion cannot skip balancing.
            ItemStack remainder = stack.copy();
            remainder.shrink(1);

            if (!simulate) {
                ItemStack current = items.get(slot);
                ItemStack updated;
                if (current.isEmpty()) {
                    updated = stack.copy();
                    updated.setCount(1);
                } else {
                    updated = current.copy();
                    updated.grow(1);
                }
                CrafterEntity.this.setItem(slot, updated);
            }

            return remainder.isEmpty() ? ItemStack.EMPTY : remainder;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (!accessible() || !activeOnServer() || !validSlot(slot)
                    || disabled(slot) || amount <= 0) {
                return ItemStack.EMPTY;
            }

            ItemStack current = items.get(slot);
            if (current.isEmpty()) {
                return ItemStack.EMPTY;
            }

            int count = Math.min(amount, Math.min(current.getCount(), current.getMaxStackSize()));
            if (simulate) {
                ItemStack result = current.copy();
                result.setCount(count);
                return result;
            }
            return CrafterEntity.this.removeItem(slot, count);
        }

        @Override
        public int getSlotLimit(int slot) {
            return accessible() && validSlot(slot) && !disabled(slot)
                    ? CrafterEntity.this.getMaxStackSize() : 0;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return accessible() && validSlot(slot) && !disabled(slot) && !stack.isEmpty();
        }
    }
}
