package com.oz_coden.anachronism;

import net.minecraft.world.item.Items;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraftforge.common.util.Lazy;

public enum CopperTier implements Tier {
    INSTANCE;

    private final Lazy<Ingredient> repairIngredient =
            Lazy.of(() -> Ingredient.of(Items.COPPER_INGOT));

    @Override
    public int getUses() {
        // Provisional durability: stone 131, copper 190, iron 250.
        return 190;
    }

    @Override
    public float getSpeed() {
        // Provisional mining speed: stone 4, copper 5, iron 6.
        return 5.0F;
    }

    @Override
    public float getAttackDamageBonus() {
        // Provisional damage bonus: stone 1, copper 1.5, iron 2.
        return 1.5F;
    }

    @Override
    public int getLevel() {
        // Harvest levels are integral. Retain stone's level (1) so copper
        // cannot bypass iron's level (2) in vanilla mining progression.
        return 1;
    }

    @Override
    public int getEnchantmentValue() {
        // Provisional enchantability: stone 5, copper 10, iron 14.
        return 10;
    }

    @Override
    public Ingredient getRepairIngredient() {
        return repairIngredient.get();
    }

    @Override
    public TagKey<Block> getTag() {
        // Match the stone harvesting requirement for Forge tier compatibility.
        return BlockTags.NEEDS_STONE_TOOL;
    }
}
