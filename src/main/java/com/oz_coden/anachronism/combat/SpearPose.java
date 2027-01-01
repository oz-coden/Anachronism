package com.oz_coden.anachronism.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

final class SpearPose implements IClientItemExtensions {
    private static final ArmPose READY = ArmPose.create("ANACHRONISM_READY", false,
            (model, entity, side) -> {
                var arm = side == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
                arm.xRot = -1.32F + model.head.xRot * 0.7F;
                arm.yRot = model.head.yRot * 0.5F + (side == HumanoidArm.RIGHT ? -0.14F : 0.14F);
                arm.zRot = 0;
            });

    @Override
    public ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
        return hand == InteractionHand.MAIN_HAND && entity.isUsingItem()
                && entity.getUsedItemHand() == hand ? READY : null;
    }

    @Override
    public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm,
            ItemStack stack, float partialTick, float equip, float swing) {
        if (arm != player.getMainArm() || !player.isUsingItem()
                || player.getUsedItemHand() != InteractionHand.MAIN_HAND
                || player.getUseItem().getItem() != stack.getItem()) return false;
        float side = arm == HumanoidArm.RIGHT ? 1F : -1F;
        float t = Mth.clamp((player.getTicksUsingItem() + partialTick) / 6F, 0F, 1F);
        t = t * t * (3F - 2F * t);
        pose.translate(side * (0.56F - 0.19F * t), -0.52F + 0.23F * t, -0.72F - 0.14F * t);
        pose.mulPose(Axis.YP.rotationDegrees(side * 13F * t));
        pose.mulPose(Axis.XP.rotationDegrees(-61F * t));
        pose.scale(1F + t * 0.45F, 1F + t * 0.45F, 1F + t * 0.45F);
        return true;
    }
}
