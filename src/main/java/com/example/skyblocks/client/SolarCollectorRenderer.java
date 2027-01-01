package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SolarCollectorBlockEntity;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

/**
 * A solar collector's bloom (SolarCollectorBlock): eight solar petals round a glowing core, on a ball joint over its
 * post - turned after the sun, open flat by day, half shut in rain, folded up into a bud at night. All drawn by
 * shaders/core/solar_panel: the petals' faces its cells (their frames, busbars, the sky and the sun's glint in them, energy
 * running in along them to the core), their backs brushed aluminium with ribs, the core a swirl of gathered light, and a
 * status light on its junction box (green making energy, amber making a little, dark at night).
 */
public class SolarCollectorRenderer implements BlockEntityRenderer<SolarCollectorBlockEntity> {
    static ShaderInstance shader;
    /** Where its head turns (block units), its hub, and its petals: how many, where they hinge, how long, how wide, how thick. */
    private static final float PIVOT = 14.9F / 16, HUB_R = 0.14F, HUB_H = 0.035F;
    private static final int PETALS = 8, SEGMENTS = 5;
    private static final float HINGE = 0.125F, LEN = 0.5F, W0 = 0.085F, W1 = 0.39F, T = 0.018F;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void registerSolarShader(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "solar_panel"), DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL,
                    s -> shader = s);
        }
    }

    abstract static class Types extends RenderType {
        static final RenderType PANEL = create("skyblocks_solar_panel", DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, VertexFormat.Mode.QUADS, 4096, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setCullState(NO_CULL)
                        .createCompositeState(false));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    public SolarCollectorRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(SolarCollectorBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (!(be.getLevel() instanceof ClientLevel level) || shader == null) return;
        if (!EntitySightCulling.inView(new AABB(be.getBlockPos()).inflate(0.2))) return;
        float tilt = Mth.lerp(partialTick, be.oTilt, be.tilt), fold = Mth.lerp(partialTick, be.oFold, be.fold);
        float power = SolarCollectorBlockEntity.sunPower(level, be.getBlockPos(), partialTick) * (1.0F - fold / SolarCollectorBlockEntity.CLOSED);
        float a = SolarCollectorBlockEntity.sunFromNoon(level, partialTick);
        shader.safeGetUniform("SunDir").set(-Mth.sin(a), Mth.cos(a), 0.0F);
        int packed = LevelRenderer.getLightColor(level, be.getBlockPos());
        float day = Math.max(0.0F, (level.getSkyDarken(partialTick) - 0.2F) / 0.8F);
        float l = Math.max(LightTexture.block(packed), LightTexture.sky(packed) * Math.max(day, 0.25F)) / 15.0F;
        int lit = Mth.clamp(Math.round((0.15F + 0.85F * l) * 255), 0, 255);
        int pw = Mth.clamp(Math.round(power * 255), 0, 255);
        Matrix4f m = new Matrix4f(poseStack.last().pose());
        Head h = new Head(Mth.cos(tilt), Mth.sin(tilt), lit, pw);
        float f = fold;
        Runnable draw = () -> ElevatorRenderer.drawNow(Types.PANEL, vc -> {
            for (int k = 0; k < PETALS; k++) {
                float stagger = 0.88F + 0.24F * Mth.frac(k * 0.618F + 0.3F); // (each petal a little its own: blooming unevenly, like a flower)
                petal(vc, m, h, k * Mth.TWO_PI / PETALS + Mth.PI / PETALS, Math.min(f * stagger, 1.4F));
            }
            hub(vc, m, h);
            led(vc, m, lit, pw, f);
        });
        if (!LatePass.later(src -> draw.run())) {
            draw.run();
        }
    }

    /** Its head's turn, and how it's lit and how strongly the sun shines on it (for the shader). */
    private record Head(float cs, float sn, int lit, int pw) {
        /** A point in its head (x across, y out of its face, z along) into the block, and the same for a direction (out[3..5]). */
        void put(VertexConsumer vc, Matrix4f m, float x, float y, float z, float nx, float ny, float nz, float u, float v) {
            float wx = x * cs - y * sn, wy = x * sn + y * cs;
            float wnx = nx * cs - ny * sn, wny = nx * sn + ny * cs;
            vc.addVertex(m, 0.5F + wx, PIVOT + wy, 0.5F + z).setUv(u, v).setColor(lit, lit, lit, pw).setNormal(wnx, wny, nz);
        }
    }

    /** How wide a petal is at v (0 at its hinge .. 1 at its tip): widening, then rounding off to its tip. */
    private static float width(float v) {
        float w = Mth.lerp(Math.min(v / 0.78F, 1.0F), W0, W1);
        if (v > 0.78F) {
            float t = (v - 0.78F) / 0.22F;
            w *= Mth.sqrt(Math.max(0.0F, 1.0F - t * t)) * 0.7F + 0.3F * (1.0F - t);
        }
        return w;
    }

    /** One petal, at angle phi round its hub, folded up by theta (radians) about its hinge. */
    private static void petal(VertexConsumer vc, Matrix4f m, Head h, float phi, float theta) {
        float rx = Mth.cos(phi), rz = Mth.sin(phi), tx = -rz, tz = rx; // (out along it, and across it)
        float ct = Mth.cos(theta), st = Mth.sin(theta);
        float nx = -rx * st, ny = ct, nz = -rz * st; // (its face's normal)
        float cup = 0.05F; // (a petal cupped a little: its sides raised)
        for (int s = 0; s < SEGMENTS; s++) {
            float v0 = s / (float) SEGMENTS, v1 = (s + 1) / (float) SEGMENTS;
            float[][] c = new float[4][];
            float[] vs = {v0, v0, v1, v1}, us = {0, 1, 1, 0};
            for (int i = 0; i < 4; i++) {
                float v = vs[i], u = us[i], d = v * LEN, w = width(v);
                float across = w * (u - 0.5F), lift = cup * (2 * Math.abs(u - 0.5F)) * (2 * Math.abs(u - 0.5F)) * v;
                float r = HINGE + d * ct, y = d * st;
                c[i] = new float[] {rx * r + tx * across + nx * lift, y + ny * lift, rz * r + tz * across + nz * lift, u, v};
            }
            // face (cells), back (aluminium, a T below), and the two long edges
            for (int i = 0; i < 4; i++) h.put(vc, m, c[i][0] + nx * T, c[i][1] + ny * T, c[i][2] + nz * T, nx, ny, nz, c[i][3], c[i][4]);
            for (int i = 3; i >= 0; i--) h.put(vc, m, c[i][0] - nx * T, c[i][1] - ny * T, c[i][2] - nz * T, -nx, -ny, -nz, 2.0F + c[i][3], c[i][4]);
            edge(vc, m, h, c[0], c[3], nx, ny, nz, -tx, -tz);
            edge(vc, m, h, c[2], c[1], nx, ny, nz, tx, tz);
            if (s == SEGMENTS - 1) edge(vc, m, h, c[3], c[2], nx, ny, nz, rx, rz);
        }
    }

    /** A petal's edge between two of its corners (aluminium). */
    private static void edge(VertexConsumer vc, Matrix4f m, Head h, float[] a, float[] b, float nx, float ny, float nz, float ox, float oz) {
        h.put(vc, m, a[0] - nx * T, a[1] - ny * T, a[2] - nz * T, ox, 0, oz, 2.0F, a[4]);
        h.put(vc, m, a[0] + nx * T, a[1] + ny * T, a[2] + nz * T, ox, 0, oz, 2.05F, a[4]);
        h.put(vc, m, b[0] + nx * T, b[1] + ny * T, b[2] + nz * T, ox, 0, oz, 2.05F, b[4]);
        h.put(vc, m, b[0] - nx * T, b[1] - ny * T, b[2] - nz * T, ox, 0, oz, 2.0F, b[4]);
    }

    /** Its hub: an eight-sided drum, its top the glowing core (uv 4 .. 5), its sides and underside aluminium. */
    private static void hub(VertexConsumer vc, Matrix4f m, Head h) {
        int n = 8;
        for (int i = 0; i < n; i++) {
            float a0 = i * Mth.TWO_PI / n, a1 = (i + 1) * Mth.TWO_PI / n;
            float x0 = Mth.cos(a0) * HUB_R, z0 = Mth.sin(a0) * HUB_R, x1 = Mth.cos(a1) * HUB_R, z1 = Mth.sin(a1) * HUB_R;
            // top: a wedge (a quad with its tip doubled)
            h.put(vc, m, 0, HUB_H, 0, 0, 1, 0, 4.5F, 0.5F);
            h.put(vc, m, x0, HUB_H, z0, 0, 1, 0, 4.5F + x0 / (2 * HUB_R), 0.5F + z0 / (2 * HUB_R));
            h.put(vc, m, x1, HUB_H, z1, 0, 1, 0, 4.5F + x1 / (2 * HUB_R), 0.5F + z1 / (2 * HUB_R));
            h.put(vc, m, 0, HUB_H, 0, 0, 1, 0, 4.5F, 0.5F);
            float mx = Mth.cos((a0 + a1) / 2), mz = Mth.sin((a0 + a1) / 2);
            h.put(vc, m, x0, -HUB_H, z0, mx, 0, mz, 2.0F, 0.1F);
            h.put(vc, m, x0, HUB_H, z0, mx, 0, mz, 2.0F, 0.2F);
            h.put(vc, m, x1, HUB_H, z1, mx, 0, mz, 2.3F, 0.2F);
            h.put(vc, m, x1, -HUB_H, z1, mx, 0, mz, 2.3F, 0.1F);
            h.put(vc, m, 0, -HUB_H, 0, 0, -1, 0, 2.5F, 0.5F);
            h.put(vc, m, x1, -HUB_H, z1, 0, -1, 0, 2.6F, 0.6F);
            h.put(vc, m, x0, -HUB_H, z0, 0, -1, 0, 2.4F, 0.6F);
            h.put(vc, m, 0, -HUB_H, 0, 0, -1, 0, 2.5F, 0.5F);
        }
    }

    /** Its status light, on the front of its junction box (uv from 6). */
    private static void led(VertexConsumer vc, Matrix4f m, int lit, int pw, float fold) {
        float x0 = 10.35F / 16, x1 = 11.65F / 16, y0 = 3.55F / 16, y1 = 4.45F / 16, z = 3.48F / 16;
        int a = fold >= SolarCollectorBlockEntity.CLOSED - 0.05F ? 0 : Math.max(pw, 1); // (dark, shut for the night)
        vc.addVertex(m, x0, y0, z).setUv(6, 0).setColor(lit, lit, lit, a).setNormal(0, 0, -1);
        vc.addVertex(m, x0, y1, z).setUv(6, 1).setColor(lit, lit, lit, a).setNormal(0, 0, -1);
        vc.addVertex(m, x1, y1, z).setUv(7, 1).setColor(lit, lit, lit, a).setNormal(0, 0, -1);
        vc.addVertex(m, x1, y0, z).setUv(7, 0).setColor(lit, lit, lit, a).setNormal(0, 0, -1);
    }

    @Override
    public AABB getRenderBoundingBox(SolarCollectorBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(0.2);
    }
}
