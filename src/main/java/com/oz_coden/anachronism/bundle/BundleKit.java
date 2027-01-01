package com.oz_coden.anachronism.bundle;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class BundleKit {
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, "anachronism");
    private static final List<RegistryObject<SelectableBundleItem>> BUNDLES =
            new ArrayList<>(17);
    private static boolean registered;

    static {
        BUNDLES.add(ITEMS.register("bundle", SelectableBundleItem::new));
        for (DyeColor color : DyeColor.values()) {
            BUNDLES.add(ITEMS.register(color.getName() + "_bundle", SelectableBundleItem::new));
        }
    }

    private BundleKit() {
    }

    public static synchronized void register(IEventBus bus) {
        Objects.requireNonNull(bus, "bus");
        if (registered) {
            return;
        }
        ITEMS.register(bus);
        BundleNetwork.register();
        BundleDyes.register(bus);
        registered = true;
    }

    public static void display(CreativeModeTab.Output output) {
        for (RegistryObject<SelectableBundleItem> bundle : BUNDLES) {
            output.accept(bundle.get());
        }
    }

    static SelectableBundleItem dyed(DyeColor color) {
        return BUNDLES.get(1 + color.ordinal()).get();
    }

    public static boolean isBundle(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof SelectableBundleItem;
    }
}
