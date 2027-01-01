package com.oz_coden.anachronism.future;

import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class CrafterKit {
    private static final String MOD_ID = "anachronism";
    private static final String NAME = "crafter";

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, MOD_ID);

    public static final RegistryObject<CrafterBlock> BLOCK =
            BLOCKS.register(NAME, CrafterBlock::new);

    private static final RegistryObject<BlockItem> ITEM =
            ITEMS.register(NAME, () -> new BlockItem(BLOCK.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<CrafterEntity>> ENTITY =
            ENTITIES.register(NAME, () -> BlockEntityType.Builder
                    .of(CrafterEntity::new, BLOCK.get())
                    .build(null));

    public static final RegistryObject<MenuType<CrafterMenu>> MENU =
            MENUS.register(NAME, () -> IForgeMenuType.create(
                    (containerId, inventory, data) -> new CrafterMenu(containerId, inventory)));

    private CrafterKit() {
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
    }

    public static void display(CreativeModeTab.Output output) {
        output.accept(ITEM.get());
    }
}
