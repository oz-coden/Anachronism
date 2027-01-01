package com.oz_coden.anachronism.nature;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class NatureKit {
    private static final String MOD_ID = "anachronism";

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    private static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(ForgeRegistries.FEATURES, MOD_ID);

    public static final RegistryObject<Block> LEAF_LITTER =
            BLOCKS.register("leaf_litter", LeafLitterBlock::new);

    private static final RegistryObject<Item> LEAF_LITTER_ITEM =
            ITEMS.register("leaf_litter", () ->
                    new BlockItem(LEAF_LITTER.get(), new Item.Properties()));

    private static final ForgeConfigSpec COMMON_SPEC;
    private static final ForgeConfigSpec.BooleanValue ENABLE_FALLEN_LOGS;
    private static final ForgeConfigSpec.BooleanValue ENABLE_LEAF_LITTER;

    static {
        FEATURES.register("fallen_log", FallenLogFeature::new);
        FEATURES.register("leaf_litter", LeafLitterFeature::new);

        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("nature");
        ENABLE_FALLEN_LOGS = builder
                .comment("Generate fallen logs in supported forest and taiga biomes.")
                .define("enableFallenLogs", true);
        ENABLE_LEAF_LITTER = builder
                .comment("Generate leaf litter in supported forest and taiga biomes.")
                .define("enableLeafLitter", true);
        builder.pop();
        COMMON_SPEC = builder.build();
    }

    private NatureKit() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        FEATURES.register(modBus);
        ModLoadingContext.get().registerConfig(
                ModConfig.Type.COMMON, COMMON_SPEC, "anachronism-nature.toml");
    }

    public static void display(CreativeModeTab.Output output) {
        output.accept(LEAF_LITTER_ITEM.get());
    }

    public static boolean logsEnabled() {
        return ENABLE_FALLEN_LOGS.get();
    }

    public static boolean litterEnabled() {
        return ENABLE_LEAF_LITTER.get();
    }
}
