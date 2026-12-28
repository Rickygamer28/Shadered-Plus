package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Lotus flowers on a koi pond (bone meal grows them, shears cut them back - KoiPondBlock.LOTUS): one or two plants to a
 * block, each a pink flower held up on its stalk over the water and a round leaf standing up beside it, cupped. The
 * flower opens in the morning - two rings of petals spreading back from its golden seed pod - and closes into a bud
 * at dusk, each plant in its own time; they sway a little. All their parts on one texture (textures/block/lotus).
 */
final class PondLotus {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/block/lotus.png");
    private static final float SURF = 14.5F / 16.0F;
    /** Each plant's petal rings: how many, how long, how wide, how far back closed and open (radians from upright), how far out from the middle. */
    private static final float[][] RINGS = {{8, 0.11F, 0.075F, 0.24F, 1.25F, 0.024F}, {6, 0.088F, 0.06F, 0.1F, 0.72F, 0.018F}};
    private static final float[] COS = new float[9], SIN = new float[9];
    /** The pod's four sides: from corner to corner (x, z), round it. */
    private static final float[][] SIDE = {{-1, -1, 1, -1}, {1, -1, 1, 1}, {1, 1, -1, 1}, {-1, 1, -1, -1}};

    static {
        for (int i = 0; i <= 8; i++) {
            COS[i] = Mth.cos(i * Mth.TWO_PI / 8);
            SIN[i] = Mth.sin(i * Mth.TWO_PI / 8);
        }
    }

    private PondLotus() {}

    /** A number 0..1 for this block and what it's for. */
    private static float h(long seed, int k) {
        long x = seed * 0x9E3779B97F4A7C15L + k * 0xBF58476D1CE4E5B9L;
        x ^= x >>> 31;
        x *= 0x94D049BB133111EBL;
        x ^= x >>> 29;
        return (x >>> 40) / (float) (1L << 24);
    }

    static void draw(ClientLevel level, BlockPos pos, PoseStack poseStack, MultiBufferSource buffers, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        PoseStack.Pose pose = poseStack.last();
        float t = LavaLampRenderer.seconds();
        float day = PondLife.day(level);
        long seed = pos.asLong();
        int plants = h(seed, 0) < 0.45F ? 2 : 1;
        float turn = h(seed, 1) * Mth.TWO_PI;
        for (int p = 0; p < plants; p++) {
            // (round the block's middle - clear of a stepping stone there - and of its rims)
            float a = turn + p * Mth.PI * (0.8F + 0.4F * h(seed, 10 + p));
            float d = 0.17F + 0.07F * h(seed, 20 + p);
            float bx = 0.5F + Mth.cos(a) * d, bz = 0.5F + Mth.sin(a) * d;
            float tall = 0.26F + 0.18F * h(seed, 30 + p), ph = h(seed, 40 + p) * 20.0F;
            float tx = bx + 0.016F * Mth.sin(t * 0.7F + ph), tz = bz + 0.016F * Mth.cos(t * 0.6F + ph * 1.3F), ty = SURF + tall;
            stalk(vc, pose, light, bx, SURF - 0.04F, bz, tx, ty, tz, 0.022F);
            // its leaf, beside it: up on its own stalk, cupped
            float la = a + 1.4F + 1.2F * h(seed, 50 + p);
            float lx = Mth.clamp(bx + Mth.cos(la) * 0.13F, 0.22F, 0.78F), lz = Mth.clamp(bz + Mth.sin(la) * 0.13F, 0.22F, 0.78F);
            float ly = SURF + 0.05F + 0.08F * h(seed, 60 + p), lr = 0.12F + 0.05F * h(seed, 70 + p);
            stalk(vc, pose, light, lx, SURF - 0.04F, lz, lx, ly, lz, 0.018F);
            leaf(vc, pose, light, lx, ly, lz, lr, h(seed, 80 + p) * Mth.TWO_PI + 0.05F * Mth.sin(t * 0.5F + ph));
            // the flower: open by day, a bud by night (each plant a little before or after the others)
            float open = Mth.clamp((day - 0.25F - 0.2F * h(seed, 90 + p)) / 0.3F, 0.0F, 1.0F);
            open = open * open * (3.0F - 2.0F * open);
            float spin = h(seed, 100 + p) * Mth.TWO_PI;
            for (float[] ring : RINGS) {
                int n = (int) ring[0];
                float back = Mth.lerp(open, ring[3], ring[4]);
                for (int j = 0; j < n; j++) {
                    float f = spin + (j + (ring == RINGS[1] ? 0.5F : 0.0F)) * Mth.TWO_PI / n;
                    petal(vc, pose, light, tx, ty, tz, f, back, ring[1], ring[2], ring[5]);
                }
            }
            pod(vc, pose, light, tx, ty, tz, 0.024F, 0.03F);
        }
    }

    private static void v(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float w, int light, float nx, float ny, float nz,
                          int c) {
        vc.addVertex(pose, x, y, z).setColor(c >> 16 & 255, c >> 8 & 255, c & 255, 255).setUv(u, w).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(pose, nx, ny, nz);
    }

    /** A stalk from (x0, y0, z0) to (x1, y1, z1): two thin strips crossed. */
    private static void stalk(VertexConsumer vc, PoseStack.Pose pose, int light, float x0, float y0, float z0, float x1, float y1, float z1, float w) {
        float r = w * 0.5F;
        for (int k = 0; k < 2; k++) {
            float ox = k == 0 ? r : 0.0F, oz = k == 0 ? 0.0F : r;
            v(vc, pose, x0 - ox, y0, z0 - oz, 0.76F, 1.0F, light, oz, 0, ox, 0xFFFFFF);
            v(vc, pose, x0 + ox, y0, z0 + oz, 0.8F, 1.0F, light, oz, 0, ox, 0xFFFFFF);
            v(vc, pose, x1 + ox, y1, z1 + oz, 0.8F, 0.55F, light, oz, 0, ox, 0xFFFFFF);
            v(vc, pose, x1 - ox, y1, z1 - oz, 0.76F, 0.55F, light, oz, 0, ox, 0xFFFFFF);
        }
    }

