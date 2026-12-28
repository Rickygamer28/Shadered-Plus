package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.TripodBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * A tripod's camera, on its head, pointing where it's set to (turned and tilted), with a little light on top that blinks
 * while the timer counts down - quicker at the end. (Not drawn while its own picture's taken: it'd be in the way.)
 */
public class TripodRenderer implements BlockEntityRenderer<TripodBlockEntity> {
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/misc/white.png");

    public TripodRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(TripodBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (be.camera().isEmpty() || CameraClient.shooting(be.getBlockPos())) {
            return;
        }
        if (!EntitySightCulling.inView(getRenderBoundingBox(be))) return; // (hidden behind walls)
        pose.pushPose();
        pose.translate(0.5F, TripodBlockEntity.HEAD_Y, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-be.yaw())); // (its lens, south as drawn, turned to face its yaw)
        pose.mulPose(Axis.XP.rotationDegrees(be.pitch()));
        // (the camera item's model: its lens on its south face, like a camera held up)
        pose.pushPose();
        pose.scale(0.62F, 0.62F, 0.62F);
        Minecraft.getInstance().getItemRenderer().renderStatic(be.camera(), ItemDisplayContext.FIXED, light, overlay, pose, buffers, be.getLevel(), 0);
        pose.popPose();
        if (be.counting() && be.getLevel() != null) {
            long left = be.fireAt() - be.getLevel().getGameTime();
            int period = left < 20 ? 4 : 10;
            if (left / (period / 2) % 2 == 0) {
                VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(WHITE));
                cube(vc, pose.last().pose(), pose.last(), -0.1F, 0.17F, 0.1F, 0.028F, LightTexture.FULL_BRIGHT, overlay);
            }
        }
        pose.popPose();
    }

    /** A little glowing red cube (the timer's light): its middle and half its size. */
    private static void cube(VertexConsumer vc, Matrix4f m, PoseStack.Pose p, float x, float y, float z, float r, int light, int overlay) {
        float x0 = x - r, x1 = x + r, y0 = y - r, y1 = y + r, z0 = z - r, z1 = z + r;
        float[][] faces = {
                {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0},
                {x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0},
                {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1},
                {x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1},
                {x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0},
                {x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0}};
        for (float[] f : faces) {
            for (int i = 0; i < 4; i++) {
                vc.addVertex(m, f[i * 3], f[i * 3 + 1], f[i * 3 + 2]).setColor(255, 40, 30, 255).setUv(0.5F, 0.5F).setOverlay(overlay)
                        .setLight(light).setNormal(p, f[12], f[13], f[14]);
            }
        }
    }

    @Override
    public AABB getRenderBoundingBox(TripodBlockEntity be) {
        return new AABB(be.getBlockPos()).expandTowards(0, 1, 0).inflate(0.5);
    }
}
