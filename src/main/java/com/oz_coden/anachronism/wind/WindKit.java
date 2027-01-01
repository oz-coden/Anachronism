package com.oz_coden.anachronism.wind;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class WindKit {
    private static final String MOD_ID = "anachronism";
    private static final DeferredRegister<net.minecraft.sounds.SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MOD_ID);
    static final RegistryObject<net.minecraft.sounds.SoundEvent> GUST = SOUNDS.register("gust", () ->
            net.minecraft.sounds.SoundEvent.createVariableRangeEvent(new net.minecraft.resources.ResourceLocation(MOD_ID, "gust")));

    private static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MOD_ID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);

    public static final RegistryObject<EntityType<Breeze>> BREEZE =
            ENTITY_TYPES.register("breeze", () ->
                    EntityType.Builder.<Breeze>of(Breeze::new, MobCategory.MONSTER)
                            .sized(0.6F, 1.77F)
                            .clientTrackingRange(10)
                            .updateInterval(3)
                            .build(MOD_ID + ":breeze"));

    public static final RegistryObject<EntityType<WindCharge>> WIND_CHARGE_ENTITY =
            ENTITY_TYPES.register("wind_charge", () ->
                    EntityType.Builder.<WindCharge>of(WindCharge::new, MobCategory.MISC)
                            .sized(0.3125F, 0.3125F)
                            .clientTrackingRange(4)
                            .updateInterval(1)
                            .build(MOD_ID + ":wind_charge"));

    public static final RegistryObject<Item> WIND_CHARGE =
            ITEMS.register("wind_charge", WindChargeItem::new);

    public static final RegistryObject<Item> BREEZE_SPAWN_EGG =
            ITEMS.register("breeze_spawn_egg", () ->
                    new ForgeSpawnEggItem(BREEZE, 0xA7B9D6, 0x62749C, new Item.Properties()));

    public static final RegistryObject<Item> OMINOUS_BOTTLE =
            ITEMS.register("ominous_bottle", OminousBottleItem::new);

    private static boolean registered;

    private WindKit() {
    }

    public static synchronized void register(IEventBus modEventBus) {
        if (registered) {
            return;
        }
        registered = true;

        ENTITY_TYPES.register(modEventBus);
        SOUNDS.register(modEventBus);
        ITEMS.register(modEventBus);
        modEventBus.addListener(WindKit::registerAttributes);
        modEventBus.addListener(WindKit::registerSpawnPlacements);
        OmenEvents.register();
    }

    private static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(BREEZE.get(), Breeze.attributes().build());
    }

    private static void registerSpawnPlacements(SpawnPlacementRegisterEvent event) {
        event.register(
                BREEZE.get(),
                SpawnPlacements.Type.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (type, level, reason, pos, random) -> {
                    if (reason == MobSpawnType.SPAWNER) {
                        return Monster.checkAnyLightMonsterSpawnRules(
                                type, level, reason, pos, random);
                    }
                    return Monster.checkMonsterSpawnRules(
                            type, level, reason, pos, random);
                },
                SpawnPlacementRegisterEvent.Operation.REPLACE);
    }

    public static void display(CreativeModeTab.Output output) {
        output.accept(WIND_CHARGE.get());
        output.accept(BREEZE_SPAWN_EGG.get());
        output.accept(OMINOUS_BOTTLE.get());
    }
}
