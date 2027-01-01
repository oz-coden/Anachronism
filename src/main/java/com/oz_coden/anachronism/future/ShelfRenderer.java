package com.oz_coden.anachronism.future;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "anachronism", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ShelfRenderer implements BlockEntityRenderer<ShelfEntity> {
    private static final float ITEM_SCALE = 0.285F;
    private static final double ITEM_HEIGHT = 0.5D;
    private static final double ITEM_DEPTH = -0.125D;
    private static final double SLOT_SPACING = 1.0D / 3.0D;

    private final ItemRenderer itemRenderer;

    public ShelfRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ShelfKit.ENTITY.get(), ShelfRenderer::new);
    }

    @Override
    public void render(ShelfEntity shelf, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int packedLight, int packedOverlay) {
        Level level = shelf.getLevel();
        if (level == null || shelf.isRemoved()) {
            return;
        }
        BlockState state = shelf.getBlockState();
        if (!(state.getBlock() instanceof ShelfBlock)) {
            return;
        }

        Direction facing = state.getValue(ShelfBlock.FACING);
        long position = shelf.getBlockPos().asLong();
        int seed = (int) (position ^ (position >>> 32));

        poseStack.pushPose();
        try {
            // Local +Z points outward and local +X points to the viewer's right.
            poseStack.translate(0.5D, 0.0D, 0.5D);
            poseStack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));

            for (int slot = 0; slot < 3; slot++) {
                ItemStack stack = shelf.getItem(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                poseStack.pushPose();
                try {
                    poseStack.translate((slot - 1) * SLOT_SPACING, ITEM_HEIGHT, ITEM_DEPTH);
                    poseStack.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
                    itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED,
                            packedLight, packedOverlay, poseStack, buffers, level, seed + slot);
                } finally {
                    poseStack.popPose();
                }
            }
        } finally {
            poseStack.popPose();
        }
    }
}
