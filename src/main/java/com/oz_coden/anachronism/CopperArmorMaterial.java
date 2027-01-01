package com.oz_coden.anachronism;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.util.Lazy;

public enum CopperArmorMaterial implements ArmorMaterial {
    INSTANCE;

    // Provisional durability multiplier: leather 5, copper 10, iron 15.
    private static final int DURABILITY_MULTIPLIER = 10;

    private final Lazy<Ingredient> repairIngredient =
            Lazy.of(() -> Ingredient.of(Items.COPPER_INGOT));

    @Override
    public int getDurabilityForType(ArmorItem.Type type) {
        // Vanilla base durability values multiplied by the copper multiplier.
        // Provisional durability: helmet 110, chestplate 160,
        // leggings 150, boots 130.
        int baseDurability = switch (type) {
            case HELMET -> 11;
            case CHESTPLATE -> 16;
            case LEGGINGS -> 15;
            case BOOTS -> 13;
        };
        return baseDurability * DURABILITY_MULTIPLIER;
    }

    @Override
    public int getDefenseForType(ArmorItem.Type type) {
        // Provisional full-set defense: 12 armor points,
        // between leather (7) and iron (15).
        return switch (type) {
            case HELMET -> 2;
            case CHESTPLATE -> 5;
            case LEGGINGS -> 4;
            case BOOTS -> 1;
        };
    }

    @Override
    public int getEnchantmentValue() {
        // Provisional enchantability: leather 15, copper 12, iron 9.
        return 12;
    }

    @Override
    public SoundEvent getEquipSound() {
        // Reuse the vanilla metallic armor equip sound.
        return SoundEvents.ARMOR_EQUIP_IRON;
    }

    @Override
    public Ingredient getRepairIngredient() {
        return repairIngredient.get();
    }

    @Override
    public String getName() {
        return "anachronism:copper";
    }

    @Override
    public float getToughness() {
        // Provisional value matches both leather and iron.
        return 0.0F;
    }

    @Override
    public float getKnockbackResistance() {
        // Provisional value matches both leather and iron.
        return 0.0F;
    }
}
