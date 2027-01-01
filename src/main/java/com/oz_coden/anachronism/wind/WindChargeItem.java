package com.oz_coden.anachronism.wind;

import com.oz_coden.anachronism.ModAudio;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class WindChargeItem extends Item {
    private static final int COOLDOWN_TICKS = 10;

    public WindChargeItem() {
        super(new Item.Properties().stacksTo(64));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.isEmpty() || !stack.is(this) || !player.isAlive() || player.isSpectator()
                || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }

        if (level.isClientSide) {
            // No client-side spawning, inventory mutation or cooldown assignment.
            return InteractionResultHolder.success(stack);
        }

        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer user)
                || user.level() != server || user.isRemoved()) {
            return InteractionResultHolder.fail(stack);
        }

        // Derive the direction from the server's player state, never a custom packet.
        if (!WindCharge.fire(server, user, user.getLookAngle(), false)) {
            return InteractionResultHolder.fail(stack);
        }

        user.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        if (!user.getAbilities().instabuild) {
            stack.shrink(1);
        }
        user.awardStat(Stats.ITEM_USED.get(this));
        server.playSound(null, user.getX(), user.getY(), user.getZ(),
                ModAudio.get("entity.wind_charge.throw"), SoundSource.PLAYERS, 0.7F,
                0.95F + server.getRandom().nextFloat() * 0.15F);
        return InteractionResultHolder.consume(stack);
    }
}
