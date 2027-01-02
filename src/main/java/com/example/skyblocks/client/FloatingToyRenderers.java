package com.example.skyblocks.client;

import com.example.skyblocks.FloatingToy;
import com.example.skyblocks.RubberDuckEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SurfboardEntity;
import com.mojang.blaze3d.vertex.PoseStack;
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
            model.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
            super.render(board, yaw, partialTick, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(SurfboardEntity board) {
            return TEXTURE;
        }
    }
}
