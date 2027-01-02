package com.example.skyblocks.client;

import com.example.skyblocks.FloatingToy;
import com.example.skyblocks.RubberDuckEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SurfboardEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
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
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The rubber duck and the surfboard, as they float: tipping with the water they ride. */
public final class FloatingToyRenderers {
    private FloatingToyRenderers() {}

    /** How it tips: nose up as it rises, down as it falls (from its own movement - the wave's slope under it). */
    private static float tip(FloatingToy toy, float partialTick, float k, float max) {
        return Mth.clamp((float) (toy.getY() - toy.yo) * k, -max, max);
    }

    public static class Duck extends EntityRenderer<RubberDuckEntity> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/rubber_duck.png");
        private final ModelPart model;

        public Duck(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 0.15F;
            model = mesh().bakeRoot();
        }

        static LayerDefinition mesh() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            // (y down in model space: the whole drawn upside down, as models are)
            root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-3.0F, -4.0F, -3.5F, 6, 4, 8)
                    .texOffs(0, 12).addBox(-2.5F, -5.0F, 2.5F, 5, 2, 3), PartPose.ZERO); // (and its raised tail)
            root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(28, 0).addBox(-2.0F, -8.5F, -4.5F, 4, 4, 4)
                    .texOffs(28, 8).addBox(-1.5F, -6.5F, -6.5F, 3, 1, 2), PartPose.ZERO); // (and its beak)
            root.addOrReplaceChild("wings", CubeListBuilder.create().texOffs(16, 12).addBox(-3.5F, -3.5F, -1.5F, 1, 2, 4)
                    .texOffs(16, 12).mirror().addBox(2.5F, -3.5F, -1.5F, 1, 2, 4), PartPose.ZERO);
            return LayerDefinition.create(mesh, 64, 32);
        }

        @Override
        public void render(RubberDuckEntity duck, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            pose.pushPose();
            float age = duck.tickCount + partialTick;
            float since = duck.level().getGameTime() + partialTick - duck.squeezedAt;
            float squash = since >= 0 && since < 8 ? Mth.sin(since / 8.0F * Mth.PI) * 0.22F : 0.0F;
            pose.mulPose(Axis.YP.rotationDegrees(180.0F - Mth.lerp(partialTick, duck.yRotO, duck.getYRot())));
            // (rocking a little as it bobs, and tipping with the wave)
            pose.mulPose(Axis.XP.rotationDegrees(Mth.sin(age * 0.11F + duck.getId()) * 4.0F + tip(duck, partialTick, 120.0F, 18.0F)));
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(age * 0.07F + duck.getId() * 2) * 3.0F));
            pose.scale(1.0F + squash * 0.5F, 1.0F - squash, 1.0F + squash * 0.5F);
            pose.scale(-1.0F, -1.0F, 1.0F);
            model.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
            super.render(duck, yaw, partialTick, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(RubberDuckEntity duck) {
            return TEXTURE;
        }
    }

    public static class Board extends EntityRenderer<SurfboardEntity> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/surfboard.png");
        private final ModelPart model;

        public Board(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 0.5F;
            model = mesh().bakeRoot();
        }

        static LayerDefinition mesh() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            // a long board, rounded to a point at its nose (-z, the way it goes) and squared off at its tail, with a fin
            root.addOrReplaceChild("board", CubeListBuilder.create()
                    .texOffs(0, 0).addBox(-5.0F, -1.5F, -12.0F, 10, 1, 24)
                    .texOffs(0, 26).addBox(-4.0F, -1.5F, -15.0F, 8, 1, 3)
                    .texOffs(0, 31).addBox(-2.5F, -1.5F, -17.0F, 5, 1, 2)
                    .texOffs(0, 35).addBox(-1.0F, -1.5F, -18.0F, 2, 1, 1)
                    .texOffs(22, 26).addBox(-4.0F, -1.5F, 12.0F, 8, 1, 2)
                    .texOffs(44, 26).addBox(-0.5F, -0.5F, 9.0F, 1, 3, 3), PartPose.ZERO);
            // its stripe down the middle, a hair over the deck: drawn in its colour (teal, or as dyed)
            root.addOrReplaceChild("stripe", CubeListBuilder.create().texOffs(60, 32).addBox(-1.0F, -1.53F, -17.6F, 2.0F, 0.02F, 31.2F), PartPose.ZERO);
            return LayerDefinition.create(mesh, 128, 64);
        }

        @Override
        public void render(SurfboardEntity board, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180.0F - Mth.lerp(partialTick, board.yRotO, board.getYRot())));
            float age = board.tickCount + partialTick;
            pose.mulPose(Axis.XP.rotationDegrees(-tip(board, partialTick, 90.0F, 14.0F)));
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(age * 0.08F + board.getId()) * (Math.abs(board.getY() - board.yo) > 0.01 ? 4.0F : 1.5F)));
            pose.scale(-1.0F, -1.0F, 1.0F);
            VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
            model.getChild("board").render(pose, vc, light, OverlayTexture.NO_OVERLAY);
            model.getChild("stripe").render(pose, vc, light, OverlayTexture.NO_OVERLAY, 0xFF000000 | board.colour());
            pose.popPose();
            super.render(board, yaw, partialTick, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(SurfboardEntity board) {
            return TEXTURE;
        }
    }

    /** The beach ball: six panels round it, in turn, white caps top and bottom - spinning the way it rolls. */
    public static class Ball extends EntityRenderer<com.example.skyblocks.BeachBallEntity> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/beach_ball.png");
        private static final float R = 0.25F;
        private static final int LAT = 12, LON = 18;

        public Ball(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 0.22F;
        }

        @Override
        public void render(com.example.skyblocks.BeachBallEntity ball, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            pose.pushPose();
            pose.translate(0, R, 0);
            float roll = Mth.lerp(partialTick, ball.rollO, ball.roll);
            pose.mulPose(new org.joml.Quaternionf().rotationAxis(roll, ball.axisX, 0, ball.axisZ));
            PoseStack.Pose p = pose.last();
            VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
            for (int i = 0; i < LAT; i++) {
                float t0 = Mth.PI * i / LAT, t1 = Mth.PI * (i + 1) / LAT;
                for (int j = 0; j < LON; j++) {
                    float f0 = Mth.TWO_PI * j / LON, f1 = Mth.TWO_PI * (j + 1) / LON;
                    vertex(vc, p, t0, f0, j / (float) LON, i / (float) LAT, light);
                    vertex(vc, p, t1, f0, j / (float) LON, (i + 1) / (float) LAT, light);
                    vertex(vc, p, t1, f1, (j + 1) / (float) LON, (i + 1) / (float) LAT, light);
                    vertex(vc, p, t0, f1, (j + 1) / (float) LON, i / (float) LAT, light);
                }
            }
            pose.popPose();
            super.render(ball, yaw, partialTick, pose, buffers, light);
        }

        private static void vertex(VertexConsumer vc, PoseStack.Pose p, float theta, float phi, float u, float v, int light) {
            float nx = Mth.sin(theta) * Mth.cos(phi), ny = Mth.cos(theta), nz = Mth.sin(theta) * Mth.sin(phi);
            vc.addVertex(p, nx * R, ny * R, nz * R).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        }

        @Override
        public ResourceLocation getTextureLocation(com.example.skyblocks.BeachBallEntity ball) {
            return TEXTURE;
        }
    }

    /** The air mattress: a long cushion in its colour, ribbed with air tubes, a white pillow at its front. */
    public static class Mattress extends EntityRenderer<com.example.skyblocks.AirMattressEntity> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/air_mattress.png");
        private final ModelPart model;

        public Mattress(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 0.6F;
            model = mesh().bakeRoot();
        }

        static LayerDefinition mesh() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            CubeListBuilder body = CubeListBuilder.create().texOffs(0, 0).addBox(-7.0F, -2.0F, -13.0F, 14, 2, 28);
            // (its air tubes across it, puffed up a little over the rest)
            for (int i = 0; i < 6; i++) body.texOffs(0, 30 + i * 4).addBox(-6.5F, -3.0F, -11.0F + i * 4.3F, 13, 1, 3);
            root.addOrReplaceChild("body", body, PartPose.ZERO);
            root.addOrReplaceChild("pillow", CubeListBuilder.create().texOffs(84, 0).addBox(-6.5F, -4.0F, -13.0F, 13, 2, 5), PartPose.ZERO);
            return LayerDefinition.create(mesh, 128, 64);
        }

        @Override
        public void render(com.example.skyblocks.AirMattressEntity m, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180.0F - Mth.lerp(partialTick, m.yRotO, m.getYRot())));
            float age = m.tickCount + partialTick;
            // (rocking gently on the water, more on a wave)
            pose.mulPose(Axis.XP.rotationDegrees(-tip(m, partialTick, 70.0F, 10.0F) + Mth.sin(age * 0.07F + m.getId()) * 1.2F));
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(age * 0.05F + m.getId() * 3) * 1.6F));
            pose.scale(-1.0F, -1.0F, 1.0F);
            VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
            model.getChild("body").render(pose, vc, light, OverlayTexture.NO_OVERLAY, 0xFF000000 | m.colour());
            model.getChild("pillow").render(pose, vc, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
            super.render(m, yaw, partialTick, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(com.example.skyblocks.AirMattressEntity m) {
            return TEXTURE;
        }
    }

    /**
     * A player lying on an air mattress: out of a bed, a body lying down is drawn from the feet towards the west,
     * whatever its yaw - turned here about their feet, so they lie along it, head on its pillow (and their head straight
     * on their shoulders, not twisted by where their body last faced).
     */
    @net.neoforged.fml.common.EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, value = net.neoforged.api.distmarker.Dist.CLIENT)
    public static final class Lying {
        private Lying() {}

        private static final java.util.Set<net.minecraft.world.entity.LivingEntity> TURNED = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

        @net.neoforged.bus.api.SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST) // (last: not cancelled after, its pose popped in Post)
        public static void onPre(net.neoforged.neoforge.client.event.RenderLivingEvent.Pre<?, ?> event) {
            var e = event.getEntity();
            if (!(e.getVehicle() instanceof com.example.skyblocks.AirMattressEntity m) || !e.hasPose(net.minecraft.world.entity.Pose.SLEEPING)) return;
            float yaw = Mth.rotLerp(event.getPartialTick(), m.yRotO, m.getYRot());
            event.getPoseStack().pushPose();
            event.getPoseStack().mulPose(Axis.YP.rotationDegrees(90.0F - yaw));
            e.yBodyRot = e.yHeadRot;
            e.yBodyRotO = e.yHeadRotO;
            TURNED.add(e);
        }

        @net.neoforged.bus.api.SubscribeEvent
        public static void onPost(net.neoforged.neoforge.client.event.RenderLivingEvent.Post<?, ?> event) {
            if (TURNED.remove(event.getEntity())) event.getPoseStack().popPose();
        }
    }
}
