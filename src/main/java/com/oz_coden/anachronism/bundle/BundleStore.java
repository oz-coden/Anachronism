package com.oz_coden.anachronism.bundle;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Server-side storage rules for selectable bundles. Queries are also safe for
 * client-side presentation. Callers must authorize inventory changes themselves.
 *
 * Invariants for every successfully committed state:
 * - Items is an ordered list of canonical 1.20.1 ItemStack compounds.
 * - Every entry is nonempty, eligible, and within its own stack limit.
 * - Total weight is at most 64; each unit costs ceil(64 / stack limit).
 * - Selection is zero for an empty bundle and otherwise indexes an entry.
 * - No stored stack or returned stack shares mutable NBT with the input bag.
 * - Mutations validate a detached candidate before replacing the bag's tag.
 */
public final class BundleStore {
    private static final int CAPACITY = 64;
    private static final int MAX_ENTRIES = 64;
    private static final int MAX_DEPTH = 16;
    private static final int MAX_NODES = 4096;
    private static final int MAX_BYTES = 65536;
    private static final int MAX_ID_LENGTH = 256;

    private static final String ITEMS_KEY = "Items";
    private static final String SELECTED_KEY = "Selected";
    private static final String ID_KEY = "id";
    private static final String COUNT_KEY = "Count";
    private static final String TAG_KEY = "tag";
    private static final String CAPS_KEY = "ForgeCaps";

    private BundleStore() {
    }

    private record State(List<ItemStack> entries, int weight, int selected) {
    }

    /** Returns detached stacks in their original storage order. */
    public static List<ItemStack> contents(ItemStack bag) {
        State state = read(bag);
        if (state == null) {
            return List.of();
        }
        // Decoding already used private copies of the serialized compounds.
        return List.copyOf(state.entries());
    }

    /** Invalid storage has an empty presentation but cannot be mutated. */
    public static int weight(ItemStack bag) {
        State state = read(bag);
        return state == null ? 0 : state.weight();
    }

    public static int selected(ItemStack bag) {
        State state = read(bag);
        return state == null ? 0 : state.selected();
    }

    /** Only single-step changes are accepted. No change returns false. */
    public static boolean cycle(ItemStack bag, int delta) {
        if (delta != 1 && delta != -1) {
            return false;
        }
        State state = read(bag);
        if (state == null || state.entries().size() < 2) {
            return false;
        }
        int next = Math.floorMod(state.selected() + delta, state.entries().size());
        return commit(bag, state.entries(), next, state.weight());
    }

    /**
     * Inserts as many units as fit. The caller, not this method, must consume
     * the returned count from the authoritative source inventory.
     */
    public static int insert(ItemStack bag, ItemStack source) {
        if (source == null || source == bag || source.isEmpty()) {
            return 0;
        }
        State state = read(bag);
        if (state == null || state.weight() >= CAPACITY) {
            return 0;
        }

        try {
            if (!eligibleItem(source.getItem()) || !bounded(source.getTag())) {
                return 0;
            }

            // Do not query inventory capabilities or change counts on the caller's stack.
            ItemStack example = source.copy();
            example.setCount(1);
            if (!eligibleStack(example)) {
                return 0;
            }
            int limit = example.getMaxStackSize();
            if (limit <= 0) {
                return 0;
            }
            int unit = unitWeight(limit);
            int amount = Math.min(source.getCount(), (CAPACITY - state.weight()) / unit);
            if (amount <= 0) {
                return 0;
            }

            // Check the source's serialized representation before duplicating it.
            CompoundTag identity = save(example);
            if (!bounded(identity) || decodeEntry(identity) == null) {
                return 0;
            }
            identity.remove(COUNT_KEY);

            List<ItemStack> entries = state.entries();
            int remaining = amount;

            // Fill compatible partial stacks first, in NBT order. This preserves
            // both the existing selection and the order of unrelated entries.
            for (ItemStack target : entries) {
                if (remaining == 0) {
                    break;
                }
                int targetLimit = target.getMaxStackSize();
                if (targetLimit != limit || target.getCount() >= targetLimit
                        || !sameIdentity(target, example, identity)) {
                    continue;
                }
                int move = Math.min(remaining, targetLimit - target.getCount());
                target.grow(move);
                remaining -= move;
            }

            // An oversized source can require multiple legal stored stacks.
            while (remaining > 0) {
                if (entries.size() >= MAX_ENTRIES) {
                    return 0;
                }
                int move = Math.min(remaining, limit);
                ItemStack part = example.copy();
                part.setCount(move);
                entries.add(part);
                remaining -= move;
            }

            int expectedWeight = state.weight() + amount * unit;
            return commit(bag, entries, state.selected(), expectedWeight) ? amount : 0;
        } catch (RuntimeException invalid) {
            return 0;
        }
    }

