package com.example.skyblocks.client;

import com.example.skyblocks.GardenLanternBlock;
import com.example.skyblocks.SimpleRenderedBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A garden lantern's candle (GardenLanternBlock): a wax stub in its fire box, and lit, its flame - flickering, leaning,
 * now and then guttering - and at night a few moths circling the light, wings beating.
 */
public class GardenLanternRenderer implements BlockEntityRenderer<SimpleRenderedBlockEntity> {
    private static final ResourceLocation FLAME = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/lantern_flame.png");
    private static final ResourceLocation MOTH = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/lantern_moth.png");
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/misc/white.png");
    /** The candle's middle (block units) and its top. */
    private static final float CX = 0.5F, CZ = 0.5F, WAX_TOP = 9.4F / 16;

    public GardenLanternRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(SimpleRenderedBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (be.getLevel() == null || !be.getBlockState().hasProperty(GardenLanternBlock.LIT)) return;
        if (!EntitySightCulling.inView(getRenderBoundingBox(be))) return;
        boolean lit = be.getBlockState().getValue(GardenLanternBlock.LIT);
        float t = be.getLevel().getGameTime() + partialTick;
        long seed = be.getBlockPos().asLong() * 0x9E3779B97F4A7C15L;
        float ph = ((seed >>> 40) & 0xFFFF) / 65536.0F * 50.0F;
        // the candle: a little cream-white stub
        int wax = lit ? LightTexture.pack(14, LightTexture.sky(light)) : light;
        box(buffers.getBuffer(RenderType.entitySolid(WHITE)), pose.last(), CX - 0.9F / 16, 8.0F / 16, CZ - 0.9F / 16, CX + 0.9F / 16, WAX_TOP, CZ + 0.9F / 16,
                236, 226, 204, wax);
        if (!lit) return;
        // the flame: two crossed quads turned to face the eye, flickering in height and leaning as a draught catches it
        float flick = 0.82F + 0.1F * Mth.sin(t * 0.9F + ph) + 0.06F * Mth.sin(t * 2.3F + ph * 1.7F) + 0.05F * Mth.sin(t * 5.1F + ph * 0.3F);
        float gutter = Mth.sin(t * 0.031F + ph) > 0.93F ? 0.7F : 1.0F; // (now and then it gutters low for a moment)
        float h = 1.9F / 16 * flick * gutter, w = 0.75F / 16 * (0.9F + 0.1F * flick);
        float lean = 0.18F * Mth.sin(t * 0.37F + ph) + 0.08F * Mth.sin(t * 1.3F + ph * 2.1F);
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double dx = cam.x - (be.getBlockPos().getX() + CX), dz = cam.z - (be.getBlockPos().getZ() + CZ);
        float yaw = (float) Math.atan2(dx, dz);
        pose.pushPose();
        pose.translate(CX, WAX_TOP - 0.1F / 16, CZ);
        pose.mulPose(Axis.YP.rotation(yaw));
        pose.mulPose(Axis.ZP.rotation(lean * 0.35F));
        VertexConsumer fl = buffers.getBuffer(RenderType.entityTranslucentEmissive(FLAME));
        PoseStack.Pose p = pose.last();
        quad(fl, p, -w, 0, w, h, 0, 255, 255, 255, 255); // (the flame)
        quad(fl, p, -w * 0.5F, 0.1F / 16, w * 0.5F, h * 0.55F, 0.002F, 255, 250, 225, 200); // (its bright heart, low down)
        pose.popPose();
        // moths round the light at night (tiny: not worth drawing from far off)
        long day = be.getLevel().getDayTime() % 24000L;
        boolean night = be.getLevel().dimensionType().hasFixedTime() || day > 12600L && day < 23400L; // (the client's own clock: dusk till dawn)
        if (night && cam.distanceToSqr(Vec3.atCenterOf(be.getBlockPos())) < 32 * 32) {
            moths(pose, buffers, t, seed, LightTexture.pack(12, LightTexture.sky(light)));
        }
    }

