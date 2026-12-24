package com.example.skyblocks.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noodlegamer76.shadered.client.util.ModRenderTypes;
import com.noodlegamer76.shadered.client.util.SkyblockType;
import com.noodlegamer76.shadered.client.util.skyblock.SkyblockPass;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * Windows into a sky, as Shadered's sky blocks are (its render type for that sky: the sky's picture at each pixel of
 * the screen), in any shape: a renderer's quads (corner positions, through its pose), both ways round - with a shader
 * pack on, kept for the end of the frame (client/iris/IrisIslandTarget), as the sky liquids are.
 */
public final class SkyWindow {
    private SkyWindow() {}

    private static final Map<String, RenderType> TYPES = new HashMap<>();
    private static final Map<RenderType, SkyblockType> SKIES = new HashMap<>();

    /** Shadered's render type for a sky and pass (by name); null if there's no such sky here. */
    @Nullable
    public static RenderType type(String sky, String pass) {
        String key = sky + "/" + pass;
        if (TYPES.containsKey(key)) {
            return TYPES.get(key);
        }
        RenderType type;
        try {
            SkyblockPass p;
            try {
                p = SkyblockPass.valueOf(pass);
            } catch (IllegalArgumentException e) {
                p = SkyblockPass.NORMAL;
            }
            SkyblockType t = SkyblockType.valueOf(sky);
            type = ModRenderTypes.getSkyblockRenderType(t, p);
            if (type != null) {
                SKIES.put(type, t);
            }
        } catch (RuntimeException e) {
            type = null;
        }
        TYPES.put(key, type);
        return type;
    }

    /** Quads of sky: in `quads`, each quad's four corners (x, y, z, 12 numbers a quad), placed by `pose`. */
    public static void draw(MultiBufferSource buffers, RenderType type, Matrix4f pose, float[] quads, int count) {
        if (count <= 0) {
            return;
        }
        // (its sky's picture brought up to date first: a sky nothing else on screen shows isn't drawn every frame)
        SkyblockType sky = SKIES.get(type);
        if (sky != null) {
            try {
                // (only where it'll be on screen: its quads' box, relative to the camera as world renderers draw them)
                long started = System.nanoTime();
                int[] rect = com.example.skyblocks.client.iris.IrisCompat.renderingShadowPass() ? null : rectOf(pose, quads, count);
                RenderTest.time("sky quads placed", started);
                started = System.nanoTime();
                SkyUsage.ensurePart(com.noodlegamer76.shadered.client.renderer.SkyblockRenderer.getData(sky), rect);
                RenderTest.time("sky picture brought up to date", started);
            } catch (RuntimeException ignored) {
                // (drawn as it is)
            }
        }
        if (com.example.skyblocks.client.iris.IrisIslandTarget.deferSky()) {
            Matrix4f copy = new Matrix4f(pose);
            float[] q = java.util.Arrays.copyOf(quads, count * 12);
            com.example.skyblocks.client.iris.IrisIslandTarget.deferSky(type, c -> emit(c, copy, q, count));
            return;
        }
        VertexConsumer c = buffers.getBuffer(type);
        long started = System.nanoTime();
        emit(c, pose, quads, count);
        RenderTest.time("sky quads sent", started);
    }

    /** Where the quads are on screen (SkyUsage.rectOfBox of their box through the pose): null if unsure (whole picture). */
    @Nullable
    private static int[] rectOf(Matrix4f pose, float[] q, int count) {
        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, z0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE, z1 = -Float.MAX_VALUE;
        if (!"1".equals(OLD_RECT) && pose.m00() == 1.0F && pose.m11() == 1.0F && pose.m22() == 1.0F && pose.m33() == 1.0F && pose.m01() == 0.0F && pose.m02() == 0.0F
                && pose.m03() == 0.0F && pose.m10() == 0.0F && pose.m12() == 0.0F && pose.m13() == 0.0F && pose.m20() == 0.0F && pose.m21() == 0.0F
                && pose.m23() == 0.0F) {
            // only moved (as a block's pose always is): its box, moved - the same numbers as turning every corner (each
            // corner moved is x + m30, and adding the same number keeps the smallest the smallest)
            for (int i = 0; i < count * 4; i++) {
                float x = q[i * 3], y = q[i * 3 + 1], z = q[i * 3 + 2];
                x0 = Math.min(x0, x);
                y0 = Math.min(y0, y);
                z0 = Math.min(z0, z);
                x1 = Math.max(x1, x);
                y1 = Math.max(y1, y);
                z1 = Math.max(z1, z);
            }
            float tx = pose.m30(), ty = pose.m31(), tz = pose.m32();
            x0 += tx;
            x1 += tx;
            y0 += ty;
            y1 += ty;
            z0 += tz;
            z1 += tz;
            if (!(x1 >= x0) || !Float.isFinite(x0 + x1 + y0 + y1 + z0 + z1)) {
                return null;
            }
            return SkyUsage.rectOfBox(x0, y0, z0, x1, y1, z1);
        }
        org.joml.Vector3f v = new org.joml.Vector3f();
        for (int i = 0; i < count * 4; i++) {
            pose.transformPosition(q[i * 3], q[i * 3 + 1], q[i * 3 + 2], v);
            x0 = Math.min(x0, v.x);
            y0 = Math.min(y0, v.y);
            z0 = Math.min(z0, v.z);
            x1 = Math.max(x1, v.x);
            y1 = Math.max(y1, v.y);
            z1 = Math.max(z1, v.z);
        }
        if (!(x1 >= x0) || !Float.isFinite(x0 + x1 + y0 + y1 + z0 + z1)) {
            return null;
        }
        return SkyUsage.rectOfBox(x0, y0, z0, x1, y1, z1);
    }