    /**
     * Removes units from the selected entry only. On complete removal, the
     * following entry takes its index; removing the last selects its predecessor.
     */
    public static ItemStack extract(ItemStack bag, int max) {
        if (max <= 0) {
            return ItemStack.EMPTY;
        }
        State state = read(bag);
        if (state == null || state.entries().isEmpty()) {
            return ItemStack.EMPTY;
        }

        try {
            List<ItemStack> entries = state.entries();
            int index = state.selected();
            ItemStack target = entries.get(index);
            int amount = Math.min(max, target.getCount());
            int expectedWeight = state.weight() - amount * unitWeight(target.getMaxStackSize());
            ItemStack result = target.copy();
            result.setCount(amount);
            if (!eligibleStack(result) || amount > result.getMaxStackSize()) {
                return ItemStack.EMPTY;
            }

            if (amount == target.getCount()) {
                entries.remove(index);
                index = entries.isEmpty() ? 0 : Math.min(index, entries.size() - 1);
            } else {
                target.shrink(amount);
            }

            return commit(bag, entries, index, expectedWeight) ? result : ItemStack.EMPTY;
        } catch (RuntimeException invalid) {
            return ItemStack.EMPTY;
        }
    }

    private static int unitWeight(int limit) {
        // Equivalent to (64 + limit - 1) / limit without addition overflow.
        return 1 + (CAPACITY - 1) / limit;
    }

    private static boolean eligibleItem(Item item) {
        return item != Items.AIR
                && !(item instanceof BundleItem)
                && !(item instanceof SelectableBundleItem)
                && item.canFitInsideContainerItems();
    }

    private static boolean eligibleStack(ItemStack stack) {
        if (stack.isEmpty() || !eligibleItem(stack.getItem()) || BundleKit.isBundle(stack)) {
            return false;
        }
        CompoundTag tag = stack.getTag();
        if (!bounded(tag)) {
            return false;
        }
        if (tag != null && tag.contains("BlockEntityTag")) {
            if (!tag.contains("BlockEntityTag", Tag.TAG_COMPOUND)) {
                return false;
            }
            CompoundTag blockEntity = tag.getCompound("BlockEntityTag");
            if (blockEntity.contains(ITEMS_KEY) || blockEntity.contains("LootTable")) {
                return false;
            }
        }
        // Also exclude portable inventories exposed through Forge capabilities.
        return !stack.getCapability(ForgeCapabilities.ITEM_HANDLER).isPresent();
    }

    private static boolean sameIdentity(ItemStack target, ItemStack example,
                                        CompoundTag expectedIdentity) {
        if (!ItemStack.isSameItemSameTags(target, example)
                || !Objects.equals(target.getTag(), example.getTag())) {
            return false;
        }
        // Require exact persisted capability data as well as normal stack tags.
        CompoundTag actual = save(target);
        if (!bounded(actual)) {
            return false;
        }
        actual.remove(COUNT_KEY);
        return expectedIdentity.equals(actual);
    }

    private static CompoundTag save(ItemStack stack) {
        return stack.save(new CompoundTag());
    }

