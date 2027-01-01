package com.oz_coden.anachronism.future;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ShelfKit {
    private static final String MOD_ID = "anachronism";

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MOD_ID);

    private static final List<RegistryObject<ShelfBlock>> SHELVES = new ArrayList<>();
    private static final List<RegistryObject<BlockItem>> SHELF_ITEMS = new ArrayList<>();

    static {
        for (String wood : List.of(
                "oak", "spruce", "birch", "jungle", "acacia", "dark_oak",
                "mangrove", "cherry", "bamboo", "crimson", "warped")) {
            String id = wood + "_shelf";
            RegistryObject<ShelfBlock> block = BLOCKS.register(id, ShelfBlock::new);
            RegistryObject<BlockItem> item = ITEMS.register(id,
                    () -> new BlockItem(block.get(), new Item.Properties()));
            SHELVES.add(block);
            SHELF_ITEMS.add(item);
        }
    }

    public static final RegistryObject<BlockEntityType<ShelfEntity>> ENTITY =
            BLOCK_ENTITIES.register("shelf", () -> BlockEntityType.Builder.of(
                    ShelfEntity::new,
                    SHELVES.stream().map(RegistryObject::get).toArray(Block[]::new)
            ).build(null));

    private ShelfKit() {
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
    }

    public static void display(CreativeModeTab.Output output) {
        for (RegistryObject<BlockItem> item : SHELF_ITEMS) {
            output.accept(item.get());
        }
    }
}
