package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.YarnBallEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/** The yarn ball: a little wound ball, rolling the way it goes. */
public class YarnBallRenderer extends EntityRenderer<YarnBallEntity> {
    /** (Its wool, in grey: drawn in the ball's colour - red as ever, or dyed.) */
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/yarn_ball_white.png");
    private static final float R = 0.13F;
    private static final int LAT = 8, LON = 12;

    public YarnBallRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.12F;
    }

    @Override
    public void render(YarnBallEntity ball, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        colour = 0xFF000000 | ball.colour();
        thread(ball, partialTick, pose, buffers, light);
        pose.pushPose();
        pose.translate(0, R, 0);
        float roll = Mth.lerp(partialTick, ball.rollO, ball.roll);
        pose.mulPose(new Quaternionf().rotationAxis(roll, ball.axisX, 0, ball.axisZ));
        PoseStack.Pose p = pose.last();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        for (int i = 0; i < LAT; i++) {
            float t0 = Mth.PI * i / LAT, t1 = Mth.PI * (i + 1) / LAT;
            for (int j = 0; j < LON; j++) {
                float f0 = Mth.TWO_PI * j / LON, f1 = Mth.TWO_PI * (j + 1) / LON;
                // (drawn both sides: no worry about which way round)
                vertex(vc, p, t0, f0, j / (float) LON, i / (float) LAT, light);
                vertex(vc, p, t1, f0, j / (float) LON, (i + 1) / (float) LAT, light);
                vertex(vc, p, t1, f1, (j + 1) / (float) LON, (i + 1) / (float) LAT, light);
                vertex(vc, p, t0, f1, (j + 1) / (float) LON, i / (float) LAT, light);
            }
        }
        // a loose end of yarn trailing off it
        float x = Mth.sin(1.2F) * R;
        vertex(vc, p, 1.2F, 0, 0, 0.5F, light);
        vc.addVertex(p, x + 0.12F, -R + 0.005F, 0.05F).setColor(colour).setUv(0.1F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
        vc.addVertex(p, x + 0.12F, -R + 0.005F, 0.07F).setColor(colour).setUv(0.1F, 0.55F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
        vertex(vc, p, 1.25F, 0.15F, 0, 0.55F, light);
        pose.popPose();
        super.render(ball, yaw, partialTick, pose, buffers, light);
    }

    private static int colour = -1;

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, float theta, float phi, float u, float v, int light) {
        float nx = Mth.sin(theta) * Mth.cos(phi), ny = Mth.cos(theta), nz = Mth.sin(theta) * Mth.sin(phi);
        vc.addVertex(p, nx * R, ny * R, nz * R).setColor(colour).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }

    /** Its thread, unwound behind it along the ground - thin, in its colour, fading as it gets old. */
    private static void thread(YarnBallEntity ball, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        if (ball.thread.isEmpty()) return;
        double bx = Mth.lerp(partialTick, ball.xo, ball.getX()), by = Mth.lerp(partialTick, ball.yo, ball.getY()), bz = Mth.lerp(partialTick, ball.zo, ball.getZ());
        long now = ball.level().getGameTime();
        PoseStack.Pose p = pose.last();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(TEXTURE));
        double[] prev = null;
        int rgb = ball.colour() & 0xFFFFFF;
        java.util.Iterator<double[]> it = ball.thread.iterator();
        java.util.List<double[]> pts = new java.util.ArrayList<>(ball.thread.size() + 1);
        while (it.hasNext()) pts.add(it.next());
        pts.add(new double[] {bx, by, bz, now}); // (up to the ball itself)
        for (double[] q : pts) {
            if (prev != null) {
                double dx = q[0] - prev[0], dz = q[2] - prev[2], len = Math.sqrt(dx * dx + dz * dz);
                if (len > 1.0e-4 && len < 1.5) {
                    float sx = (float) (-dz / len * 0.016), sz = (float) (dx / len * 0.016); // (half its width, across it)
                    float a0 = fade(now - (long) prev[3]), a1 = fade(now - (long) q[3]);
                    float x0 = (float) (prev[0] - bx), y0 = (float) (prev[1] - by) + 0.008F, z0 = (float) (prev[2] - bz);
                    float x1 = (float) (q[0] - bx), y1 = (float) (q[1] - by) + 0.008F, z1 = (float) (q[2] - bz);
                    put(vc, p, x0 - sx, y0, z0 - sz, rgb, a0, light);
                    put(vc, p, x0 + sx, y0, z0 + sz, rgb, a0, light);
                    put(vc, p, x1 + sx, y1, z1 + sz, rgb, a1, light);
                    put(vc, p, x1 - sx, y1, z1 - sz, rgb, a1, light);
                }
            }
            prev = q;
        }
    }

    private static float fade(long age) {
        return Mth.clamp(1.0F - (age - YarnBallEntity.THREAD_LIFE * 0.6F) / (YarnBallEntity.THREAD_LIFE * 0.4F), 0.0F, 1.0F);
    }

    private static void put(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, int rgb, float a, int light) {
        vc.addVertex(p, x, y, z).setColor((int) (a * 255) << 24 | rgb).setUv(0.3F, 0.3F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
    }

    @Override
    public ResourceLocation getTextureLocation(YarnBallEntity ball) {
        return TEXTURE;
    }
}
