package com.oz_coden.anachronism.combat;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentCategory;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class CombatEnchants {
    private static final String MOD_ID = "anachronism";

    private static final DeferredRegister<Enchantment> ENCHANTMENTS =
            DeferredRegister.create(ForgeRegistries.ENCHANTMENTS, MOD_ID);

    private static final EnchantmentCategory MACE_CATEGORY =
            EnchantmentCategory.create("ANACHRONISM_MACE", item -> item instanceof MaceItem);
    private static final EnchantmentCategory SPEAR_CATEGORY =
            EnchantmentCategory.create("ANACHRONISM_SPEAR", item -> item instanceof SpearItem);

    public static final RegistryObject<Enchantment> DENSITY = ENCHANTMENTS.register(
            "density", () -> new MaceDamageEnchantment(
                    Enchantment.Rarity.COMMON, 5, 5, 8));

    public static final RegistryObject<Enchantment> BREACH = ENCHANTMENTS.register(
            "breach", () -> new MaceDamageEnchantment(
                    Enchantment.Rarity.RARE, 4, 15, 9));

    public static final RegistryObject<Enchantment> WIND_BURST = ENCHANTMENTS.register(
            "wind_burst", WindBurstEnchantment::new);

    public static final RegistryObject<Enchantment> LUNGE = ENCHANTMENTS.register(
            "lunge", () -> new CombatEnchantment(
                    Enchantment.Rarity.UNCOMMON, SPEAR_CATEGORY, 3, 10, 10));

    private CombatEnchants() {
    }

    public static void register(IEventBus modBus) {
        ENCHANTMENTS.register(modBus);
    }

    private static class CombatEnchantment extends Enchantment {
        private final int maximumLevel;
        private final int baseCost;
        private final int levelCost;

        CombatEnchantment(Rarity rarity, EnchantmentCategory category,
                          int maximumLevel, int baseCost, int levelCost) {
            super(rarity, category, new EquipmentSlot[]{EquipmentSlot.MAINHAND});
            this.maximumLevel = maximumLevel;
            this.baseCost = baseCost;
            this.levelCost = levelCost;
        }

        @Override
        public int getMaxLevel() {
            return maximumLevel;
        }

        @Override
        public int getMinCost(int level) {
            return baseCost + (level - 1) * levelCost;
        }

        @Override
        public int getMaxCost(int level) {
            return getMinCost(level) + 20;
        }

        @Override
        public boolean canApplyAtEnchantingTable(ItemStack stack) {
            return category.canEnchant(stack.getItem());
        }

        @Override
        public boolean canEnchant(ItemStack stack) {
            return category.canEnchant(stack.getItem());
        }

        @Override
        public boolean isAllowedOnBooks() {
            return true;
        }
    }

    private static final class MaceDamageEnchantment extends CombatEnchantment {
        MaceDamageEnchantment(Rarity rarity, int maximumLevel,
                              int baseCost, int levelCost) {
            super(rarity, MACE_CATEGORY, maximumLevel, baseCost, levelCost);
        }

        @Override
        protected boolean checkCompatibility(Enchantment other) {
            if (other instanceof MaceDamageEnchantment
                    || other == Enchantments.SMITE
                    || other == Enchantments.BANE_OF_ARTHROPODS
                    || other == Enchantments.SHARPNESS) {
                return false;
            }
            return super.checkCompatibility(other);
        }
    }

    private static final class WindBurstEnchantment extends CombatEnchantment {
        WindBurstEnchantment() {
            super(Rarity.VERY_RARE, MACE_CATEGORY, 3, 15, 10);
        }

        @Override
        public boolean isTreasureOnly() {
            return true;
        }

        @Override
        public boolean isTradeable() {
            return false;
        }

        @Override
        public boolean isDiscoverable() {
            return false;
        }
    }
}
