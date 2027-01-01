package com.oz_coden.anachronism.bundle;

import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

public final class BundleDyeRecipe extends CustomRecipe {
    public BundleDyeRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    private record Ingredients(ItemStack bag, DyeColor color) {
    }

    private static Ingredients find(CraftingContainer container) {
        ItemStack bag = ItemStack.EMPTY;
        DyeColor color = null;
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (BundleKit.isBundle(stack)) {
                if (!bag.isEmpty() || stack.getCount() != 1) {
                    return null;
                }
                bag = stack;
            } else if (stack.getItem() instanceof DyeItem dye) {
                if (color != null) {
                    return null;
                }
                color = dye.getDyeColor();
            } else {
                return null;
            }
        }
        return bag.isEmpty() || color == null ? null : new Ingredients(bag, color);
    }

    @Override
    public boolean matches(CraftingContainer container, Level level) {
        return find(container) != null;
    }

    @Override
    public ItemStack assemble(CraftingContainer container, RegistryAccess registries) {
        Ingredients ingredients = find(container);
        if (ingredients == null) {
            return ItemStack.EMPTY;
        }
        SelectableBundleItem target = BundleKit.dyed(ingredients.color());
        CompoundTag serialized = ingredients.bag().save(new CompoundTag());
        serialized.putString("id", BuiltInRegistries.ITEM.getKey(target).toString());
        serialized.putByte("Count", (byte) 1);
        ItemStack result = ItemStack.of(serialized);
        if (!result.is(target) || result.getCount() != 1) {
            return ItemStack.EMPTY;
        }
        return result;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer container) {
        return NonNullList.withSize(container.getContainerSize(), ItemStack.EMPTY);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width > 0 && height > 0 && (width > 1 || height > 1);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return BundleDyes.SERIALIZER.get();
    }
}