    /** A null state means invalid input, not an empty usable bundle. */
    private static State read(ItemStack bag) {
        try {
            if (bag == null || bag.isEmpty() || bag.getCount() != 1
                    || !BundleKit.isBundle(bag)
                    || !(bag.getItem() instanceof SelectableBundleItem)) {
                return null;
            }
            return decode(bag.getTag());
        } catch (RuntimeException invalid) {
            return null;
        }
    }

    private static State decode(CompoundTag root) {
        if (root == null) {
            return new State(new ArrayList<>(), 0, 0);
        }
        if (!bounded(root.get(ITEMS_KEY))) {
            return null;
        }

        ListTag serialized = new ListTag();
        if (root.contains(ITEMS_KEY)) {
            // getList alone would silently turn a wrong element type into an
            // empty list, allowing malformed contents to be overwritten.
            if (!(root.get(ITEMS_KEY) instanceof ListTag list)
                    || list.size() > MAX_ENTRIES
                    || (!list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND)) {
                return null;
            }
            serialized = list;
        }

        int index = 0;
        if (root.contains(SELECTED_KEY)) {
            if (!root.contains(SELECTED_KEY, Tag.TAG_INT)) {
                return null;
            }
            index = root.getInt(SELECTED_KEY);
        }
        if (index < 0 || (serialized.isEmpty() ? index != 0 : index >= serialized.size())) {
            return null;
        }

        List<ItemStack> entries = new ArrayList<>(serialized.size());
        int total = 0;
        for (int i = 0; i < serialized.size(); i++) {
            if (!(serialized.get(i) instanceof CompoundTag entry)) {
                return null;
            }
            ItemStack stack = decodeEntry(entry);
            if (stack == null) {
                return null;
            }
            int limit = stack.getMaxStackSize();
            if (limit <= 0 || stack.getCount() > limit) {
                return null;
            }
            int cost = unitWeight(limit) * stack.getCount();
            if (cost > CAPACITY - total) {
                return null;
            }
            total += cost;
            entries.add(stack);
        }
        return new State(entries, total, index);
    }

    /** Input must have passed the structural budget before this method runs. */
    private static ItemStack decodeEntry(CompoundTag entry) {
        if (!entry.contains(ID_KEY, Tag.TAG_STRING)
                || !entry.contains(COUNT_KEY, Tag.TAG_BYTE)
                || (entry.contains(TAG_KEY) && !entry.contains(TAG_KEY, Tag.TAG_COMPOUND))
                || (entry.contains(CAPS_KEY) && !entry.contains(CAPS_KEY, Tag.TAG_COMPOUND))) {
            return null;
        }
        int count = entry.getByte(COUNT_KEY);
        if (count < 1 || count > CAPACITY) {
            return null;
        }
        String name = entry.getString(ID_KEY);
        if (name.isEmpty() || name.length() > MAX_ID_LENGTH) {
            return null;
        }
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id == null || !name.equals(id.toString()) || !ForgeRegistries.ITEMS.containsKey(id)) {
            return null;
        }
        Item item = ForgeRegistries.ITEMS.getValue(id);
        if (item == null || !eligibleItem(item)) {
            return null;
        }

