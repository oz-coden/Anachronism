package com.oz_coden.anachronism.combat;

import com.oz_coden.anachronism.CopperTier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.HorseArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class CombatKit {
    private static final String MOD_ID = "anachronism";
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);

    public static final RegistryObject<Item> MACE =
            ITEMS.register("mace", MaceItem::new);
    public static final RegistryObject<Item> HEAVY_CORE =
            ITEMS.register("heavy_core", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> BREEZE_ROD =
            ITEMS.register("breeze_rod", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> NETHERITE_HORSE_ARMOR =
            ITEMS.register("netherite_horse_armor", () -> new HorseArmorItem(
                    15,
                    new ResourceLocation(MOD_ID, "textures/entity/horse/armor/horse_armor_netherite.png"),
                    new Item.Properties().stacksTo(1).fireResistant()));

    public static final RegistryObject<Item> WOODEN_SPEAR = spear("wooden", Tiers.WOOD);
    public static final RegistryObject<Item> STONE_SPEAR = spear("stone", Tiers.STONE);
    public static final RegistryObject<Item> COPPER_SPEAR = spear("copper", CopperTier.INSTANCE);
    public static final RegistryObject<Item> IRON_SPEAR = spear("iron", Tiers.IRON);
    public static final RegistryObject<Item> GOLDEN_SPEAR = spear("golden", Tiers.GOLD);
    public static final RegistryObject<Item> DIAMOND_SPEAR = spear("diamond", Tiers.DIAMOND);
    public static final RegistryObject<Item> NETHERITE_SPEAR = spear("netherite", Tiers.NETHERITE);

    private static boolean registered;

    private CombatKit() {
    }

    private static RegistryObject<Item> spear(String material, Tier tier) {
        return ITEMS.register(material + "_spear", () -> new SpearItem(tier));
    }

    public static synchronized void register(IEventBus modBus) {
        if (registered) {
            return;
        }
        registered = true;
        ITEMS.register(modBus);
        CombatEnchants.register(modBus);
        MaceEvents.register();
        SpearEvents.register();
    }

    public static void display(CreativeModeTab.Output output) {
        output.accept(MACE.get());
        output.accept(HEAVY_CORE.get());
        output.accept(BREEZE_ROD.get());
        output.accept(NETHERITE_HORSE_ARMOR.get());
        output.accept(WOODEN_SPEAR.get());
        output.accept(STONE_SPEAR.get());
        output.accept(COPPER_SPEAR.get());
        output.accept(IRON_SPEAR.get());
        output.accept(GOLDEN_SPEAR.get());
        output.accept(DIAMOND_SPEAR.get());
        output.accept(NETHERITE_SPEAR.get());
    }
}