    /** For timing only (render test): the old way of finding the quads' place on screen. */
    private static final String OLD_RECT = System.getenv("SKYBLOCKS_TEST_OLD_RECT");
    /** For timing only (render test): the old way of sending the quads. */
    private static final boolean OLD_EMIT = "1".equals(System.getenv("SKYBLOCKS_TEST_OLD_EMIT"));

    private static void emitOld(VertexConsumer c, Matrix4f m, float[] q, int count) {
        for (int i = 0; i < count; i++) {
            int o = i * 12;
            vertexOld(c, m, q[o], q[o + 1], q[o + 2]);
            vertexOld(c, m, q[o + 3], q[o + 4], q[o + 5]);
            vertexOld(c, m, q[o + 6], q[o + 7], q[o + 8]);
            vertexOld(c, m, q[o + 9], q[o + 10], q[o + 11]);
            vertexOld(c, m, q[o + 9], q[o + 10], q[o + 11]);
            vertexOld(c, m, q[o + 6], q[o + 7], q[o + 8]);
            vertexOld(c, m, q[o + 3], q[o + 4], q[o + 5]);
            vertexOld(c, m, q[o], q[o + 1], q[o + 2]);
        }
    }

    private static void vertexOld(VertexConsumer c, Matrix4f m, float x, float y, float z) {
        c.addVertex(m, x, y, z).setColor(255, 255, 255, 255).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0.0F, 1.0F, 0.0F);
    }

    private static void emit(VertexConsumer c, Matrix4f m, float[] q, int count) {
        if (OLD_EMIT) {
            emitOld(c, m, q, count);
            return;
        }
        org.joml.Vector3f a = new org.joml.Vector3f(), b = new org.joml.Vector3f(), d = new org.joml.Vector3f(), e = new org.joml.Vector3f();
        for (int i = 0; i < count; i++) {
            int o = i * 12;
            // (each corner turned once, as addVertex(m, ...) turns it, for both sides)
            m.transformPosition(q[o], q[o + 1], q[o + 2], a);
            m.transformPosition(q[o + 3], q[o + 4], q[o + 5], b);
            m.transformPosition(q[o + 6], q[o + 7], q[o + 8], d);
            m.transformPosition(q[o + 9], q[o + 10], q[o + 11], e);
            vertex(c, a);
            vertex(c, b);
            vertex(c, d);
            vertex(c, e);
            // (and the other way round: seen from either side)
            vertex(c, e);
            vertex(c, d);
            vertex(c, b);
            vertex(c, a);
        }
    }

    /** One vertex in one call (white, no texture spot, full bright, facing up: as ever). */
    private static void vertex(VertexConsumer c, org.joml.Vector3f p) {
        c.addVertex(p.x, p.y, p.z, 0xFFFFFFFF, 0.0F, 0.0F, OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, 0.0F, 1.0F, 0.0F);
    }

    /** A growing list of quads (4 corners, x y z each). */
    public static final class Quads {
        public float[] data = new float[12 * 64];
        public int count;

        public void add(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz) {
            if ((count + 1) * 12 > data.length) {
                data = java.util.Arrays.copyOf(data, data.length * 2);
            }
            int o = count * 12;
            data[o] = ax;
            data[o + 1] = ay;
            data[o + 2] = az;
            data[o + 3] = bx;
            data[o + 4] = by;
            data[o + 5] = bz;
            data[o + 6] = cx;
            data[o + 7] = cy;
            data[o + 8] = cz;
            data[o + 9] = dx;
            data[o + 10] = dy;
            data[o + 11] = dz;
            count++;
        }

        public void clear() {
            count = 0;
        }
    }
}