        // ItemStack.of may normalize NBT. Never deserialize against the bag's
        // actual compound, and reject lossy or noncanonical representations.
        ItemStack stack = ItemStack.of(entry.copy());
        if (stack.getItem() != item || stack.getCount() != count || !eligibleStack(stack)) {
            return null;
        }
        int limit = stack.getMaxStackSize();
        if (limit <= 0 || count > limit) {
            return null;
        }
        CompoundTag canonical = save(stack);
        return bounded(canonical) && entry.equals(canonical) ? stack : null;
    }

    private static boolean commit(ItemStack bag, List<ItemStack> entries,
                                  int index, int expectedWeight) {
        try {
            if (entries.size() > MAX_ENTRIES || expectedWeight < 0 || expectedWeight > CAPACITY
                    || index < 0 || (entries.isEmpty() ? index != 0 : index >= entries.size())) {
                return false;
            }
            CompoundTag original = bag.getTag();
            if (original != null && !bounded(original.get(ITEMS_KEY))) {
                return false;
            }
            CompoundTag candidate = original == null ? new CompoundTag() : original.copy();
            ListTag serialized = new ListTag();
            Budget outputBudget = new Budget();
            for (ItemStack stack : entries) {
                if (stack.isEmpty() || stack.getCount() > CAPACITY || !eligibleStack(stack)) {
                    return false;
                }
                CompoundTag entry = save(stack);
                if (!outputBudget.accept(entry, 1)) {
                    return false;
                }
                serialized.add(entry);
            }

            if (serialized.isEmpty()) {
                candidate.remove(ITEMS_KEY);
            } else {
                candidate.put(ITEMS_KEY, serialized);
            }
            if (index == 0) {
                candidate.remove(SELECTED_KEY);
            } else {
                candidate.putInt(SELECTED_KEY, index);
            }

            // Re-evaluate stack limits and eligibility after all count changes.
            // This also verifies that serialized counts round-trip without loss.
            State verified = decode(candidate);
            if (verified == null || verified.weight() != expectedWeight
                    || verified.selected() != index || verified.entries().size() != entries.size()) {
                return false;
            }
            for (int i = 0; i < entries.size(); i++) {
                ItemStack before = entries.get(i);
                ItemStack after = verified.entries().get(i);
                if (before.getCount() != after.getCount()
                        || !ItemStack.isSameItemSameTags(before, after)) {
                    return false;
                }
            }

            // The only write to the supplied bag occurs after full validation.
            bag.setTag(candidate.isEmpty() ? null : candidate);
            return true;
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    private static boolean bounded(Tag tag) {
        return tag == null || new Budget().accept(tag, 0);
    }

    /**
     * Conservative structural budget for already-decoded NBT. Check before
     * recursive copying, equality comparisons, or ItemStack deserialization.
     * String costs use an upper bound of three modified-UTF bytes per char.
     */
    private static final class Budget {
        private int nodes = MAX_NODES;
        private int bytes = MAX_BYTES;

        private boolean spend(long amount) {
            if (amount < 0 || amount > bytes) {
                return false;
            }
            bytes -= (int) amount;
            return true;
        }

        private boolean accept(Tag value, int depth) {
            if (value == null || depth > MAX_DEPTH || --nodes < 0 || !spend(8)) {
                return false;
            }
            if (value instanceof CompoundTag compound) {
                if (compound.getAllKeys().size() > nodes) {
                    return false;
                }
                for (String key : compound.getAllKeys()) {
                    if (key == null || !spend(3L * key.length() + 3)
                            || !accept(compound.get(key), depth + 1)) {
                        return false;
                    }
                }
                return true;
            }
            if (value instanceof ListTag list) {
                if (list.size() > nodes) {
                    return false;
                }
                for (int i = 0; i < list.size(); i++) {
                    Tag child = list.get(i);
                    if (child == null || child.getId() != list.getElementType()
                            || !accept(child, depth + 1)) {
                        return false;
                    }
                }
                return true;
            }
            if (value instanceof ByteArrayTag array) {
                return spend(array.size());
            }
            if (value instanceof IntArrayTag array) {
                return spend(4L * array.size());
            }
            if (value instanceof LongArrayTag array) {
                return spend(8L * array.size());
            }
            return switch (value.getId()) {
                case Tag.TAG_BYTE, Tag.TAG_SHORT, Tag.TAG_INT, Tag.TAG_LONG,
                        Tag.TAG_FLOAT, Tag.TAG_DOUBLE -> true;
                case Tag.TAG_STRING -> spend(3L * value.getAsString().length() + 2);
                default -> false;
            };
        }
    }
}
