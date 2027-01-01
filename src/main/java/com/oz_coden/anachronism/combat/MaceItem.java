package com.oz_coden.anachronism.combat;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

public final class MaceItem extends Item {
    private final Multimap<Attribute, AttributeModifier> mainHandModifiers;

    public MaceItem() {
        super(new Item.Properties().durability(500).rarity(Rarity.EPIC));
        mainHandModifiers = ImmutableMultimap.<Attribute, AttributeModifier>builder()
                .put(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                        BASE_ATTACK_DAMAGE_UUID, "Mace damage", 5.0D,
                        AttributeModifier.Operation.ADDITION))
                .put(Attributes.ATTACK_SPEED, new AttributeModifier(
                        BASE_ATTACK_SPEED_UUID, "Mace speed", -3.4D,
                        AttributeModifier.Operation.ADDITION))
                .build();
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        return slot == EquipmentSlot.MAINHAND
                ? mainHandModifiers : super.getDefaultAttributeModifiers(slot);
    }

    @Override
    public int getEnchantmentValue() {
        return 15;
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack ingredient) {
        return ingredient.is(CombatKit.BREEZE_ROD.get())
                || super.isValidRepairItem(stack, ingredient);
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment enchantment) {
        Enchantment density = CombatEnchants.DENSITY.get();
        Enchantment breach = CombatEnchants.BREACH.get();
        if (enchantment == CombatEnchants.LUNGE.get()) {
            return false;
        }
        if (enchantment == density || enchantment == breach
                || enchantment == Enchantments.SMITE
                || enchantment == Enchantments.BANE_OF_ARTHROPODS) {
            return !hasOther(stack, enchantment, density)
                    && !hasOther(stack, enchantment, breach)
                    && !hasOther(stack, enchantment, Enchantments.SMITE)
                    && !hasOther(stack, enchantment, Enchantments.BANE_OF_ARTHROPODS);
        }
        if (enchantment == CombatEnchants.WIND_BURST.get()
                || enchantment == Enchantments.FIRE_ASPECT) {
            return true;
        }
        return super.canApplyAtEnchantingTable(stack, enchantment);
    }

    private static boolean hasOther(ItemStack stack, Enchantment requested, Enchantment existing) {
        return requested != existing && stack.getEnchantmentLevel(existing) > 0;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!attacker.level().isClientSide && MaceEvents.finishHit(stack, target, attacker)) {
            stack.hurtAndBreak(1, attacker,
                    entity -> entity.broadcastBreakEvent(EquipmentSlot.MAINHAND));
            return true;
        }
        return false;
    }
}
