package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * The OIIA cat's face, drawn over its head (the photo it's made from has its eyes painted on; cat/oiia_cat_face.json,
 * measured off the mesh by tools/models/oiia_cat/face.py): its eyelids - the fur above each eye sliding down over it
 * (and a little of the fur below up), a dark rim along each lid's edge - to blink, to shut asleep, half shut content;
 * its pupils - narrowed to slits in bright light, wide and round in the dark or excited (its iris drawn round them from
 * the painted one); and its whiskers, out from its muzzle, swept forward or laid back. All in its head's own space, in
 * the coat's texture.
 */
final class OiiaCatFace {
    private static final ResourceLocation DATA = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "cat/oiia_cat_face.json");

    /** One eye: a grid over it (its own frame: across, up - in its radii) of rest positions and normals; its texture's eye. */
    private static final class Eye {
        int cols, rows;
        float u0, v0, step, cu, cv, radius, pupil, iris0, iris1;
        float[] pos, nor;

        /** Where (eu, ev) is on the head (out: x y z nx ny nz). */
        void at(float eu, float ev, float[] out) {
            float gx = Mth.clamp((eu - u0) / step, 0, cols - 1.001F), gy = Mth.clamp((ev - v0) / step, 0, rows - 1.001F);
            int x = (int) gx, y = (int) gy;
            float fx = gx - x, fy = gy - y;
            int a = (y * cols + x) * 3, b = a + 3, c = a + cols * 3, d = c + 3;
            for (int k = 0; k < 3; k++) {
                out[k] = Mth.lerp(fy, Mth.lerp(fx, pos[a + k], pos[b + k]), Mth.lerp(fx, pos[c + k], pos[d + k]));
                out[3 + k] = Mth.lerp(fy, Mth.lerp(fx, nor[a + k], nor[b + k]), Mth.lerp(fx, nor[c + k], nor[d + k]));
            }
        }

        float u(float eu, float ev) {
            return cu + ev * radius; // (up the eye is +u in the texture)
        }

        float v(float eu, float ev) {
            return cv + eu * radius;
        }
    }

    private final Eye[] eyes;
    private final float darkU, darkV, whiteU, whiteV;
    private final float[][] whiskers; // x y z side row
    private final float[] fwd, right;

    private OiiaCatFace(Eye[] eyes, float[] dark, float[] white, float[][] whiskers, float[] fwd, float[] right) {
        this.eyes = eyes;
        darkU = dark[0];
        darkV = dark[1];
        whiteU = white[0];
        whiteV = white[1];
        this.whiskers = whiskers;
        this.fwd = fwd;
        this.right = right;
    }

    private static OiiaCatFace loaded;
    private static boolean failed;

    @Nullable
    static OiiaCatFace get() {
        if (loaded == null && !failed) {
            try (var in = Minecraft.getInstance().getResourceManager().open(DATA)) {
                JsonObject j = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                JsonArray es = j.getAsJsonArray("eyes");
                Eye[] eyes = new Eye[es.size()];
                for (int i = 0; i < eyes.length; i++) {
                    JsonObject e = es.get(i).getAsJsonObject();
                    Eye eye = new Eye();
                    eye.cols = e.get("cols").getAsInt();
                    eye.rows = e.get("rows").getAsInt();
                    eye.u0 = e.get("u0").getAsFloat();
                    eye.v0 = e.get("v0").getAsFloat();
                    eye.step = e.get("step").getAsFloat();
                    float[] c = floats(e.getAsJsonArray("centre"));
                    eye.cu = c[0];
                    eye.cv = c[1];
                    eye.radius = e.get("radius").getAsFloat();
                    eye.pupil = e.get("pupil").getAsFloat();
                    float[] iris = floats(e.getAsJsonArray("iris"));
                    eye.iris0 = iris[0];
                    eye.iris1 = iris[1];
                    eye.pos = floats(e.getAsJsonArray("pos"));
                    eye.nor = floats(e.getAsJsonArray("nor"));
                    eyes[i] = eye;
                }
                JsonArray ws = j.getAsJsonArray("whiskers");
                float[][] whiskers = new float[ws.size()][];
                for (int i = 0; i < whiskers.length; i++) {
                    JsonObject w = ws.get(i).getAsJsonObject();
                    float[] at = floats(w.getAsJsonArray("at"));
                    whiskers[i] = new float[] {at[0], at[1], at[2], w.get("side").getAsFloat(), w.get("row").getAsFloat()};
                }
                loaded = new OiiaCatFace(eyes, floats(j.getAsJsonArray("dark")), floats(j.getAsJsonArray("white")), whiskers,
                        floats(j.getAsJsonArray("fwd")), floats(j.getAsJsonArray("right")));
            } catch (Exception e) {
                failed = true;
                SkyBlocksMod.LOGGER.warn("Shadered+ OIIA cat: couldn't load its face", e);
            }
        }
        return loaded;
    }

    private static float[] floats(JsonArray a) {
        float[] out = new float[a.size()];
        for (int i = 0; i < out.length; i++) out[i] = a.get(i).getAsFloat();
        return out;
    }

    // ---- drawing: triangles (or quads with a corner doubled, where only quads are drawn) ----

    private VertexConsumer vc;
    private PoseStack.Pose pose;
    private boolean tris;
    private int light, overlay;
    private final float[] s = new float[6];

    private void vertex(float x, float y, float z, float nx, float ny, float nz, float u, float v, int rgb) {
        vc.addVertex(pose, x, y, z).setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, 255).setUv(u, v).setOverlay(overlay).setLight(light)
                .setNormal(pose, nx, ny, nz);
    }

    /** A point on an eye (offset out from the head), into p: x y z nx ny nz. */
    private void on(Eye e, float eu, float ev, float off, float[] p) {
        e.at(eu, ev, p);
        p[0] += p[3] * off;
        p[1] += p[4] * off;
        p[2] += p[5] * off;
    }

    private void tri(float[] a, float au, float av, int ac, float[] b, float bu, float bv, int bc, float[] c, float cu, float cv, int cc) {
        vertex(a[0], a[1], a[2], a[3], a[4], a[5], au, av, ac);
        vertex(b[0], b[1], b[2], b[3], b[4], b[5], bu, bv, bc);
        vertex(c[0], c[1], c[2], c[3], c[4], c[5], cu, cv, cc);
        if (!tris) vertex(c[0], c[1], c[2], c[3], c[4], c[5], cu, cv, cc);
    }

    /** A grid (rows x cols points: positions xyz+normal, uv, colour): two triangles a cell. */
    private void grid(float[][] p, float[] u, float[] v, int[] col, int rows, int cols) {
        for (int r = 0; r + 1 < rows; r++) {
            for (int c = 0; c + 1 < cols; c++) {
                int a = r * cols + c, b = a + 1, d = a + cols, e = d + 1;
                tri(p[a], u[a], v[a], col[a], p[d], u[d], v[d], col[d], p[e], u[e], v[e], col[e]);
                tri(p[a], u[a], v[a], col[a], p[e], u[e], v[e], col[e], p[b], u[b], v[b], col[b]);
            }
        }
    }

    private static final int LID_COLS = 13, LID_ROWS = 6, SECTORS = 24, RINGS = 3;
    /** Its lids' fur darkened into their edge (a multiply). */
    private static final int RIM = 0x2E2824;
    private final float[][] gp = new float[(LID_ROWS + 1) * LID_COLS][6];
    private final float[] gu = new float[gp.length], gv = new float[gp.length];
    private final int[] gc = new int[gp.length];

    /**
     * Its face over its head, in the head's own space (pose: the head's): lid 0 open .. 1 shut; pupil 0 a slit .. 1 wide
     * open; whisk -1 laid back .. 1 swept forward; twitch (its whiskers quivering, 0 .. 1).
     */
    void draw(PoseStack.Pose pose, MultiBufferSource buffers, ResourceLocation texture, int light, int overlay, float lid, float pupil, float whisk,
              float twitch, float age) {
        boolean triangles = !(buffers instanceof net.minecraft.client.renderer.OutlineBufferSource)
                && !com.example.skyblocks.client.iris.IrisCompat.shaderPackInUse();
        this.vc = buffers.getBuffer(triangles ? OiiaCatMesh.Types.triangles(texture) : RenderType.entityCutoutNoCull(texture));
        this.tris = triangles;
        this.pose = pose;
        this.light = light;
        this.overlay = overlay;
        for (Eye e : eyes) {
            if (lid < 0.92F) iris(e, Mth.clamp(pupil, 0, 1), lid > 0.02F ? Mth.clamp(lid, 0, 1) : 0); // (shut: nothing of it to show)
            if (lid > 0.02F) lids(e, Mth.clamp(lid, 0, 1));
        }
        whiskers(Mth.clamp(whisk, -1, 1), twitch, age);
    }

    /** Its pupil (dark, an upright ellipse: a slit .. round) and its iris round it, from the painted iris's ring; a catchlight. */
    private void iris(Eye e, float open, float shut) {
        this.shut = shut;
        float a = Mth.lerp(open, 0.12F, 0.7F), b = Mth.lerp(open, 0.86F, 0.7F), outer = 0.94F;
        float[] centre = new float[6], p0 = new float[6], p1 = new float[6], q0 = new float[6], q1 = new float[6];
        at(e, 0, 0, 0.03F, centre);
        for (int k = 0; k < SECTORS; k++) {
            float t0 = k * Mth.TWO_PI / SECTORS, t1 = (k + 1) * Mth.TWO_PI / SECTORS;
            float c0 = Mth.cos(t0), s0 = Mth.sin(t0), c1 = Mth.cos(t1), s1 = Mth.sin(t1);
            float r0 = edge(c0, s0, a, b), r1 = edge(c1, s1, a, b);
            // (the pupil: a fan of dark)
            at(e, r0 * c0, r0 * s0, 0.03F, p0);
            at(e, r1 * c1, r1 * s1, 0.03F, p1);
            tri(centre, darkU, darkV, 0xFFFFFF, p0, darkU, darkV, 0xFFFFFF, p1, darkU, darkV, 0xFFFFFF);
            // (the iris: rings out from it, its colour taken from the painted iris, ring for ring)
            for (int ring = 0; ring < RINGS; ring++) {
                float f0 = (float) ring / RINGS, f1 = (float) (ring + 1) / RINGS;
                float ra0 = Mth.lerp(f0, r0, outer), ra1 = Mth.lerp(f1, r0, outer), rb0 = Mth.lerp(f0, r1, outer), rb1 = Mth.lerp(f1, r1, outer);
                float ua0 = Mth.lerp(f0, e.iris0, e.iris1), ua1 = Mth.lerp(f1, e.iris0, e.iris1);
                at(e, ra0 * c0, ra0 * s0, 0.03F, p0);
                at(e, ra1 * c0, ra1 * s0, 0.03F, q0);
                at(e, rb0 * c1, rb0 * s1, 0.03F, p1);
                at(e, rb1 * c1, rb1 * s1, 0.03F, q1);
                tri(p0, e.u(ua0 * c0, ua0 * s0), e.v(ua0 * c0, ua0 * s0), 0xFFFFFF, q0, e.u(ua1 * c0, ua1 * s0), e.v(ua1 * c0, ua1 * s0), 0xFFFFFF,
                        q1, e.u(ua1 * c1, ua1 * s1), e.v(ua1 * c1, ua1 * s1), 0xFFFFFF);
                tri(p0, e.u(ua0 * c0, ua0 * s0), e.v(ua0 * c0, ua0 * s0), 0xFFFFFF, q1, e.u(ua1 * c1, ua1 * s1), e.v(ua1 * c1, ua1 * s1), 0xFFFFFF,
                        p1, e.u(ua0 * c1, ua0 * s1), e.v(ua0 * c1, ua0 * s1), 0xFFFFFF);
            }
        }
        // (its catchlight, where the painted one is)
        float cx = -0.38F, cy = -0.2F, r = 0.1F;
        at(e, cx, cy, 0.034F, centre);
        for (int k = 0; k < 8; k++) {
            float t0 = k * Mth.TWO_PI / 8, t1 = (k + 1) * Mth.TWO_PI / 8;
            at(e, cx + r * Mth.cos(t0), cy + r * Mth.sin(t0), 0.034F, p0);
            at(e, cx + r * Mth.cos(t1), cy + r * Mth.sin(t1), 0.034F, p1);
            tri(centre, whiteU, whiteV, 0xFFFFFF, p0, whiteU, whiteV, 0xFFFFFF, p1, whiteU, whiteV, 0xFFFFFF);
        }
    }

    /** How far out the pupil's edge is that way (an ellipse, a across and b up). */
    private static float edge(float c, float s, float a, float b) {
        return 1.0F / Mth.sqrt((c / a) * (c / a) + (s / b) * (s / b));
    }

    /** How tall the eye's opening is at eu (half; in its radii). */
    private static float open(float eu) {
        float k = eu / 1.04F;
        return Mth.sqrt(Math.max(0.0F, 1.0F - k * k)) * 1.02F;
    }

    private float shut;

    /** A point of its iris or pupil, kept within its eye's opening between its lids (never under them, to show through). */
    private void at(Eye e, float x, float y, float off, float[] out) {
        if (shut > 0) {
            float h = open(x);
            y = Mth.clamp(y, -h * (1.0F - 0.18F * shut), h * (1.0F - 1.88F * shut));
        }
        on(e, x, y, off, out);
    }

    /** Its lids: the upper one down over it (the fur above it sliding down, stretched; its edge dark), the lower a little up. */
    private void lids(Eye e, float shut) {
        // the upper lid
        int n = 0;
        for (int r = 0; r <= LID_ROWS; r++) {
            for (int c = 0; c < LID_COLS; c++, n++) {
                float eu = Mth.lerp(c / (LID_COLS - 1.0F), -1.08F, 1.08F), h = open(eu);
                // (its fur: from just above the eye's dark outline up - stretched down over it as it closes)
                float top = h + 0.85F, fur = h + 0.38F * Math.min(1.0F, h * 2.5F), edgeAt = h - shut * 1.88F * h;
                float ev = Mth.lerp(r / (float) LID_ROWS, top, edgeAt);
                float from = top - edgeAt > 1e-4F ? top - (top - ev) * (top - Mth.lerp(Math.min(1.0F, shut * 4.0F), h, fur)) / (top - edgeAt) : ev;
                on(e, eu, ev, 0.075F, gp[n]);
                gu[n] = e.u(eu, from);
                gv[n] = e.v(eu, from);
                float k = r / (float) LID_ROWS;
                int g = (int) (255 * (1.0F - 0.1F * k * k)); // (shaded into the fold at its edge)
                gc[n] = g << 16 | g << 8 | g;
            }
        }
        grid(gp, gu, gv, gc, LID_ROWS + 1, LID_COLS);
        // its edge: a dark rim - its fur darkening into it (soft: no hairline breaking up far off), dark under
        float[] a0 = new float[6], a1 = new float[6], b0 = new float[6], b1 = new float[6], am = new float[6], bm = new float[6];
        int edge = LID_ROWS * LID_COLS; // (the lid's last row: its fur's at its edge)
        for (int c = 0; c + 1 < LID_COLS; c++) {
            float ea = Mth.lerp(c / (LID_COLS - 1.0F), -1.08F, 1.08F), eb = Mth.lerp((c + 1) / (LID_COLS - 1.0F), -1.08F, 1.08F);
            float ha = open(ea), hb = open(eb), xa = ha - shut * 1.88F * ha, xb = hb - shut * 1.88F * hb;
            float wa = 0.12F * Math.min(1.0F, ha * 3.0F), wb = 0.12F * Math.min(1.0F, hb * 3.0F);
            on(e, ea, xa + wa, 0.077F, a0);
            on(e, ea, xa, 0.077F, am);
            on(e, ea, xa - wa * 0.55F, 0.077F, a1);
            on(e, eb, xb + wb, 0.077F, b0);
            on(e, eb, xb, 0.077F, bm);
            on(e, eb, xb - wb * 0.55F, 0.077F, b1);
            float ua = gu[edge + c], va = gv[edge + c], ub = gu[edge + c + 1], vb = gv[edge + c + 1];
            tri(a0, ua, va, 0xFFFFFF, am, ua, va, RIM, bm, ub, vb, RIM);
            tri(a0, ua, va, 0xFFFFFF, bm, ub, vb, RIM, b0, ub, vb, 0xFFFFFF);
            tri(am, darkU, darkV, 0xFFFFFF, a1, darkU, darkV, 0xFFFFFF, b1, darkU, darkV, 0xFFFFFF);
            tri(am, darkU, darkV, 0xFFFFFF, b1, darkU, darkV, 0xFFFFFF, bm, darkU, darkV, 0xFFFFFF);
        }
        // the lower lid, a little up to meet it
        n = 0;
        int rows = 3;
        for (int r = 0; r <= rows; r++) {
            for (int c = 0; c < LID_COLS; c++, n++) {
                float eu = Mth.lerp(c / (LID_COLS - 1.0F), -1.08F, 1.08F), h = open(eu);
                float bottom = -h - 0.6F, fur = -h - 0.33F * Math.min(1.0F, h * 2.5F), edgeAt = -h + shut * 0.18F * h;
                float ev = Mth.lerp(r / (float) rows, bottom, edgeAt);
                float from = edgeAt - bottom > 1e-4F ? bottom + (ev - bottom) * (Mth.lerp(Math.min(1.0F, shut * 4.0F), -h, fur) - bottom) / (edgeAt - bottom) : ev;
                on(e, eu, ev, 0.072F, gp[n]);
                gu[n] = e.u(eu, from);
                gv[n] = e.v(eu, from);
                gc[n] = 0xFFFFFF;
            }
        }
        grid(gp, gu, gv, gc, rows + 1, LID_COLS);
    }

    private static final int WHISKER_SEGMENTS = 6;

    /** Its whiskers: fanned out from the pads either side of its muzzle, curving back and drooping a little at their tips. */
    private void whiskers(float whisk, float twitch, float age) {
        float[] a = new float[6], b = new float[6], c = new float[6], d = new float[6];
        for (float[] w : whiskers) {
            float side = w[3], row = w[4];
            float q = Mth.sin(age * 1.9F + row * 1.7F + side) * twitch * 0.12F;
            // (its direction: out to the side, forward or back, fanned up or down by its row)
            float dx = side * right[0] + fwd[0] * (0.18F + 0.55F * whisk + q), dz = side * right[2] + fwd[2] * (0.18F + 0.55F * whisk + q);
            float dy = 0.2F - 0.13F * row;
            float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
            dx /= len;
            dy /= len;
            dz /= len;
            float length = 8.0F - 0.5F * Math.abs(row - 1.5F);
            float px = w[0], py = w[1], pz = w[2];
            for (int k = 0; k < WHISKER_SEGMENTS; k++) {
                float t0 = (float) k / WHISKER_SEGMENTS, t1 = (float) (k + 1) / WHISKER_SEGMENTS;
                float[] p0 = point(w, dx, dy, dz, length, t0, whisk), p1 = point(w, dx, dy, dz, length, t1, whisk);
                float w0 = 0.075F * (1 - t0) + 0.014F, w1 = 0.075F * (1 - t1) + 0.014F;
                // two ribbons crossed (flat, and on edge): seen from anywhere
                ribbon(p0, p1, w0, w1, 0, 1, 0, a, b, c, d);
                ribbon(p0, p1, w0, w1, fwd[0] * side, 0, fwd[2] * side, a, b, c, d);
            }
        }
    }

    private float[] point(float[] w, float dx, float dy, float dz, float length, float t, float whisk) {
        float droop = 0.9F * t * t, back = (0.45F - 0.25F * whisk) * t * t;
        return new float[] {w[0] + dx * length * t - fwd[0] * back * length * 0.25F, w[1] + dy * length * t - droop,
                w[2] + dz * length * t - fwd[2] * back * length * 0.25F};
    }

    private void ribbon(float[] p0, float[] p1, float w0, float w1, float ox, float oy, float oz, float[] a, float[] b, float[] c, float[] d) {
        set(a, p0[0] + ox * w0, p0[1] + oy * w0, p0[2] + oz * w0);
        set(b, p0[0] - ox * w0, p0[1] - oy * w0, p0[2] - oz * w0);
        set(c, p1[0] - ox * w1, p1[1] - oy * w1, p1[2] - oz * w1);
        set(d, p1[0] + ox * w1, p1[1] + oy * w1, p1[2] + oz * w1);
        int col = 0xEAE6DC;
        tri(a, whiteU, whiteV, col, b, whiteU, whiteV, col, c, whiteU, whiteV, col);
        tri(a, whiteU, whiteV, col, c, whiteU, whiteV, col, d, whiteU, whiteV, col);
    }

    private static void set(float[] p, float x, float y, float z) {
        p[0] = x;
        p[1] = y;
        p[2] = z;
        p[3] = 0;
        p[4] = 1;
        p[5] = 0;
    }
}
