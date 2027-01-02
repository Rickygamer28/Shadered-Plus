package com.example.skyblocks.client;

import com.example.skyblocks.ModItems;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;

/** A worn swim ring: a striped ring round the player's waist, following their body as it bends and turns. */
public class SwimRingLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/swim_ring.png");
    /** Round the waist: its middle's size, its tube's, and how far down the body (model pixels from the neck). */
    private static final float BIG = 6.6F / 16, TUBE = 2.1F / 16, AT = 10.5F / 16;
    private static final int AROUND = 28, TUBE_STEPS = 10;

    public SwimRingLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!player.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.SWIM_RING.get()) || player.isInvisible()) return;
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0.0F);
        PoseStack.Pose p = pose.last();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        // (flattened a little from front to back, as a body is)
        for (int i = 0; i < AROUND; i++) {
            float a0 = Mth.TWO_PI * i / AROUND, a1 = Mth.TWO_PI * (i + 1) / AROUND;
            for (int j = 0; j < TUBE_STEPS; j++) {
                float b0 = Mth.TWO_PI * j / TUBE_STEPS, b1 = Mth.TWO_PI * (j + 1) / TUBE_STEPS;
                vertex(vc, p, a0, b0, i / (float) AROUND, j / (float) TUBE_STEPS, light, overlay);
                vertex(vc, p, a0, b1, i / (float) AROUND, (j + 1) / (float) TUBE_STEPS, light, overlay);
                vertex(vc, p, a1, b1, (i + 1) / (float) AROUND, (j + 1) / (float) TUBE_STEPS, light, overlay);
                vertex(vc, p, a1, b0, (i + 1) / (float) AROUND, j / (float) TUBE_STEPS, light, overlay);
            }
        }
        pose.popPose();
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, float a, float b, float u, float v, int light, int overlay) {
        float ca = Mth.cos(a), sa = Mth.sin(a), cb = Mth.cos(b), sb = Mth.sin(b);
        float r = BIG + TUBE * cb;
        float x = ca * r, z = sa * r * 0.72F, y = AT + TUBE * sb * 0.9F;
        float nx = ca * cb, ny = sb, nz = sa * cb;
        vc.addVertex(p, x, y, z).setColor(-1).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
    }
}