    private static void moths(PoseStack pose, MultiBufferSource buffers, float t, long seed, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(MOTH));
        for (int i = 0; i < 3; i++) {
            long s = seed + i * 0x632BE59BD9B4E019L;
            float a = ((s >>> 20) & 0xFFFF) / 65536.0F, b = ((s >>> 36) & 0xFFFF) / 65536.0F;
            float speed = (0.045F + 0.03F * a) * (i % 2 == 0 ? 1 : -1);
            float ang = t * speed + a * 6.283F;
            float r = 0.42F + 0.14F * Mth.sin(t * 0.05F + b * 9.0F) + 0.05F * Mth.sin(t * 0.21F + a * 7.0F);
            float y = 10.5F / 16 + 0.16F * Mth.sin(t * 0.07F + b * 5.0F) + 0.03F * Mth.sin(t * 0.6F + a * 3.0F);
            float x = CX + r * Mth.cos(ang), z = CZ + r * Mth.sin(ang);
            float head = ang + (speed > 0 ? Mth.HALF_PI : -Mth.HALF_PI); // (flying round: facing along its path)
            float flap = Mth.sin(t * 1.9F + i * 2.0F); // (wings beating)
            pose.pushPose();
            pose.translate(x, y, z);
            pose.mulPose(Axis.YP.rotation(-head + Mth.HALF_PI));
            pose.mulPose(Axis.XP.rotationDegrees(10.0F * Mth.sin(t * 0.3F + i))); // (bobbing nose up and down)
            float ws = 0.055F;
            for (int side = -1; side <= 1; side += 2) {
                pose.pushPose();
                pose.mulPose(Axis.ZP.rotationDegrees(side * (15.0F + 60.0F * flap)));
                PoseStack.Pose p = pose.last();
                // a wing from the body out to this side, flat (in x-z)
                float x0 = 0, x1 = side * ws;
                wing(vc, p, x0, x1, -ws * 0.55F, ws * 0.55F, side < 0, light);
                pose.popPose();
            }
            pose.popPose();
        }
    }

    /** A flat wing (x from the body outwards, z from its front to back), its half of the texture. */
    private static void wing(VertexConsumer vc, PoseStack.Pose p, float x0, float x1, float z0, float z1, boolean left, int light) {
        float u0 = left ? 0.5F : 0.5F, u1 = left ? 0.0F : 1.0F;
        v(vc, p, x0, 0, z0, u0, 0, light);
        v(vc, p, x0, 0, z1, u0, 1, light);
        v(vc, p, x1, 0, z1, u1, 1, light);
        v(vc, p, x1, 0, z0, u1, 0, light);
    }

    private static void v(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, float u, float w, int light) {
        vc.addVertex(p, x, y, z).setColor(255, 255, 255, 255).setUv(u, w).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose p, float x0, float y0, float x1, float y1, float z, int r, int g, int b, int a) {
        vc.addVertex(p, x0, y1, z).setColor(r, g, b, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        vc.addVertex(p, x0, y0, z).setColor(r, g, b, a).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        vc.addVertex(p, x1, y0, z).setColor(r, g, b, a).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        vc.addVertex(p, x1, y1, z).setColor(r, g, b, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
    }

    /** A plain box (the candle). */
    private static void box(VertexConsumer vc, PoseStack.Pose p, float x0, float y0, float z0, float x1, float y1, float z1, int r, int g, int b, int light) {
        float[][] f = {
                {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0},
                {x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, -1, 0, 0},
                {x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, 1, 0, 0},
                {x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, 0, 0, -1},
                {x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1, 0, 0, 1}};
        for (float[] q : f) {
            float shade = q[13] != 0 ? 1.0F : q[12] != 0 ? 0.8F : 0.88F;
            for (int k = 0; k < 4; k++) {
                vc.addVertex(p, q[k * 3], q[k * 3 + 1], q[k * 3 + 2]).setColor((int) (r * shade), (int) (g * shade), (int) (b * shade), 255)
                        .setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, q[12], q[13], q[14]);
            }
        }
    }

    @Override
    public AABB getRenderBoundingBox(SimpleRenderedBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(0.7);
    }
}
