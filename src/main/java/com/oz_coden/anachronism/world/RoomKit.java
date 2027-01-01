package com.oz_coden.anachronism.world;

import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class RoomKit {
    private static final String MOD_ID = "anachronism";

    private static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(ForgeRegistries.FEATURES, MOD_ID);

    public static final RegistryObject<BreezeRoomFeature> BREEZE_ROOM =
            FEATURES.register("breeze_room", BreezeRoomFeature::new);

    private static final ForgeConfigSpec CONFIG_SPEC;
    private static final ForgeConfigSpec.BooleanValue ENABLED;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("worldgen");
        ENABLED = builder
                .comment("Allow breeze rooms to generate in newly generated terrain.",
                        "Disabling this option does not remove existing rooms.")
                .define("enableBreezeRoom", true);
        builder.pop();
        CONFIG_SPEC = builder.build();
    }

    private RoomKit() {
    }

    public static void register(IEventBus modEventBus) {
        FEATURES.register(modEventBus);
        ModLoadingContext.get().registerConfig(
                ModConfig.Type.COMMON,
                CONFIG_SPEC,
                "anachronism-breeze-room.toml"
        );
    }

    public static boolean enabled() {
        return ENABLED.get();
    }
}
