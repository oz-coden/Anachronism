package com.oz_coden.anachronism;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.HorseArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class CopperEquipment {
    private static final String MOD_ID = Anachronism.MOD_ID;
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);

    public static final RegistryObject<Item> COPPER_NUGGET = ITEMS.register(
            "copper_nugget", () -> new Item(new Item.Properties()));

    // Provisional combat modifiers follow vanilla tool conventions, with
    // copper tier damage and attack speeds between stone and iron where applicable.
    public static final RegistryObject<SwordItem> COPPER_SWORD = ITEMS.register(
            "copper_sword", () -> new SwordItem(
                    CopperTier.INSTANCE, 3, -2.4F, new Item.Properties()));

    public static final RegistryObject<PickaxeItem> COPPER_PICKAXE = ITEMS.register(
            "copper_pickaxe", () -> new PickaxeItem(
                    CopperTier.INSTANCE, 1, -2.8F, new Item.Properties()));

    public static final RegistryObject<ShovelItem> COPPER_SHOVEL = ITEMS.register(
            "copper_shovel", () -> new ShovelItem(
                    CopperTier.INSTANCE, 1.5F, -3.0F, new Item.Properties()));

    // Provisional axe damage is 8.5 including the player's base attack damage.
    public static final RegistryObject<AxeItem> COPPER_AXE = ITEMS.register(
            "copper_axe", () -> new AxeItem(
                    CopperTier.INSTANCE, 6.0F, -3.15F, new Item.Properties()));

    public static final RegistryObject<HoeItem> COPPER_HOE = ITEMS.register(
            "copper_hoe", () -> new HoeItem(
                    CopperTier.INSTANCE, -1, -1.5F, new Item.Properties()));

    public static final RegistryObject<ArmorItem> COPPER_HELMET = ITEMS.register(
            "copper_helmet", () -> new ArmorItem(
                    CopperArmorMaterial.INSTANCE, ArmorItem.Type.HELMET,
                    new Item.Properties()));

    public static final RegistryObject<ArmorItem> COPPER_CHESTPLATE = ITEMS.register(
            "copper_chestplate", () -> new ArmorItem(
                    CopperArmorMaterial.INSTANCE, ArmorItem.Type.CHESTPLATE,
                    new Item.Properties()));

    public static final RegistryObject<ArmorItem> COPPER_LEGGINGS = ITEMS.register(
            "copper_leggings", () -> new ArmorItem(
                    CopperArmorMaterial.INSTANCE, ArmorItem.Type.LEGGINGS,
                    new Item.Properties()));

    public static final RegistryObject<ArmorItem> COPPER_BOOTS = ITEMS.register(
            "copper_boots", () -> new ArmorItem(
                    CopperArmorMaterial.INSTANCE, ArmorItem.Type.BOOTS,
                    new Item.Properties()));

    // Provisional horse armor protection: 4, between leather (3) and iron (5).
    // Like vanilla horse armor, this item has no durability and does not stack.
    public static final RegistryObject<HorseArmorItem> COPPER_HORSE_ARMOR = ITEMS.register(
            "copper_horse_armor", () -> new HorseArmorItem(
                    4,
                    new ResourceLocation(MOD_ID,
                            "textures/entity/horse/armor/horse_armor_copper.png"),
                    new Item.Properties().stacksTo(1)));

    static void display(net.minecraft.world.item.CreativeModeTab.Output output) {
        ITEMS.getEntries().forEach(entry -> output.accept(entry.get()));
    }

    private CopperEquipment() {
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
    }
}
