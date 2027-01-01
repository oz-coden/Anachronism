package com.oz_coden.anachronism.bundle;

import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class BundleDyes {
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(
            ForgeRegistries.RECIPE_SERIALIZERS, "anachronism");

    static final RegistryObject<SimpleCraftingRecipeSerializer<BundleDyeRecipe>> SERIALIZER =
            SERIALIZERS.register("bundle_dye", () -> new SimpleCraftingRecipeSerializer<>(BundleDyeRecipe::new));

    private BundleDyes() {
    }

    public static void register(IEventBus bus) {
        SERIALIZERS.register(bus);
    }
}
