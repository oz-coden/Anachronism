package com.oz_coden.anachronism.combat;

import com.oz_coden.anachronism.ModAudio;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.ItemAttributeModifierEvent;

public class SpearItem extends Item {
    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> out) {
        out.accept(new SpearPose());
    }

    private static final UUID REACH_UUID = UUID.fromString("d974a9df-309f-4ab2-a9ff-e912ce872345");
    private static final int USE_DURATION = 72000;
    private final Tier tier;

    public SpearItem(Tier tier) {
        super(new Item.Properties().durability(tier.getUses()));
        this.tier = tier;
    }

    // Provisional balance: 1.3 attacks/s, 1.5 extra blocks of entity reach.
    void addAttributes(ItemAttributeModifierEvent event) {
        event.addModifier(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                BASE_ATTACK_DAMAGE_UUID, "Spear damage", 3.0D + tier.getAttackDamageBonus(),
                AttributeModifier.Operation.ADDITION));
        event.addModifier(Attributes.ATTACK_SPEED, new AttributeModifier(
                BASE_ATTACK_SPEED_UUID, "Spear speed", -2.7D,
                AttributeModifier.Operation.ADDITION));
        event.addModifier(ForgeMod.ENTITY_REACH.get(), new AttributeModifier(
                REACH_UUID, "Spear reach", 1.5D,
                AttributeModifier.Operation.ADDITION));
    }

    String sound(String action) {
        return (tier == net.minecraft.world.item.Tiers.WOOD ? "item.spear.wood." : "item.spear.") + action;
    }

    @Override
    public int getEnchantmentValue() {
        return tier.getEnchantmentValue();
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack ingredient) {
        return tier.getRepairIngredient().test(ingredient) || super.isValidRepairItem(stack, ingredient);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return USE_DURATION;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || !player.isAlive()
                || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        ModAudio.play(player, sound("use"));
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity target) {
        if (!(target instanceof net.minecraft.world.entity.LivingEntity)) return false;
        // Replace the vanilla attack rather than adding a second damage event.
        if (player instanceof ServerPlayer serverPlayer) {
            SpearEvents.thrust(serverPlayer, stack, target);
        }
        return true;
    }
}