    /** A round leaf at (x, y, z), its rim turned up (a fan of eight, from its middle). */
    private static void leaf(VertexConsumer vc, PoseStack.Pose pose, int light, float x, float y, float z, float r, float rot) {
        float cu = 0.5F, cv = 0.5F, rim = y + r * 0.28F;
        float ca = Mth.cos(rot), sa = Mth.sin(rot);
        for (int i = 0; i < 8; i++) {
            float c0 = COS[i] * ca - SIN[i] * sa, s0 = SIN[i] * ca + COS[i] * sa;
            float c1 = COS[i + 1] * ca - SIN[i + 1] * sa, s1 = SIN[i + 1] * ca + COS[i + 1] * sa;
            float u0 = 0.25F + 0.5F * (cu + 0.485F * COS[i]), w0 = cv + 0.485F * SIN[i];
            float u1 = 0.25F + 0.5F * (cu + 0.485F * COS[i + 1]), w1 = cv + 0.485F * SIN[i + 1];
            v(vc, pose, x, y, z, 0.25F + 0.5F * cu, cv, light, 0, 1, 0, 0xFFFFFF);
            v(vc, pose, x, y, z, 0.25F + 0.5F * cu, cv, light, 0, 1, 0, 0xFFFFFF);
            v(vc, pose, x + c1 * r, rim, z + s1 * r, u1, w1, light, -c1 * 0.3F, 1, -s1 * 0.3F, 0xFFFFFF);
            v(vc, pose, x + c0 * r, rim, z + s0 * r, u0, w0, light, -c0 * 0.3F, 1, -s0 * 0.3F, 0xFFFFFF);
        }
    }

    /** One petal, from round the seed pod at (x, y, z), facing out at angle f and leaning back from upright by back. */
    private static void petal(VertexConsumer vc, PoseStack.Pose pose, int light, float x, float y, float z, float f, float back, float len, float wide,
                              float out) {
        float cf = Mth.cos(f), sf = Mth.sin(f), sb = Mth.sin(back), cb = Mth.cos(back);
        float ax = x + cf * out, az = z + sf * out; // (its foot)
        float dx = cf * sb, dy = cb, dz = sf * sb; // (up along it)
        float tx = -sf * wide * 0.5F, tz = cf * wide * 0.5F; // (across it)
        // (lit as its inside, turned up to the sky - seen from either side: as a flower's petals catch the light)
        float nx = -cf * cb * 0.5F, ny = 0.6F + sb * 0.4F, nz = -sf * cb * 0.5F;
        float nl = Mth.invSqrt(nx * nx + ny * ny + nz * nz);
        nx *= nl;
        ny *= nl;
        nz *= nl;
        float ex = ax + dx * len, ey = y + dy * len, ez = az + dz * len;
        v(vc, pose, ax - tx * 0.6F, y, az - tz * 0.6F, 0.0F, 1.0F, light, nx, ny, nz, 0xFFFFFF);
        v(vc, pose, ax + tx * 0.6F, y, az + tz * 0.6F, 0.25F, 1.0F, light, nx, ny, nz, 0xFFFFFF);
        v(vc, pose, ex + tx, ey, ez + tz, 0.25F, 0.0F, light, nx, ny, nz, 0xFFFFFF);
        v(vc, pose, ex - tx, ey, ez - tz, 0.0F, 0.0F, light, nx, ny, nz, 0xFFFFFF);
    }

    /** The seed pod in the middle of the flower: a little drum, its top dotted with seeds. */
    private static void pod(VertexConsumer vc, PoseStack.Pose pose, int light, float x, float y, float z, float r, float h) {
        float top = y + h;
        v(vc, pose, x - r, top, z - r, 0.75F, 0.0F, light, 0, 1, 0, 0xFFFFFF);
        v(vc, pose, x - r, top, z + r, 0.75F, 0.5F, light, 0, 1, 0, 0xFFFFFF);
        v(vc, pose, x + r, top, z + r, 1.0F, 0.5F, light, 0, 1, 0, 0xFFFFFF);
        v(vc, pose, x + r, top, z - r, 1.0F, 0.0F, light, 0, 1, 0, 0xFFFFFF);
        float pu = 49.5F / 64.0F, pv = 8.0F / 32.0F; // (its sides: the pod's pale green)
        for (int i = 0; i < 4; i++) {
            float ax = SIDE[i][0] * r, az = SIDE[i][1] * r, bx2 = SIDE[i][2] * r, bz2 = SIDE[i][3] * r;
            float nx = (ax + bx2) / (2 * r), nz = (az + bz2) / (2 * r);
            v(vc, pose, x + ax, y, z + az, pu, pv, light, nx, 0, nz, 0xFFFFFF);
            v(vc, pose, x + bx2, y, z + bz2, pu, pv, light, nx, 0, nz, 0xFFFFFF);
            v(vc, pose, x + bx2, top, z + bz2, pu, pv, light, nx, 0, nz, 0xFFFFFF);
            v(vc, pose, x + ax, top, z + az, pu, pv, light, nx, 0, nz, 0xFFFFFF);
        }
    }
}
