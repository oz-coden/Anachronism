package com.oz_coden.anachronism.golem;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "anachronism", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CopperGolemRenderer extends MobRenderer<CopperGolem, CopperGolemRenderer.CopperModel> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(
            "anachronism", "textures/entity/copper_golem.png");
    private static final ModelLayerLocation MODEL_LAYER = new ModelLayerLocation(
            new ResourceLocation("anachronism", "copper_golem"), "main");

    public CopperGolemRenderer(EntityRendererProvider.Context context) {
        super(context, new CopperModel(context.bakeLayer(MODEL_LAYER)), 0.36F);
        addLayer(new CargoLayer(this, context.getItemRenderer()));
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        if (GolemKit.enabled()) {
            event.registerLayerDefinition(MODEL_LAYER, CopperModel::createLayer);
        }
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        if (GolemKit.enabled()) {
            event.registerEntityRenderer(GolemKit.COPPER_GOLEM.get(), CopperGolemRenderer::new);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(CopperGolem entity) {
        return TEXTURE;
    }

    public static final class CopperModel extends EntityModel<CopperGolem> {
        private static final int[] COPPER_COLORS = {
                0xE49363, 0xC18E70, 0x79AC91, 0x51B3A0
        };

        private final ModelPart root;
        private final ModelPart body;
        private final ModelPart head;
        private final ModelPart antenna;
        private final ModelPart rightArm;
        private final ModelPart leftArm;
        private final ModelPart rightLeg;
        private final ModelPart leftLeg;
        private int tint = COPPER_COLORS[0];

        private CopperModel(ModelPart root) {
            this.root = root;
            this.body = root.getChild("body");
            this.head = body.getChild("head");
            this.antenna = head.getChild("antenna");
            this.rightArm = body.getChild("right_arm");
            this.leftArm = body.getChild("left_arm");
            this.rightLeg = root.getChild("right_leg");
            this.leftLeg = root.getChild("left_leg");
        }

        public static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();

            PartDefinition body = root.addOrReplaceChild("body",
                    CubeListBuilder.create()
                            .texOffs(0, 15).addBox(-4.0F, -7.0F, -3.0F, 8.0F, 7.0F, 6.0F)
                            .texOffs(0, 41).addBox(-5.0F, -2.5F, -4.0F, 10.0F, 2.0F, 8.0F)
                            .texOffs(38, 25).addBox(-2.0F, -6.0F, -3.5F, 4.0F, 3.0F, 1.0F),
                    PartPose.offset(0.0F, 19.0F, 0.0F));

            PartDefinition head = body.addOrReplaceChild("head",
                    CubeListBuilder.create()
                            .texOffs(0, 0).addBox(-5.0F, -6.0F, -4.0F, 10.0F, 6.0F, 8.0F)
                            .texOffs(38, 0).addBox(-1.0F, -3.0F, -5.5F, 2.0F, 3.0F, 2.0F)
                            .texOffs(50, 0).addBox(-3.5F, -4.0F, -4.5F, 2.0F, 2.0F, 1.0F)
                            .texOffs(50, 0).addBox(1.5F, -4.0F, -4.5F, 2.0F, 2.0F, 1.0F)
                            .texOffs(0, 52).addBox(-5.5F, -6.5F, -4.5F, 11.0F, 1.0F, 9.0F),
                    PartPose.offset(0.0F, -7.0F, 0.0F));

            head.addOrReplaceChild("antenna",
                    CubeListBuilder.create()
                            .texOffs(38, 6).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                            .texOffs(46, 6).addBox(-2.0F, -4.5F, -2.0F, 4.0F, 2.0F, 4.0F),
                    PartPose.offset(0.0F, -6.5F, 0.0F));

            body.addOrReplaceChild("right_arm", arm(false),
                    PartPose.offset(-5.5F, -5.5F, 0.0F));
            body.addOrReplaceChild("left_arm", arm(true),
                    PartPose.offset(5.5F, -5.5F, 0.0F));

            root.addOrReplaceChild("right_leg", leg(false),
                    PartPose.offset(-2.25F, 19.0F, 0.0F));
            root.addOrReplaceChild("left_leg", leg(true),
                    PartPose.offset(2.25F, 19.0F, 0.0F));

            return LayerDefinition.create(mesh, 64, 64);
        }

        private static CubeListBuilder arm(boolean mirror) {
            return CubeListBuilder.create().mirror(mirror)
                    .texOffs(0, 29).addBox(-1.5F, -1.0F, -2.0F, 3.0F, 7.0F, 4.0F)
                    .texOffs(36, 16).addBox(-2.0F, 4.0F, -2.5F, 4.0F, 2.0F, 5.0F);
        }

        private static CubeListBuilder leg(boolean mirror) {
            return CubeListBuilder.create().mirror(mirror)
                    .texOffs(16, 29).addBox(-2.0F, 0.0F, -2.5F, 4.0F, 5.0F, 5.0F)
                    .texOffs(38, 31).addBox(-2.0F, 3.0F, -3.5F, 4.0F, 2.0F, 1.0F);
        }

        @Override
        public void setupAnim(CopperGolem mob, float limbSwing, float limbSwingAmount,
                              float ageInTicks, float netHeadYaw, float headPitch) {
            int stage = Mth.clamp(mob.stage(), 0, COPPER_COLORS.length - 1);
            tint = COPPER_COLORS[stage];

            float stride = limbSwing * 0.78F;
            float movement = Mth.clamp(limbSwingAmount, 0.0F, 1.0F);
            float step = Mth.cos(stride) * movement;
            float idle = Mth.sin(ageInTicks * 0.085F);
            boolean carrying = !mob.getMainHandItem().isEmpty();

            body.y = 19.0F - Math.abs(Mth.sin(stride)) * movement * 0.55F;
            body.yRot = step * (carrying ? 0.035F : 0.09F);
            body.xRot = carrying ? 0.055F : 0.0F;

            head.yRot = Mth.clamp(netHeadYaw, -65.0F, 65.0F) * Mth.DEG_TO_RAD;
            head.xRot = Mth.clamp(headPitch, -35.0F, 35.0F) * Mth.DEG_TO_RAD;
            antenna.zRot = idle * 0.045F + step * 0.085F;

            rightLeg.xRot = step * 0.75F;
            leftLeg.xRot = -rightLeg.xRot;

            if (carrying) {
                float lift = -1.22F + idle * 0.018F;
                rightArm.xRot = lift;
                leftArm.xRot = lift;
                rightArm.yRot = -0.30F;
                leftArm.yRot = 0.30F;
                rightArm.zRot = -0.04F;
                leftArm.zRot = 0.04F;
            } else {
                rightArm.xRot = -step * 0.65F + idle * 0.035F;
                leftArm.xRot = -rightArm.xRot;
                rightArm.yRot = 0.0F;
                leftArm.yRot = 0.0F;
                rightArm.zRot = 0.075F + idle * 0.025F;
                leftArm.zRot = -rightArm.zRot;
            }
        }

        private void translateToCargo(PoseStack poseStack) {
            root.translateAndRotate(poseStack);
            body.translateAndRotate(poseStack);
            poseStack.translate(0.0D, -3.5D / 16.0D, -6.5D / 16.0D);
            poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
        }

        @Override
        public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer,
                                   int packedLight, int packedOverlay,
                                   float red, float green, float blue, float alpha) {
            float copperRed = ((tint >> 16) & 255) / 255.0F;
            float copperGreen = ((tint >> 8) & 255) / 255.0F;
            float copperBlue = (tint & 255) / 255.0F;
            root.render(poseStack, consumer, packedLight, packedOverlay,
                    red * copperRed, green * copperGreen, blue * copperBlue, alpha);
        }
    }

    private static final class CargoLayer extends RenderLayer<CopperGolem, CopperModel> {
        private final ItemRenderer itemRenderer;

        private CargoLayer(CopperGolemRenderer parent, ItemRenderer itemRenderer) {
            super(parent);
            this.itemRenderer = itemRenderer;
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight,
                           CopperGolem mob, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            ItemStack cargo = mob.getMainHandItem();
            if (cargo.isEmpty() || mob.isInvisible()) {
                return;
            }

            poseStack.pushPose();
            getParentModel().translateToCargo(poseStack);
            poseStack.scale(0.85F, 0.85F, 0.85F);
            itemRenderer.renderStatic(cargo, ItemDisplayContext.GROUND, packedLight,
                    OverlayTexture.NO_OVERLAY, poseStack, buffers, mob.level(), mob.getId());
            poseStack.popPose();
        }
    }
}
