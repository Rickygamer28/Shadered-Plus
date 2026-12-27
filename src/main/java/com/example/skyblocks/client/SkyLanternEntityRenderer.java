package com.example.skyblocks.client;

import com.example.skyblocks.ShaderPaintStyles;
import com.example.skyblocks.SkyLanternEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.noodlegamer76.shadered.client.util.SkyblockType;
import com.noodlegamer76.shadered.client.util.skyblock.SkyblockPass;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** A sky lantern drifting away (SkyLanternEntity): the same paper lantern as when it stood, swaying a little as it flies. */
public class SkyLanternEntityRenderer extends EntityRenderer<SkyLanternEntity> {
    private static final ResourceLocation PAPER = ResourceLocation.fromNamespaceAndPath(com.example.skyblocks.SkyBlocksMod.MOD_ID,
            "textures/block/sky_lantern_paper.png");

    public SkyLanternEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(SkyLanternEntity lantern, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        int style;
        try {
            style = ShaderPaintStyles.of(SkyblockType.valueOf(lantern.sky()).ordinal(), SkyblockPass.valueOf(lantern.pass()).ordinal());
        } catch (RuntimeException e) {
            style = 0;
        }
        float glow = lantern.glow(partialTick);
        if (glow <= 0.0F) {
            return;
        }
        float t = lantern.tickCount + partialTick;
        pose.pushPose();
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(lantern.getYRot() + t * 0.6F)); // (turning slowly as it goes)
        pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(Mth.sin(t * 0.05F + lantern.getId()) * 4.0F));
        pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(Mth.cos(t * 0.043F + lantern.getId()) * 4.0F));
        pose.translate(-0.5, 0.0, -0.5);
        float flame = 0.88F + 0.12F * Mth.sin(t * 0.41F + lantern.getId());
        SkyLanternRenderer.drawLantern(pose, DrawNow.now(buffers), style, SkyLanternRenderer.BODY_STANDING, glow, flame * glow, true);
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(SkyLanternEntity lantern) {
        return PAPER;
    }
}
