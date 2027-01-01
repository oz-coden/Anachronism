package com.oz_coden.anachronism.wind;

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
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "anachronism", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class WindClientEvents {
    private static final ResourceLocation BREEZE_TEXTURE =
            new ResourceLocation("anachronism", "textures/entity/breeze.png");
    private static final ModelLayerLocation BREEZE_LAYER = new ModelLayerLocation(
            new ResourceLocation("anachronism", "breeze"), "main");

    private WindClientEvents() {
    }

    @SubscribeEvent
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(BREEZE_LAYER, BreezeModel::createLayer);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WindKit.BREEZE.get(), BreezeRenderer::new);
        event.registerEntityRenderer(WindKit.WIND_CHARGE_ENTITY.get(), WindChargeRenderer::new);
    }

    private static final class BreezeRenderer extends MobRenderer<Breeze, BreezeModel> {
        private BreezeRenderer(EntityRendererProvider.Context context) {
            super(context, new BreezeModel(context.bakeLayer(BREEZE_LAYER)), 0.42F);
        }

        @Override
        public ResourceLocation getTextureLocation(Breeze entity) {
            return BREEZE_TEXTURE;
        }
    }

    private static final class BreezeModel extends EntityModel<Breeze> {
        private static final String HEAD = "head";
        private static final String CORE = "core";
        private static final String UPPER = "upper_vortex";
        private static final String MIDDLE = "middle_vortex";
        private static final String LOWER = "lower_vortex";
        private static final String TIP = "tip";

        private final ModelPart root;
        private final ModelPart head;
        private final ModelPart core;
        private final ModelPart upper;
        private final ModelPart middle;
        private final ModelPart lower;
        private final ModelPart tip;

        private BreezeModel(ModelPart root) {
            super(RenderType::entityTranslucent);
            this.root = root;
            this.head = root.getChild(HEAD);
            this.core = root.getChild(CORE);
            this.upper = root.getChild(UPPER);
            this.middle = root.getChild(MIDDLE);
            this.lower = root.getChild(LOWER);
            this.tip = root.getChild(TIP);
        }

        private static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();

            // The face looks toward negative Z in model space.
            PartDefinition head = root.addOrReplaceChild(HEAD,
                    CubeListBuilder.create()
                            .texOffs(0, 0)
                            .addBox(-4.0F, -3.5F, -4.0F, 8.0F, 7.0F, 8.0F),
                    PartPose.offset(0.0F, 4.0F, 0.0F));

            // Two swept-back vanes give the floating head a distinct silhouette.
            head.addOrReplaceChild("left_vane",
                    CubeListBuilder.create()
                            .texOffs(32, 10)
                            .addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F),
                    PartPose.offsetAndRotation(3.1F, -2.5F, 1.0F,
                            -0.48F, 0.0F, 0.32F));
            head.addOrReplaceChild("right_vane",
                    CubeListBuilder.create()
                            .texOffs(32, 10)
                            .addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F),
                    PartPose.offsetAndRotation(-3.1F, -2.5F, 1.0F,
                            -0.48F, 0.0F, -0.32F));

            root.addOrReplaceChild(CORE,
                    CubeListBuilder.create()
                            .texOffs(32, 0)
                            .addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F),
                    PartPose.offset(0.0F, 11.0F, 0.0F));

            // Tangential blades form three independently rotating, tapered rings.
            addVortex(root, UPPER, 9.5F, 6.5F, 8, 4, 16, 0.0F);
            addVortex(root, MIDDLE, 14.0F, 4.8F, 6, 4, 21, Mth.PI * 0.25F);
            addVortex(root, LOWER, 18.5F, 2.8F, 4, 3, 26, Mth.PI * 0.5F);

            root.addOrReplaceChild(TIP,
                    CubeListBuilder.create()
                            .texOffs(32, 18)
                            .addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F),
                    PartPose.offset(0.0F, 21.5F, 0.0F));

            return LayerDefinition.create(mesh, 64, 64);
        }

        private static void addVortex(PartDefinition parent, String name, float height,
                                      float radius, int length, int count, int textureV,
                                      float phase) {
            PartDefinition ring = parent.addOrReplaceChild(name,
                    CubeListBuilder.create(), PartPose.offset(0.0F, height, 0.0F));
            for (int i = 0; i < count; ++i) {
                float angle = phase + Mth.TWO_PI * i / count;
                float x = Mth.sin(angle) * radius;
                float z = Mth.cos(angle) * radius;
                ring.addOrReplaceChild("blade_" + i,
                        CubeListBuilder.create()
                                .texOffs(0, textureV)
                                .addBox(-length * 0.5F, -1.0F, -1.0F,
                                        (float) length, 2.0F, 2.0F),
                        PartPose.offsetAndRotation(x, 0.0F, z, 0.0F, angle, -0.24F));
            }
        }

        @Override
        public void setupAnim(Breeze entity, float limbSwing, float limbSwingAmount,
                              float ageInTicks, float netHeadYaw, float headPitch) {
            float motion = Mth.clamp(limbSwingAmount, 0.0F, 1.0F);
            float bob = Mth.sin(ageInTicks * 0.13F);
            float sway = Mth.cos(ageInTicks * 0.09F);

            head.y = 4.0F + bob * 0.65F;
            head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
            head.xRot = headPitch * Mth.DEG_TO_RAD;
            head.zRot = sway * 0.045F;

            core.y = 11.0F + bob * 0.4F;
            core.yRot = ageInTicks * 0.095F;
            core.xRot = 0.32F + sway * 0.12F;
            core.zRot = Mth.PI * 0.25F;

            upper.y = 9.5F + bob * 0.48F;
            upper.yRot = ageInTicks * 0.17F;
            upper.xRot = 0.055F * sway + motion * 0.12F;
            upper.zRot = 0.075F * bob;

            middle.y = 14.0F + Mth.sin(ageInTicks * 0.13F - 0.7F) * 0.42F;
            middle.yRot = ageInTicks * 0.24F;
            middle.xRot = 0.08F * bob + motion * 0.16F;
            middle.zRot = -0.09F * sway;

            lower.y = 18.5F + Mth.sin(ageInTicks * 0.13F - 1.4F) * 0.35F;
            lower.yRot = ageInTicks * 0.32F;
            lower.x = sway * 0.45F;
            lower.z = bob * 0.45F;
            lower.xRot = motion * 0.2F;
            lower.zRot = 0.12F * sway;

            tip.x = Mth.cos(ageInTicks * 0.19F) * 0.65F;
            tip.z = Mth.sin(ageInTicks * 0.19F) * 0.65F;
            tip.y = 21.5F + bob * 0.3F;
            tip.yRot = ageInTicks * 0.35F;
            tip.zRot = Mth.PI * 0.25F;
        }

        @Override
        public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer,
                                   int packedLight, int packedOverlay,
                                   float red, float green, float blue, float alpha) {
            root.render(poseStack, consumer, packedLight, packedOverlay,
                    red, green, blue, alpha);
        }
    }

    private static final class WindChargeRenderer extends EntityRenderer<WindCharge> {
        private final ItemRenderer itemRenderer;
        private final ItemStack displayStack;

        private WindChargeRenderer(EntityRendererProvider.Context context) {
            super(context);
            this.itemRenderer = context.getItemRenderer();
            this.displayStack = new ItemStack(WindKit.WIND_CHARGE.get());
            this.shadowRadius = 0.0F;
        }

        @Override
        public void render(WindCharge entity, float entityYaw, float partialTick,
                           PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
            poseStack.pushPose();
            poseStack.translate(0.0D, entity.getBbHeight() * 0.5D, 0.0D);
            poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees((entity.tickCount + partialTick) * 12.0F));
            poseStack.scale(0.55F, 0.55F, 0.55F);
            this.itemRenderer.renderStatic(this.displayStack, ItemDisplayContext.FIXED,
                    packedLight, OverlayTexture.NO_OVERLAY, poseStack, buffers,
                    entity.level(), entity.getId());
            poseStack.popPose();
            super.render(entity, entityYaw, partialTick, poseStack, buffers, packedLight);
        }

        @Override
        public ResourceLocation getTextureLocation(WindCharge entity) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }
}
