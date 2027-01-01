package com.oz_coden.anachronism.cushion;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class CushionKit {
    static final String MOD_ID = "anachronism";

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MOD_ID);

    private static final Map<DyeColor, RegistryObject<BlockItem>> CUSHIONS =
            new EnumMap<>(DyeColor.class);

    static final RegistryObject<EntityType<CushionSeat>> SEAT = ENTITIES.register(
            "cushion_seat",
            () -> EntityType.Builder.<CushionSeat>of(CushionSeat::new, MobCategory.MISC)
                    .sized(0.1F, 0.1F)
                    .clientTrackingRange(5)
                    .updateInterval(20)
                    .noSave()
                    .noSummon()
                    .fireImmune()
                    .build(MOD_ID + ":cushion_seat"));

    static {
        for (DyeColor color : DyeColor.values()) {
            String name = color.getName() + "_cushion";
            RegistryObject<Block> block = BLOCKS.register(name, () -> new CushionBlock(color));
            RegistryObject<BlockItem> item = ITEMS.register(name,
                    () -> new BlockItem(block.get(), new Item.Properties()));
            CUSHIONS.put(color, item);
        }
    }

    private CushionKit() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
    }

    public static void display(CreativeModeTab.Output output) {
        for (DyeColor color : DyeColor.values()) {
            output.accept(CUSHIONS.get(color).get());
        }
    }
}
