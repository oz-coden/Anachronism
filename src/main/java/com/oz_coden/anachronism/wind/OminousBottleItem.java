package com.oz_coden.anachronism.wind;

import com.oz_coden.anachronism.ModAudio;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

public final class OminousBottleItem extends Item {
    static final String AMPLIFIER_TAG = "Amplifier";
    static final int MAX_AMPLIFIER = 4;
    private static final int EFFECT_DURATION = 120000;
    private static final int DRINK_DURATION = 32;

    public OminousBottleItem() {
        super(new Item.Properties().stacksTo(64));
    }

    static int getAmplifier(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(AMPLIFIER_TAG, Tag.TAG_INT)) {
            return 0;
        }
        return Mth.clamp(tag.getInt(AMPLIFIER_TAG), 0, MAX_AMPLIFIER);
    }

    static ItemStack createBottle(int amplifier) {
        ItemStack stack = new ItemStack(WindKit.OMINOUS_BOTTLE.get());
        stack.getOrCreateTag().putInt(AMPLIFIER_TAG,
                Mth.clamp(amplifier, 0, MAX_AMPLIFIER));
        return stack;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player,
                                                   InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return DRINK_DURATION;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level,
                                     LivingEntity consumer) {
        if (!(level instanceof ServerLevel) || stack.isEmpty()
                || !stack.is(this) || !consumer.isAlive()) {
            return stack;
        }

        int amplifier = getAmplifier(stack);
        if (consumer instanceof ServerPlayer player) {
            CriteriaTriggers.CONSUME_ITEM.trigger(player, stack);
        }

        consumer.addEffect(new MobEffectInstance(MobEffects.BAD_OMEN,
                EFFECT_DURATION, amplifier, false, false, true));

        if (consumer instanceof ServerPlayer player) {
            player.awardStat(Stats.ITEM_USED.get(this));
        }
        if (!(consumer instanceof Player player) || !player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        ModAudio.play(consumer, "item.ominous_bottle.dispose");
        consumer.gameEvent(GameEvent.DRINK);
        return stack;
    }
}
