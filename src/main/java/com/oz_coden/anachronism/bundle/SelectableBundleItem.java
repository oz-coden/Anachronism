package com.oz_coden.anachronism.bundle;

import com.oz_coden.anachronism.ModAudio;

import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class SelectableBundleItem extends Item {
    private static final int CAPACITY = 64;
    private static final int BAR_COLOR = 0x607ED9;
    private static final int FULL_BAR_COLOR = 0xD98548;

    public SelectableBundleItem() {
        super(new Item.Properties().stacksTo(1));
    }

    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack bag, Slot slot,
                                           ClickAction action, Player player) {
        if (action != ClickAction.SECONDARY) {
            return false;
        }
        if (bag.getCount() != 1 || !slot.isActive()) {
            return true;
        }

        int before = BundleStore.weight(bag);
        ItemStack target = slot.getItem();
        boolean inserting = !target.isEmpty();
        if (target.isEmpty()) {
            if (BundleNetwork.authorizeExtraction(player, slot, bag, true)) {
                extractToSlot(bag, slot);
            }
        } else if (canStore(target) && slot.mayPickup(player)) {
            insertFromSlot(bag, slot, target, player);
        }
        int after = BundleStore.weight(bag);
        if (after != before || inserting) {
            ModAudio.play(player, after > before ? "item.bundle.insert"
                    : after < before ? "item.bundle.remove_one" : "item.bundle.insert_fail");
        }
        return true;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack bag, ItemStack carried,
                                            Slot slot, ClickAction action,
                                            Player player, SlotAccess access) {
        if (action != ClickAction.SECONDARY) {
            return false;
        }
        if (slot.container != player.getInventory() || bag.getCount() != 1 || !slot.isActive()
                || !slot.mayPickup(player) || !slot.mayPlace(bag)
                || !slot.allowModification(player)
                || !ItemStack.matches(slot.getItem(), bag)
                || !ItemStack.matches(access.get(), carried)) {
            return true;
        }

        // Prepare both changes without touching the live slot or cursor.
        ItemStack updatedBag = bag.copy();
        ItemStack updatedCursor;
        if (carried.isEmpty()) {
            if (slot.container != player.getInventory()
                    || !BundleNetwork.authorizeExtraction(player, slot, bag, false)) {
                return true;
            }
            ItemStack preview = BundleStore.extract(updatedBag, CAPACITY);
            if (preview.isEmpty()) {
                return true;
            }
            int limit = Math.min(CAPACITY, preview.getMaxStackSize());
            if (limit <= 0) {
                return true;
            }
            if (preview.getCount() > limit) {
                updatedBag = bag.copy();
                preview = BundleStore.extract(updatedBag, limit);
            }
            if (preview.isEmpty() || preview.getCount() > limit) {
                return true;
            }
            updatedCursor = preview;
        } else {
            if (!canStore(carried)) {
                ModAudio.play(player, "item.bundle.insert_fail");
                return true;
            }
            int accepted = BundleStore.insert(updatedBag, carried.copy());
            if (accepted <= 0 || accepted > carried.getCount()) {
                ModAudio.play(player, "item.bundle.insert_fail");
                return true;
            }
            updatedCursor = carried.copy();
            updatedCursor.shrink(accepted);
            if (updatedCursor.isEmpty()) {
                updatedCursor = ItemStack.EMPTY;
            }
        }

        if (!slot.mayPlace(updatedBag)
                || slot.getMaxStackSize(updatedBag) < 1) {
            return true;
        }

        // A rejected cursor write must leave the original bag untouched.
        ItemStack originalCursor = carried.copy();
        if (!access.set(updatedCursor)) {
            return true;
        }

        slot.set(updatedBag.copy());
        if (!ItemStack.matches(slot.getItem(), updatedBag)) {
            slot.set(bag);
            access.set(originalCursor);
        } else {
            ModAudio.play(player, originalCursor.isEmpty() ? "item.bundle.remove_one" : "item.bundle.insert");
        }
        return true;
    }

    private static void insertFromSlot(ItemStack bag, Slot slot,
                                       ItemStack source, Player player) {
        // Determine the removable amount before invoking any slot callbacks.
        int planned = BundleStore.insert(bag.copy(), source.copy());
        if (planned <= 0 || planned > source.getCount()) {
            return;
        }

        // safeTake enforces pickup permissions, partial-removal restrictions
        // and the slot's normal onTake behavior.
        ItemStack taken = slot.safeTake(planned, planned, player);
        if (taken.isEmpty()) {
            return;
        }

        // Use the actual returned stack, not the earlier slot snapshot.
        ItemStack changed = bag.copy();
        int accepted = canStore(taken)
                ? BundleStore.insert(changed, taken.copy()) : 0;
        if (accepted > 0 && accepted <= taken.getCount()) {
            bag.setTag(changed.getTag());
            taken.shrink(accepted);
        }

        // Preserve any remainder if a slot callback changed the offered item.
        if (!taken.isEmpty()) {
            ItemStack remainder = taken;
            if (slot.mayPlace(remainder)) {
                remainder = slot.safeInsert(remainder);
            }
            if (!remainder.isEmpty()) {
                player.getInventory().placeItemBackInInventory(remainder);
            }
        }
    }

    private static void extractToSlot(ItemStack bag, Slot slot) {
        // Extraction is provisional until the destination accepts items.
        ItemStack changed = bag.copy();
        ItemStack offered = BundleStore.extract(changed, CAPACITY);
        if (offered.isEmpty() || !slot.mayPlace(offered)) {
            return;
        }

        int limit = Math.min(offered.getMaxStackSize(), slot.getMaxStackSize(offered));
        if (limit <= 0) {
            return;
        }
        if (offered.getCount() > limit) {
            changed = bag.copy();
            offered = BundleStore.extract(changed, limit);
        }
        if (offered.isEmpty() || offered.getCount() > limit
                || !slot.mayPlace(offered)) {
            return;
        }

        // safeInsert may mutate its argument and may accept only a prefix.
        int offeredCount = offered.getCount();
        if (!slot.getItem().isEmpty()) return;
        slot.safeInsert(offered.copy());
        ItemStack stored = slot.getItem();
        if (!ItemStack.isSameItemSameTags(stored, offered)) return;
        int accepted = stored.getCount();
        if (accepted <= 0 || accepted > offeredCount) {
            return;
        }
        if (accepted == offeredCount) {
            bag.setTag(changed.getTag());
        } else {
            BundleStore.extract(bag, accepted);
        }
    }

    private static boolean canStore(ItemStack stack) {
        return !stack.isEmpty()
                && !BundleKit.isBundle(stack)
                && !(stack.getItem() instanceof BundleItem)
                && stack.getItem().canFitInsideContainerItems();
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return BundleStore.weight(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        int weight = Math.max(0, Math.min(CAPACITY, BundleStore.weight(stack)));
        return (weight * 13 + CAPACITY - 1) / CAPACITY;
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return BundleStore.weight(stack) >= CAPACITY ? FULL_BAR_COLOR : BAR_COLOR;
    }
}
