package com.oz_coden.anachronism.golem;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class GolemKit {
    private static final String MOD_ID = "anachronism";

    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MOD_ID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);

    private static final ForgeConfigSpec CONFIG;
    private static final ForgeConfigSpec.BooleanValue ENABLED;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("copperGolem");
        ENABLED = builder
                .comment("Enable the experimental Copper Golem and its spawn egg.")
                .define("enabled", false);
        builder.pop();
        CONFIG = builder.build();
    }

    public static final RegistryObject<EntityType<CopperGolem>> COPPER_GOLEM =
            ENTITIES.register("copper_golem", () ->
                    EntityType.Builder.<CopperGolem>of(CopperGolem::new, MobCategory.MISC)
                            .sized(0.6F, 1.2F)
                            .clientTrackingRange(8)
                            .updateInterval(3)
                            .build(MOD_ID + ":copper_golem"));

    private static final RegistryObject<Item> COPPER_GOLEM_SPAWN_EGG =
            ITEMS.register("copper_golem_spawn_egg", () ->
                    new ForgeSpawnEggItem(COPPER_GOLEM, 0xB96B49, 0x52A58A,
                            new Item.Properties()) {
                        @Override
                        public InteractionResult useOn(UseOnContext context) {
                            return enabled() ? super.useOn(context) : InteractionResult.FAIL;
                        }

                        @Override
                        public InteractionResultHolder<ItemStack> use(
                                Level level, Player player, InteractionHand hand) {
                            if (!enabled()) {
                                return InteractionResultHolder.fail(player.getItemInHand(hand));
                            }
                            return super.use(level, player, hand);
                        }
                    });

    private GolemKit() {
    }

    public static void register(IEventBus modBus) {
        ModLoadingContext.get().registerConfig(
                ModConfig.Type.COMMON, CONFIG, MOD_ID + "-golem-common.toml");
        ENTITIES.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(GolemKit::createAttributes);
        MinecraftForge.EVENT_BUS.addListener(GolemKit::onEntityJoin);
    }

    public static boolean enabled() {
        return CONFIG.isLoaded() && ENABLED.get();
    }

    public static void display(CreativeModeTab.Output output) {
        if (enabled()) {
            output.accept(COPPER_GOLEM_SPAWN_EGG.get());
        }
    }

    private static void createAttributes(EntityAttributeCreationEvent event) {
        event.put(COPPER_GOLEM.get(), CopperGolem.attributes().build());
    }

    private static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk()) {
            return;
        }
        if (event.getEntity() instanceof CopperGolem && !enabled()) {
            event.setCanceled(true);
        }
    }
}
