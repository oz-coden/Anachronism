package com.oz_coden.anachronism;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class BrickCatalog {
    private final DeferredRegister<Block> blocks = DeferredRegister.create(ForgeRegistries.BLOCKS, Anachronism.MOD_ID);
    private final DeferredRegister<Item> items = DeferredRegister.create(ForgeRegistries.ITEMS, Anachronism.MOD_ID);
    private final Set<String> paths = new HashSet<>();
    private boolean bound;
    void display(net.minecraft.world.item.CreativeModeTab.Output output) {
        items.getEntries().forEach(entry -> output.accept(entry.get()));
    }

    public synchronized RegistryObject<Block> add(String path, Supplier<Block> factory) {
        if (bound) {
            throw new IllegalStateException("Cannot register blocks after binding the catalog");
        }

        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(factory, "factory");

        if (!paths.add(path)) {
            throw new IllegalArgumentException("Duplicate block path: " + path);
        }

        RegistryObject<Block> block = blocks.register(path, factory);
        items.register(path, () -> new BlockItem(block.get(), new Item.Properties()));
        return block;
    }

    public synchronized void bind(IEventBus bus) {
        if (bound) {
            throw new IllegalStateException("Catalog is already bound");
        }

        Objects.requireNonNull(bus, "bus");
        bound = true;
        blocks.register(bus);
        items.register(bus);
    }
}
