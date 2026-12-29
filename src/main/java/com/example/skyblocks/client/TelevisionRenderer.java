package com.example.skyblocks.client;

import com.example.skyblocks.TelevisionBlock;
import com.example.skyblocks.TelevisionBlockEntity;
import com.example.skyblocks.client.tv.TvPlayers;
import com.example.skyblocks.client.tv.VideoPlayer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A television wall's screen (drawn once, by its bottom left block): one dark glass across the whole wall, and on it
 * the video, as big as fits and in its own shape - or, while there's none, what it's doing (loading, why it can't play).
 */
public class TelevisionRenderer implements BlockEntityRenderer<TelevisionBlockEntity> {
    static final float FRONT = 14.0F / 16, EDGE = 1.0F / 16;
    private final Font font;

    public TelevisionRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
    }

    @Override
    public void render(TelevisionBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        BlockState st = be.getBlockState();
        if (level == null || !(st.getBlock() instanceof TelevisionBlock)) return;
        BlockPos pos = be.getBlockPos();
        if (!TelevisionBlock.isAnchor(level, pos, st.getValue(TelevisionBlock.FACING))) return; // (drawn by the wall's first one)
        com.example.skyblocks.TvWall wall = com.example.skyblocks.TvWall.of(level, pos);
        boolean on = !be.source().isEmpty();
        VideoPlayer player = on ? TvPlayers.get(be) : null; // (started whether seen or not: its sound plays on)
        if (!EntitySightCulling.inView(box(wall))) return; // (the whole wall hidden behind walls: nothing to see)
        // (a monitor on its stand: its screen starts above the stand)
        float lift = com.example.skyblocks.MonitorBlock.lift(st);
        if (!wall.curved()) {
            column(poseStack, pos, wall.columns().get(0));
            poseStack.translate(0, lift, 0);
            flat(poseStack, buffers, be, player, wall.width(), wall.height() - lift, light, true);
            float[] glow = ambient(be, player);
            if (glow != null) {
                boolean[] backed = backed(level, wall);
                for (int i = 0; i < backed.length; i++) {
                    if (backed[i]) halo(buffers, poseStack.last().pose(), 1 - i, -i, wall.height() - lift, i == 0 || !backed[i - 1], i == backed.length - 1 || !backed[i + 1], glow);
                }
            }
            poseStack.popPose();
            return;
        }
        // round corners: its glass a column at a time - and where one column's glass doesn't meet the next's (the
        // screens are thin, at the backs of their blocks), a bend of glass and case between them, curving from one
        // to the other - and everything on it drawn as if the wall were flat, bent round with it
        int n = wall.width();
        float h = wall.height() - lift;
        Matrix4f base = new Matrix4f(poseStack.last().pose()).translate(0, lift, 0);
        // (the wall's shape - each column's frame, the bends between them - worked out once, till the wall changes)
        Shape shape = SHAPES.get(be);
        if (shape == null || !shape.wall().equals(wall)) {
            SHAPES.put(be, shape = shape(pos, wall));
        }
        Matrix4f[] locals = shape.locals();
        java.util.List<Matrix4f> frames = new java.util.ArrayList<>();
        java.util.List<Float> widths = new java.util.ArrayList<>();
        java.util.List<Matrix4f> bends = new java.util.ArrayList<>();
        java.util.List<Float> bendWidths = new java.util.ArrayList<>();
        java.util.List<Bend> curves = new java.util.ArrayList<>();
        for (int i = 0; i < n; i++) {
            Matrix4f m = new Matrix4f(base).mul(locals[i]);
            frames.add(m);
            widths.add(1.0F);
            float l = i == 0 ? 1 - EDGE : 1, r = i == n - 1 ? EDGE : 0;
            rect(buffers.getBuffer(RenderType.textBackground()), m, l, EDGE, r, h - EDGE, FRONT - 0.002F, on ? 0xFF050608 : 0xFF0C0D11,
                    on ? LightTexture.FULL_BRIGHT : light);
            Bend curve = shape.curves()[i];
            if (curve != null) {
                curves.add(curve);
                for (Matrix4f[] seg : curve.pieces()) {
                    Matrix4f bm = new Matrix4f(base).mul(seg[0]);
                    float w = seg[1].m00();
                    frames.add(bm);
                    widths.add(w);
                    bends.add(bm);
                    bendWidths.add(w);
                    rect(buffers.getBuffer(RenderType.textBackground()), bm, 1, EDGE, 0, h - EDGE, FRONT - 0.002F, on ? 0xFF050608 : 0xFF0C0D11,
                            on ? LightTexture.FULL_BRIGHT : light);
                }
            }
        }
        if (!bends.isEmpty()) {
            caseOf(buffers, st, bends, bendWidths, curves, base, h, light);
        }
        if (on || MonitorGames.live(be.getBlockPos()) != null || MonitorDesk.wanted(be)) {
            float[] ws = new float[widths.size()];
            float total = 0;
            for (int i = 0; i < ws.length; i++) total += ws[i] = widths.get(i);
            CurvedBuffers bent = new CurvedBuffers(buffers, frames.toArray(new Matrix4f[0]), ws);
            flat(new PoseStack(), bent, be, player, total, h, light, false);
            bent.finish();
        }
        float[] glow = ambient(be, player);
        if (glow != null) { // (round its corners too: each column's own, on the wall behind it)
            boolean[] backed = backed(level, wall);
            for (int i = 0; i < n; i++) {
                if (backed[i]) halo(buffers, new Matrix4f(base).mul(locals[i]), 1, 0, h, i == 0 || !backed[i - 1], i == n - 1 || !backed[i + 1], glow);
            }
        }
    }

    /**
     * The bend from one column's glass (ending at a, going along da) to the next's (starting at b, going along db): a
     * curve through where the two lines meet, in a few flat pieces - each its frame (as a column's: x from 1 at its
     * start to 0, its glass at FRONT) and, in the second's m00, how wide it is.
     */
    /** A bend: its flat pieces (as below), and the curve they follow - from a, towards c, to b - in how many pieces. */
    /** A wall's shape: its columns' frames (from the anchor) and the bend after each column (null: none). */
    private record Shape(com.example.skyblocks.TvWall wall, Matrix4f[] locals, Bend[] curves) {}

    private static final java.util.Map<TelevisionBlockEntity, Shape> SHAPES = new java.util.WeakHashMap<>();

    private static Shape shape(BlockPos pos, com.example.skyblocks.TvWall wall) {
        int n = wall.width();
        Vector3f[] lefts = new Vector3f[n], rights = new Vector3f[n];
        Matrix4f[] locals = new Matrix4f[n];
        for (int i = 0; i < n; i++) {
            PoseStack ps = new PoseStack();
            column(ps, pos, wall.columns().get(i));
            locals[i] = new Matrix4f(ps.last().pose());
            lefts[i] = locals[i].transformPosition(new Vector3f(1, 0, FRONT));
            rights[i] = locals[i].transformPosition(new Vector3f(0, 0, FRONT));
        }
        Bend[] curves = new Bend[n];
        for (int i = 0; i + 1 < n; i++) {
            if (rights[i].distance(lefts[i + 1]) > 0.01F) {
                Vector3f d0 = new Vector3f(rights[i]).sub(lefts[i]).normalize(), d1 = new Vector3f(rights[i + 1]).sub(lefts[i + 1]).normalize();
                curves[i] = bend(rights[i], d0, lefts[i + 1], d1);
            }
        }
        return new Shape(wall, locals, curves);
    }

    /**
     * A bend: its flat pieces (as below), and the curve they follow - from a, towards c, to b - in how many pieces; and
     * its case's profile along it (glass, back and outwards at each of its points: caseOf).
     */
    record Bend(java.util.List<Matrix4f[]> pieces, Vector3f a, Vector3f c, Vector3f b, int segs, Vector3f[][] profile) {
        /** The point s (0-1) along it, on the glass. */
        Vector3f at(float s) {
            float r = 1 - s;
            return new Vector3f(a).mul(r * r).fma(2 * r * s, c).fma(s * s, b);
        }

        /** Out of the glass at s (level, unit). */
        Vector3f out(float s) {
            Vector3f t = new Vector3f(c).sub(a).mul(2 * (1 - s)).fma(2 * s, new Vector3f(b).sub(c));
            if (t.x * t.x + t.z * t.z < 1.0e-8F) t = new Vector3f(b).sub(a);
            float len = (float) Math.sqrt(t.x * t.x + t.z * t.z);
            return len < 1.0e-6F ? new Vector3f(0, 0, 1) : new Vector3f(-t.z / len, 0, t.x / len);
        }
    }

    private static Bend bend(Vector3f a, Vector3f da, Vector3f b, Vector3f db) {
        // (where the lines meet: a + t da = b - u db)
        float cross = da.x * db.z - da.z * db.x;
        float ex = b.x - a.x, ez = b.z - a.z;
        Vector3f c;
        float t = Math.abs(cross) < 1.0e-3F ? -1 : (ex * db.z - ez * db.x) / cross;
        float u = Math.abs(cross) < 1.0e-3F ? -1 : (da.x * ez - da.z * ex) / cross;
        int segs = 6;
        if (t <= 0 || t > 2) {
            c = new Vector3f(a).add(b).mul(0.5F); // (no corner to round: straight across)
            segs = 1;
        } else if (u <= 0.02F) {
            // (the next one's glass starts back behind where this one's line meets it - a television in the corner
            // itself: this one's glass carried on straight to that corner)
            c = new Vector3f(a).fma(t, da);
            b = c;
            segs = 1;
        } else {
            c = new Vector3f(a).fma(t, da);
        }
        java.util.List<Matrix4f[]> out = new java.util.ArrayList<>();
        Vector3f prev = new Vector3f(a);
        for (int k = 1; k <= segs; k++) {
            float s = k / (float) segs, r = 1 - s;
            Vector3f p = new Vector3f(a).mul(r * r).fma(2 * r * s, c).fma(s * s, b);
            float dx = p.x - prev.x, dz = p.z - prev.z, len = (float) Math.sqrt(dx * dx + dz * dz);
            if (len > 1.0e-4F) {
                float nx = -dz / len, nz = dx / len; // (out of the glass)
                // local x 1 -> prev, 0 -> p; z FRONT on the glass, less out of it
                Matrix4f m = new Matrix4f(prev.x - p.x, 0, prev.z - p.z, 0, 0, 1, 0, 0, -nx, 0, -nz, 0,
                        p.x + nx * FRONT, prev.y, p.z + nz * FRONT, 1);
                out.add(new Matrix4f[] {m, new Matrix4f().m00(len)});
            }
            prev = p;
        }
        Bend made = new Bend(out, new Vector3f(a), c, new Vector3f(b), segs, new Vector3f[3][]);
        int n = Math.max(1, segs) * 2;
        float depth = 15.2F / 16 - FRONT; // (the panel's depth: caseOf's)
        Vector3f[] glass = new Vector3f[n + 1], rear = new Vector3f[n + 1], outs = new Vector3f[n + 1];
        for (int k = 0; k <= n; k++) {
            float s = k / (float) n;
            glass[k] = made.at(s);
            outs[k] = made.out(s);
            rear[k] = new Vector3f(glass[k]).fma(-depth, outs[k]);
        }
        made.profile()[0] = glass;
        made.profile()[1] = rear;
        made.profile()[2] = outs;
        return made;
    }

    /** The bends' case: their frame above and below the glass, their back, their top and bottom - in the wall's case. */
    private static void caseOf(MultiBufferSource buffers, BlockState st, java.util.List<Matrix4f> bends, java.util.List<Float> widths, java.util.List<Bend> curves,
                               Matrix4f base, float h, int light) {
        int frame = st.hasProperty(TelevisionBlock.FRAME) ? st.getValue(TelevisionBlock.FRAME) : 0;
        String tex = (st.is(com.example.skyblocks.ModBlocks.GAMING_MONITOR.get()) ? "block/gaming_monitor_case" : "block/television_case") + switch (frame) {
            case 1 -> "_white";
            case 2 -> "_wood";
            case 3 -> "_retro";
            default -> "";
        };
        net.minecraft.client.renderer.texture.TextureAtlasSprite sp = net.minecraft.client.Minecraft.getInstance()
                .getTextureAtlas(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS)
                .apply(ResourceLocation.fromNamespaceAndPath("skyblocks", tex));
        VertexConsumer v = buffers.getBuffer(RenderType.entityCutoutNoCull(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS));
        float back = 15.2F / 16; // (the panel's back, at its edges)
        for (int i = 0; i < bends.size(); i++) {
            Matrix4f m = bends.get(i);
            org.joml.Matrix3f nm = new org.joml.Matrix3f(m).invert().transpose();
            // front: the frame above and below the glass
            face(v, nm, m, sp, 1, 0, FRONT - 0.001F, FRONT - 0.001F, 0, EDGE, 0, 0, -1, light);
            face(v, nm, m, sp, 1, 0, FRONT - 0.001F, FRONT - 0.001F, h - EDGE, h, 0, 0, -1, light);
        }
        // the back, top and bottom: one smooth strip along each curve - its back the glass's curve moved back by the
        // panel's depth, square to it at every point (so, round the outside of a bend, no gaps between its pieces), meeting
        // the panels' backs either side
        float depth = back - FRONT;
        for (Bend b : curves) {
            int n = Math.max(1, b.segs()) * 2;
            Vector3f[] glass = b.profile()[0], rear = b.profile()[1], outs = b.profile()[2]; // (worked out with the bend)
            org.joml.Matrix3f nb = new org.joml.Matrix3f(base).invert().transpose();
            for (int k = 0; k < n; k++) {
                float ua = sp.getU0() + (sp.getU1() - sp.getU0()) * (k / (float) n), ub = sp.getU0() + (sp.getU1() - sp.getU0()) * ((k + 1) / (float) n);
                Vector3f nBack = nb.transform(new Vector3f(outs[k]).add(outs[k + 1]).mul(-0.5F)).normalize();
                strip(v, base, rear[k], rear[k + 1], 0, h, ua, ub, sp.getV1(), sp.getV0(), nBack, light);
                Vector3f up = nb.transform(new Vector3f(0, 1, 0)).normalize(), down = new Vector3f(up).negate();
                level(v, base, glass[k], glass[k + 1], rear[k + 1], rear[k], h, ua, ub, sp.getV0(), sp.getV(2.0F / 16), up, light);
                level(v, base, rear[k], rear[k + 1], glass[k + 1], glass[k], 0, ua, ub, sp.getV0(), sp.getV(2.0F / 16), down, light);
            }
        }
    }

    /** An upright strip from p to q (points on the floor of the wall's frame), y0 up to y1. */
    private static void strip(VertexConsumer v, Matrix4f m, Vector3f p, Vector3f q, float y0, float y1, float ua, float ub, float va, float vb, Vector3f n,
                              int light) {
        vert(v, m, p.x, y0, p.z, ua, va, n, light);
        vert(v, m, q.x, y0, q.z, ub, va, n, light);
        vert(v, m, q.x, y1, q.z, ub, vb, n, light);
        vert(v, m, p.x, y1, p.z, ua, vb, n, light);
    }

    /** A level face at height y through four points (their own x and z). */
    private static void level(VertexConsumer v, Matrix4f m, Vector3f a, Vector3f b, Vector3f c, Vector3f d, float y, float ua, float ub, float va, float vb,
                              Vector3f n, int light) {
        vert(v, m, a.x, y, a.z, ua, va, n, light);
        vert(v, m, b.x, y, b.z, ub, va, n, light);
        vert(v, m, c.x, y, c.z, ub, vb, n, light);
        vert(v, m, d.x, y, d.z, ua, vb, n, light);
    }

    /** An upright face, x0 to x1 across, at depth z0 (at x0) to z1 (at x1), y0 up to y1. */
    private static void face(VertexConsumer v, org.joml.Matrix3f nm, Matrix4f m, net.minecraft.client.renderer.texture.TextureAtlasSprite sp,
                             float x0, float x1, float z0, float z1, float y0, float y1, float nx, float ny, float nz, int light) {
        Vector3f n = nm.transform(new Vector3f(nx, ny, nz)).normalize();
        float u0 = sp.getU0(), u1 = sp.getU1(), va = sp.getV(1 - y0 / Math.max(1, y1)), vb = sp.getV0();
        vert(v, m, x0, y0, z0, u0, sp.getV1(), n, light);
        vert(v, m, x1, y0, z1, u1, sp.getV1(), n, light);
        vert(v, m, x1, y1, z1, u1, vb, n, light);
        vert(v, m, x0, y1, z0, u0, vb, n, light);
    }

    /** A level face at height y, from depth za to zb, across the piece. */
    private static void faceFlat(VertexConsumer v, org.joml.Matrix3f nm, Matrix4f m, net.minecraft.client.renderer.texture.TextureAtlasSprite sp,
                                 float y, float za, float zb, float nx, float ny, float nz, int light) {
        Vector3f n = nm.transform(new Vector3f(nx, ny, nz)).normalize();
        float u0 = sp.getU0(), u1 = sp.getU1(), v0 = sp.getV0(), v1 = sp.getV(2.0F / 16);
        vert(v, m, 1, y, za, u0, v0, n, light);
        vert(v, m, 0, y, za, u1, v0, n, light);
        vert(v, m, 0, y, zb, u1, v1, n, light);
        vert(v, m, 1, y, zb, u0, v1, n, light);
    }

    private static void vert(VertexConsumer v, Matrix4f m, float x, float y, float z, float u, float vv, Vector3f n, int light) {
        v.addVertex(m, x, y, z).setColor(0xFFFFFFFF).setUv(u, vv).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(n.x, n.y, n.z);
    }

    /**
     * A gaming monitor's light: a line of colour along its bottom edge, running along it - each part as bright as its
     * band of what it plays (low at the left), softly breathing when nothing does.
     */
    private static void rgbEdge(MultiBufferSource buffers, Matrix4f m, TelevisionBlockEntity be, @org.jetbrains.annotations.Nullable VideoPlayer player, float w) {
        float t = (be.getLevel() == null ? 0 : be.getLevel().getGameTime() % 72000) / 20.0F + net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false) / 20.0F;
        float[] bands = player != null && player.state() == VideoPlayer.State.PLAYING ? player.bands() : null;
        VertexConsumer v = buffers.getBuffer(RenderType.lightning());
        int parts = Math.max(8, Math.round(w * 8));
        float y0 = 0.18F / 16, y1 = 0.82F / 16, z = FRONT - 0.003F;
        for (int i = 0; i < parts; i++) {
            float xa = 1 - EDGE * 0.5F - (w - EDGE) * i / parts, xb = 1 - EDGE * 0.5F - (w - EDGE) * (i + 1) / parts;
            float bright = bands != null ? 0.35F + 0.65F * bands[Math.min(15, i * 16 / parts)] : 0.25F + 0.15F * net.minecraft.util.Mth.sin(t * 1.5F);
            float hue = t * 0.12F - i / (float) parts * 0.6F;
            hue -= net.minecraft.util.Mth.floor(hue);
            int rgb = net.minecraft.util.Mth.hsvToRgb(hue, 0.85F, 1.0F);
            int c = 0xFF000000 | (int) ((rgb >> 16 & 255) * bright) << 16 | (int) ((rgb >> 8 & 255) * bright) << 8 | (int) ((rgb & 255) * bright);
            for (int side = 0; side < 2; side++) {
                float za = side == 0 ? z : z;
                if (side == 0) {
                    v.addVertex(m, xa, y0, za).setColor(c);
                    v.addVertex(m, xb, y0, za).setColor(c);
                    v.addVertex(m, xb, y1, za).setColor(c);
                    v.addVertex(m, xa, y1, za).setColor(c);
                } else {
                    v.addVertex(m, xa, y1, za).setColor(c);
                    v.addVertex(m, xb, y1, za).setColor(c);
                    v.addVertex(m, xb, y0, za).setColor(c);
                    v.addVertex(m, xa, y0, za).setColor(c);
                }
            }
        }
    }

    /** An arcade game played on the monitor: its picture (4:3, black round it) and, under it, the game, score, player. */
    private void gameOn(PoseStack poseStack, MultiBufferSource buffers, MonitorGames.Pic g, float left, float bottom, float right, float top) {
        Matrix4f m = poseStack.last().pose();
        float aw = left - right, ah = top - bottom;
        float strip = Math.min(ah * 0.1F, 0.3F);
        float room = ah - strip, ar = g.w / (float) Math.max(1, g.h);
        float pw = Math.min(aw, room * ar), ph = pw / ar;
        float cx = (left + right) / 2, y0 = bottom + strip + (room - ph) / 2;
        VertexConsumer v = buffers.getBuffer(RenderType.text(g.loc));
        float z = FRONT - 0.004F, x0 = cx + pw / 2, x1 = cx - pw / 2;
        v.addVertex(m, x0, y0, z).setColor(-1).setUv(0, 1).setLight(LightTexture.FULL_BRIGHT);
        v.addVertex(m, x1, y0, z).setColor(-1).setUv(1, 1).setLight(LightTexture.FULL_BRIGHT);
        v.addVertex(m, x1, y0 + ph, z).setColor(-1).setUv(1, 0).setLight(LightTexture.FULL_BRIGHT);
        v.addVertex(m, x0, y0 + ph, z).setColor(-1).setUv(0, 0).setLight(LightTexture.FULL_BRIGHT);
        String line = g.name + "   SCORE " + g.score + (g.who.isEmpty() ? "" : "   " + g.who);
        textAt(poseStack, buffers, line, cx, bottom + strip * 0.22F, strip * 0.55F, aw * 0.95F, 0xFFE9F27A, true);
    }

    /** The desktop: a wallpaper, the time along its top, four apps (the one looked at lit up), the PC's best score. */
    /** The desktop wallpaper's colour at a point (x from left, across aw; y up from bottom, through ah). */
    private static int wallAt(float left, float aw, float bottom, float ah, float x, float y) {
        float fx = net.minecraft.util.Mth.clamp((left - x) / aw, 0, 1), fy = net.minecraft.util.Mth.clamp((y - bottom) / ah, 0, 1);
        if (wallStyle != 0) return wallpaper(wallStyle, fx, fy, wallTime, wallAspect);
        int lo = MachineUi.mix(0xFF0A1630, 0xFF101C44, fx), hi = MachineUi.mix(0xFF24104A, 0xFF3A1460, fx);
        return MachineUi.mix(lo, hi, fy) & 0xFFFFFF;
    }

    /** A colour with some of another's light mixed in - solid. */
    private static int lit(int base, int light, float k) {
        return 0xFF000000 | MachineUi.mix(0xFF000000 | base, 0xFF000000 | light, k) & 0xFFFFFF;
    }

    private void desktop(PoseStack poseStack, MultiBufferSource buffers, TelevisionBlockEntity be, float left, float bottom, float right, float top) {
        Matrix4f m = poseStack.last().pose();
        float aw = left - right, ah = top - bottom;
        int full = LightTexture.FULL_BRIGHT;
        float z = FRONT - 0.003F;
        long now = System.currentTimeMillis();
        float t = (now % 600000L) / 1000.0F;
        // its wallpaper: as the PC near it has it (GamingGearBlock.WALLPAPER) - dusk, as ever, or another
        com.example.skyblocks.GamingGearBlockEntity near = MonitorDesk.pc(be.getLevel(), be.getBlockPos());
        wallStyle = near != null && near.getBlockState().hasProperty(com.example.skyblocks.GamingGearBlock.WALLPAPER)
                ? near.getBlockState().getValue(com.example.skyblocks.GamingGearBlock.WALLPAPER) : 0;
        wallTime = t;
        wallAspect = aw / Math.max(0.01F, ah);
        VertexConsumer bg = buffers.getBuffer(RenderType.textBackground());
        if (wallStyle != 0) {
            wallpaper(bg, m, wallStyle, left, bottom, aw, ah, z, t, full);
        } else {
        // dusk to night, two slow bands of light drifting across it
        bg.addVertex(m, left, bottom, z).setColor(0xFF0A1630).setLight(full);
        bg.addVertex(m, right, bottom, z).setColor(0xFF101C44).setLight(full);
        bg.addVertex(m, right, top, z).setColor(0xFF3A1460).setLight(full);
        bg.addVertex(m, left, top, z).setColor(0xFF24104A).setLight(full);
        for (int b = 0; b < 2; b++) {
            float phase = (t * (0.035F + b * 0.02F) + b * 0.4F) % 1.4F - 0.2F;
            float hue = (t * 0.01F + b * 0.35F) % 1.0F;
            int rgb = net.minecraft.util.Mth.hsvToRgb(hue, 0.7F, 1.0F);
            float xa = left - aw * phase, wdt = aw * 0.22F, slant = aw * 0.18F;
            float ya = bottom + ah * 0.12F, yb = top - ah * 0.1F, zz = z - 0.0005F - b * 0.0002F;
            // (a band fading out to each side: two quads, its middle the brightest - solid colours, the wallpaper's own
            // with the band's light mixed in, so nothing behind can show through it, shaders or not)
            float[][] halves = {{xa, xa - wdt / 2}, {xa - wdt / 2, xa - wdt}};
            float[][] glow = {{0, 0.19F}, {0.19F, 0}};
            for (int k = 0; k < 2; k++) {
                float xl = clampX(halves[k][0], left, right), xr = clampX(halves[k][1], left, right);
                float xr2 = clampX(halves[k][1] - slant, left, right), xl2 = clampX(halves[k][0] - slant, left, right);
                bg.addVertex(m, xl, ya, zz).setColor(lit(wallAt(left, aw, bottom, ah, xl, ya), rgb, glow[k][0])).setLight(full);
                bg.addVertex(m, xr, ya, zz).setColor(lit(wallAt(left, aw, bottom, ah, xr, ya), rgb, glow[k][1])).setLight(full);
                bg.addVertex(m, xr2, yb, zz).setColor(lit(wallAt(left, aw, bottom, ah, xr2, yb), rgb, glow[k][1])).setLight(full);
                bg.addVertex(m, xl2, yb, zz).setColor(lit(wallAt(left, aw, bottom, ah, xl2, yb), rgb, glow[k][0])).setLight(full);
            }
        }
        }
        // its top bar: the world's day and time at the left, the real time at the right
        float bar = Math.min(ah * 0.09F, 0.28F);
        rect(bg, m, left, top - bar, right, top, z - 0.001F, lit(wallAt(left, aw, bottom, ah, (left + right) / 2, top - bar / 2), 0x080A12, 0.69F), full);
        long dayTime = be.getLevel() == null ? 0 : be.getLevel().getDayTime();
        long day = dayTime / 24000 + 1, mins = (dayTime % 24000 * 60 / 1000 + 6 * 60) % (24 * 60);
        String game = String.format("Day %d   %02d:%02d", day, mins / 60, mins % 60);
        String real = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
        textAt(poseStack, buffers, game, left - bar * 0.4F, top - bar * 0.8F, bar * 0.55F, aw * 0.45F, 0xFFB8C2D2, false);
        float rw = font.width(real) * (bar * 0.55F / 9.0F);
        textAt(poseStack, buffers, real, right + bar * 0.4F + rw, top - bar * 0.8F, bar * 0.55F, aw * 0.3F, 0xFFFFFFFF, false);
        // its apps
        int hover = MonitorDesk.hovered(be);
        for (int i = 0; i < MonitorDesk.APPS.length; i++) {
            float[] r = MonitorDesk.tile(i, aw, ah);
            float x0 = left - r[0] * aw, x1 = left - r[2] * aw, y0 = bottom + r[1] * ah, y1 = bottom + r[3] * ah;
            float s = y1 - y0, e = s * 0.05F;
            int c = MonitorDesk.COLOURS[i];
            boolean lit = i == hover;
            bg = buffers.getBuffer(RenderType.textBackground()); // (again: the text before ended its batch)
            int under = wallAt(left, aw, bottom, ah, (x0 + x1) / 2, (y0 + y1) / 2);
            rect(bg, m, x0 + e, y0 - e, x1 - e, y1 + e, z - 0.001F, lit ? 0xFF000000 | c : lit(under, c, 0.56F), full);
            rect(bg, m, x0, y0, x1, y1, z - 0.002F, lit(under, lit ? 0x262C3C : 0x141824, lit ? 0.94F : 0.88F), full);
            icon(bg, m, i, (x0 + x1) / 2, y0 + s * 0.58F, s * 0.34F, z - 0.003F, c);
            textAt(poseStack, buffers, MonitorDesk.APPS[i], (x0 + x1) / 2, y0 + s * 0.1F, s * 0.14F, s * 0.9F, lit ? 0xFFFFFFFF : 0xFFD0D8E8, true);
        }
        // the PC's best score, and a hint
        com.example.skyblocks.GamingGearBlockEntity pc = MonitorDesk.pc(be.getLevel(), be.getBlockPos());
        String best = pc == null ? "" : pc.bestLine();
        String hint = hover >= 0 ? "Right-click to open " + MonitorDesk.APPS[hover] : "Right-click an app";
        textAt(poseStack, buffers, hint + (best.isEmpty() ? "" : "     " + best), (left + right) / 2, bottom + ah * 0.06F, bar * 0.5F, aw * 0.9F, 0xFF8A96AA, true);
    }

    // ---- the other wallpapers: each its colour at every point (drawn as a fine grid of solid colours - nothing behind shows
    // through, shaders or not), and what's drawn over it ----

    /** (The wallpaper being drawn: which, its time and its shape - for wallAt, the top bar and the apps over it.) */
    private static int wallStyle;
    private static float wallTime, wallAspect = 16 / 9.0F;
    private static final int GX = 32, GY = 18;
    private static final int[] GRID = new int[(GX + 1) * (GY + 1)];

    /** A wallpaper's colour (RGB) at a point: fx from its left, fy up from its bottom (0-1), its time, its width over height. */
    private static int wallpaper(int style, float fx, float fy, float t, float aspect) {
        return switch (style) {
            case 1 -> { // aurora: a night sky, curtains of green to violet light rippling across it
                int base = MachineUi.mix(0xFF050B1A, 0xFF0E1C38, fy);
                float h = 0.56F + 0.1F * Mth.sin(fx * 5.0F + t * 0.25F) + 0.05F * Mth.sin(fx * 11.0F - t * 0.4F);
                float d = fy - h;
                float k = d > 0 ? (float) Math.exp(-d / 0.2F) : (float) Math.exp(-(d / 0.045F) * (d / 0.045F));
                k *= 0.55F + 0.45F * Mth.sin(fx * 23.0F + t * 0.8F) * Mth.sin(fx * 7.0F - t * 0.3F);
                int col = MachineUi.mix(0xFF38F5A8, 0xFF8E5CFF, Mth.clamp(d * 3.0F + 0.25F, 0, 1));
                yield MachineUi.mix(base, col, Mth.clamp(k * 0.85F, 0, 1)) & 0xFFFFFF;
            }
            case 2 -> { // synthwave: a pink-to-violet sky over a dark plain (its sun and grid drawn over it)
                float hz = 0.42F;
                if (fy >= hz) yield MachineUi.mix(0xFFFF4FA0, 0xFF1A0B3A, (float) Math.pow((fy - hz) / (1 - hz), 0.55)) & 0xFFFFFF;
                yield MachineUi.mix(0xFF0E0422, 0xFF2A0A48, (float) Math.pow(fy / hz, 3.0)) & 0xFFFFFF;
            }
            case 3 -> { // starfield: deep space, a faint violet haze drifting (its stars drawn over it)
                int base = MachineUi.mix(0xFF02030A, 0xFF070B1E, fy);
                float haze = 0.5F + 0.5F * Mth.sin(fx * 3.1F + fy * 2.3F + t * 0.05F) * Mth.sin(fy * 4.2F - fx * 1.7F - t * 0.03F);
                yield MachineUi.mix(base, 0xFF2A1450, haze * 0.35F) & 0xFFFFFF;
            }
            default -> { // ocean: a warm sky down to the horizon, the sea under it shimmering, the sun's road across it
                float hz = 0.48F;
                float sx = (fx - 0.5F) * aspect, sy = fy - 0.6F;
                float sun = (float) Math.exp(-(sx * sx + sy * sy) / 0.012F);
                if (fy >= hz) {
                    int sky = MachineUi.mix(0xFFF6B38A, 0xFF3A6FB8, (float) Math.pow((fy - hz) / (1 - hz), 0.7));
                    yield MachineUi.mix(sky, 0xFFFFF0C8, Mth.clamp(sun * 1.4F, 0, 1)) & 0xFFFFFF;
                }
                float depth = (hz - fy) / hz;
                int sea = MachineUi.mix(0xFF3A6FA8, 0xFF0A1E3E, (float) Math.pow(depth, 0.6));
                float shimmer = 0.5F + 0.5F * Mth.sin(fx * 40.0F / (0.3F + depth) + t * 1.6F) * Mth.sin(fy * 70.0F + t * 0.9F);
                float road = (float) Math.exp(-((fx - 0.5F) / (0.04F + 0.18F * depth)) * ((fx - 0.5F) / (0.04F + 0.18F * depth))) * (1.0F - depth * 0.7F);
                yield MachineUi.mix(sea, 0xFFFFD9A0, Mth.clamp(road * (0.35F + 0.65F * shimmer), 0, 1)) & 0xFFFFFF;
            }
        };
    }

    /** One of the other wallpapers, filling the screen from left/bottom, aw by ah, at depth z - and what's drawn over it. */
    private static void wallpaper(VertexConsumer bg, Matrix4f m, int style, float left, float bottom, float aw, float ah, float z, float t, int full) {
        float aspect = aw / Math.max(0.01F, ah);
        for (int j = 0; j <= GY; j++) {
            for (int i = 0; i <= GX; i++) GRID[j * (GX + 1) + i] = 0xFF000000 | wallpaper(style, i / (float) GX, j / (float) GY, t, aspect);
        }
        for (int j = 0; j < GY; j++) {
            float y0 = bottom + ah * j / GY, y1 = bottom + ah * (j + 1) / GY;
            for (int i = 0; i < GX; i++) {
                float x0 = left - aw * i / GX, x1 = left - aw * (i + 1) / GX;
                bg.addVertex(m, x0, y0, z).setColor(GRID[j * (GX + 1) + i]).setLight(full);
                bg.addVertex(m, x1, y0, z).setColor(GRID[j * (GX + 1) + i + 1]).setLight(full);
                bg.addVertex(m, x1, y1, z).setColor(GRID[(j + 1) * (GX + 1) + i + 1]).setLight(full);
                bg.addVertex(m, x0, y1, z).setColor(GRID[(j + 1) * (GX + 1) + i]).setLight(full);
            }
        }
        float zz = z - 0.0005F;
        if (style == 1) { // (the aurora's stars, twinkling, above the light)
            for (int s = 0; s < 40; s++) {
                float fx = hash(s * 3 + 1), fy = 0.55F + 0.45F * hash(s * 3 + 2), tw = 0.5F + 0.5F * Mth.sin(t * (1.0F + hash(s * 3 + 3) * 2.0F) + s);
                star(bg, m, left, bottom, aw, ah, fx, fy, ah * 0.006F, MachineUi.mix(wallpaper(1, fx, fy, t, aspect) | 0xFF000000, 0xFFFFFFFF, 0.35F + 0.5F * tw), zz, full);
            }
        } else if (style == 2) { // (the sun, sliced near its foot; the grid running towards you)
            float hz = 0.42F, r = 0.22F, cy = 0.62F;
            int slices = 24;
            for (int k = 0; k < slices; k++) {
                float a = -1 + 2.0F * k / slices, b = -1 + 2.0F * (k + 1) / slices;
                if (a < -0.1F && (k % 3) == 0) continue; // (its slits, low down)
                float mid = (a + b) / 2, half = (float) Math.sqrt(Math.max(0, 1 - mid * mid)) * r / aspect;
                int c = MachineUi.mix(0xFFFF3E8A, 0xFFFFE45C, (mid + 1) / 2);
                float ya = bottom + ah * (cy + a * r), yb = bottom + ah * (cy + b * r);
                rect(bg, m, left - aw * (0.5F - half), ya, left - aw * (0.5F + half), yb, zz, c, full);
            }
            int lines = 9;
            float scroll = (t * 0.25F) % 1.0F;
            for (int k = 0; k < lines; k++) { // (across: closer together towards the horizon, coming on)
                float d = (k + 1 - scroll) / lines, fy = hz * (1 - (float) Math.sqrt(d));
                float th = ah * (0.004F + 0.007F * (1 - fy / hz));
                int c = MachineUi.mix(0xFF2A0A48, 0xFFFF3CCB, 1 - fy / hz * 0.7F);
                rect(bg, m, left, bottom + ah * fy - th, left - aw, bottom + ah * fy + th, zz, c, full);
            }
            for (int k = -8; k <= 8; k++) { // (along: from the horizon's middle out to the bottom edge)
                float bx = 0.5F + k * 0.16F, w = 0.007F;
                // (clipped to the screen's sides: where it leaves them)
                float yEnd = 0.0F, xEnd = bx;
                if (bx < 0 || bx > 1) {
                    float edge = bx < 0 ? 0 : 1;
                    float s = (edge - 0.5F) / (bx - 0.5F);
                    xEnd = edge;
                    yEnd = hz * (1 - s);
                }
                float xa = left - aw * 0.5F, ya = bottom + ah * hz, xb = left - aw * xEnd, yb = bottom + ah * yEnd;
                int c = 0xFFFF3CCB;
                bg.addVertex(m, xa - aw * w * 0.3F, ya, zz).setColor(MachineUi.mix(0xFF2A0A48, c, 0.3F)).setLight(full);
                bg.addVertex(m, xa + aw * w * 0.3F, ya, zz).setColor(MachineUi.mix(0xFF2A0A48, c, 0.3F)).setLight(full);
                bg.addVertex(m, xb + aw * w, yb, zz).setColor(c).setLight(full);
                bg.addVertex(m, xb - aw * w, yb, zz).setColor(c).setLight(full);
            }
        } else if (style == 3) { // (stars rushing out from the middle, growing and brightening as they come)
            for (int s = 0; s < 90; s++) {
                float a = hash(s * 2 + 1) * Mth.TWO_PI, speed = 0.05F + 0.12F * hash(s * 2 + 2);
                float d = (t * speed + hash(s * 5 + 7)) % 1.0F, rr = d * d * 0.8F;
                float fx = 0.5F + Mth.cos(a) * rr / aspect * 1.4F, fy = 0.5F + Mth.sin(a) * rr;
                if (fx < 0.01F || fx > 0.99F || fy < 0.01F || fy > 0.99F) continue;
                star(bg, m, left, bottom, aw, ah, fx, fy, ah * (0.002F + 0.01F * d), MachineUi.mix(0xFF2A3050, 0xFFFFFFFF, Math.min(1, d * 1.6F)), zz, full);
            }
        }
    }

    /** A star: a little square of light, centred at (fx, fy). */
    private static void star(VertexConsumer v, Matrix4f m, float left, float bottom, float aw, float ah, float fx, float fy, float s, int c, float z, int full) {
        float x = left - aw * fx, y = bottom + ah * fy;
        rect(v, m, x + s, y - s, x - s, y + s, z, c, full);
    }

    /** A number from 0 to 1, the same for the same n (where a star is). */
    private static float hash(int n) {
        int h = n * 0x27D4EB2D;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }

    private static float clampX(float x, float left, float right) {
        return Math.max(right, Math.min(left, x));
    }

    /** An app's picture: a play mark, a note, a game pad, sliders - centred at cx, cy, about s across. */
    private static void icon(VertexConsumer v, Matrix4f m, int app, float cx, float cy, float s, float z, int c) {
        int full = LightTexture.FULL_BRIGHT;
        switch (app) {
            case 0 -> { // (a play mark in a rounded box)
                rect(v, m, cx + s * 0.6F, cy - s * 0.42F, cx - s * 0.6F, cy + s * 0.42F, z, c, full);
                int w = 0xFFFFFFFF;
                v.addVertex(m, cx + s * 0.18F, cy - s * 0.22F, z - 0.0005F).setColor(w).setLight(full);
                v.addVertex(m, cx - s * 0.26F, cy, z - 0.0005F).setColor(w).setLight(full);
                v.addVertex(m, cx - s * 0.26F, cy, z - 0.0005F).setColor(w).setLight(full);
                v.addVertex(m, cx + s * 0.18F, cy + s * 0.22F, z - 0.0005F).setColor(w).setLight(full);
            }
            case 1 -> { // (a note: two heads, their stems, the beam)
                rect(v, m, cx + s * 0.42F, cy - s * 0.5F, cx + s * 0.08F, cy - s * 0.24F, z, c, full);
                rect(v, m, cx - s * 0.12F, cy - s * 0.4F, cx - s * 0.46F, cy - s * 0.14F, z, c, full);
                rect(v, m, cx + s * 0.12F, cy - s * 0.4F, cx + s * 0.04F, cy + s * 0.42F, z, c, full);
                rect(v, m, cx - s * 0.38F, cy - s * 0.3F, cx - s * 0.46F, cy + s * 0.52F, z, c, full);
                rect(v, m, cx + s * 0.12F, cy + s * 0.3F, cx - s * 0.46F, cy + s * 0.52F, z, c, full);
            }
            case 2 -> { // (a game pad: its body, a cross, two buttons)
                rect(v, m, cx + s * 0.62F, cy - s * 0.3F, cx - s * 0.62F, cy + s * 0.3F, z, c, full);
                int d = 0xFF141824;
                rect(v, m, cx + s * 0.42F, cy - s * 0.05F, cx + s * 0.18F, cy + s * 0.05F, z - 0.0005F, d, full);
                rect(v, m, cx + s * 0.35F, cy - s * 0.17F, cx + s * 0.25F, cy + s * 0.17F, z - 0.0005F, d, full);
                rect(v, m, cx - s * 0.2F, cy - s * 0.12F, cx - s * 0.3F, cy - s * 0.02F, z - 0.0005F, d, full);
                rect(v, m, cx - s * 0.36F, cy + s * 0.02F, cx - s * 0.46F, cy + s * 0.12F, z - 0.0005F, d, full);
            }
            default -> { // (three sliders)
                for (int k = 0; k < 3; k++) {
                    float y = cy + s * (0.36F - k * 0.36F), kx = cx + s * (0.3F - k * 0.25F);
                    rect(v, m, cx + s * 0.55F, y - s * 0.04F, cx - s * 0.55F, y + s * 0.04F, z, (c & 0xFFFFFF) | 0x80000000, full);
                    rect(v, m, kx + s * 0.1F, y - s * 0.13F, kx - s * 0.1F, y + s * 0.13F, z - 0.0005F, c, full);
                }
            }
        }
    }

    /** Where each column of a wall starts along it, unrolled (bends between them counted); its last: the whole width. */
    static float[] starts(BlockPos anchor, com.example.skyblocks.TvWall wall) {
        int n = wall.width();
        Vector3f[] lefts = new Vector3f[n], rights = new Vector3f[n];
        for (int i = 0; i < n; i++) {
            PoseStack ps = new PoseStack();
            column(ps, anchor, wall.columns().get(i));
            Matrix4f m = ps.last().pose();
            lefts[i] = m.transformPosition(new Vector3f(1, 0, FRONT));
            rights[i] = m.transformPosition(new Vector3f(0, 0, FRONT));
        }
        float[] out = new float[n + 1];
        float s = 0;
        for (int i = 0; i < n; i++) {
            out[i] = s;
            s += 1;
            if (i + 1 < n && rights[i].distance(lefts[i + 1]) > 0.01F) {
                Vector3f d0 = new Vector3f(rights[i]).sub(lefts[i]).normalize(), d1 = new Vector3f(rights[i + 1]).sub(lefts[i + 1]).normalize();
                for (Matrix4f[] seg : bend(rights[i], d0, lefts[i + 1], d1).pieces()) s += seg[1].m00();
            }
        }
        out[n] = s;
        return out;
    }

    /** How far across a column (its frame's x: 1 at its left, 0 at its right) a point in the world is. */
    static float across(BlockPos anchor, com.example.skyblocks.TvWall.Column c, net.minecraft.world.phys.Vec3 at) {
        PoseStack ps = new PoseStack();
        column(ps, anchor, c);
        Matrix4f inv = new Matrix4f(ps.last().pose()).invert();
        return inv.transformPosition(new Vector3f((float) (at.x - anchor.getX()), (float) (at.y - anchor.getY()), (float) (at.z - anchor.getZ()))).x;
    }

    /** Into a column's frame (pushed): x from 1 (its left, as you look at it) to 0, y from its bottom up, its front at FRONT. */
    private static void column(PoseStack poseStack, BlockPos anchor, com.example.skyblocks.TvWall.Column c) {
        poseStack.pushPose();
        poseStack.translate(c.bottom().getX() - anchor.getX(), c.bottom().getY() - anchor.getY(), c.bottom().getZ() - anchor.getZ());
        poseStack.translate(0.5F, 0.0F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-(c.facing().toYRot() + 180.0F))); // (as the model's turned: its front to the north)
        poseStack.translate(-0.5F, 0.0F, -0.5F);
    }

    /** A flat stretch w wide and h tall from the frame's column (x from 1 - w to 1): its glass (if asked) and what's on it. */
    private void flat(PoseStack poseStack, MultiBufferSource buffers, TelevisionBlockEntity be, VideoPlayer player, float w, float h, int light, boolean glassToo) {
        Matrix4f m = poseStack.last().pose();
        float left = 1 - EDGE, right = 1 - w + EDGE, bottom = EDGE, top = h - EDGE;
        boolean on = !be.source().isEmpty();
        MonitorGames.Pic game = MonitorGames.live(be.getBlockPos());
        boolean desk = !on && game == null && MonitorDesk.wanted(be);
        boolean lit = on || game != null || desk;
        if (be.getBlockState().is(com.example.skyblocks.ModBlocks.GAMING_MONITOR.get())) {
            rgbEdge(buffers, m, be, player, w);
        }
        if (glassToo) {
            VertexConsumer glass = buffers.getBuffer(RenderType.textBackground());
            int g = lit ? 0xFF050608 : 0xFF0C0D11;
            rect(glass, m, left, bottom, right, top, FRONT - 0.002F, g, lit ? LightTexture.FULL_BRIGHT : light);
            if (!lit) {
                // (off: a faint sheen across the glass)
                float sx = left - (left - right) * 0.18F, ex = left - (left - right) * 0.42F;
                sheen(glass, m, sx, ex, bottom, top, FRONT - 0.003F, light);
                return;
            }
        }
        if (game != null) {
            gameOn(poseStack, buffers, game, left, bottom, right, top);
            return;
        }
        if (desk) {
            desktop(poseStack, buffers, be, left, bottom, right, top);
            return;
        }
        if (!on) return;
        float cx = 1 - w / 2.0F, cy = h / 2.0F, aw = w - 2 * EDGE, ah = h - 2 * EDGE;
        if (player != null && player.music() != null && player.state() != VideoPlayer.State.ERROR) {
            music(poseStack, buffers, player, player.music(), left, bottom, right, top);
        } else if (player != null && player.hasPicture()) {
            float ar = player.pictureWidth() / (float) Math.max(1, player.pictureHeight());
            float pw = Math.min(aw, ah * ar), ph = pw / ar;
            float x0 = cx + pw / 2, x1 = cx - pw / 2, y0 = cy - ph / 2, y1 = cy + ph / 2, z = FRONT - 0.004F;
            // (its newest frame uploaded now that it's drawn, its smaller copies made if it's seen small)
            VertexConsumer v = buffers.getBuffer(RenderType.text(player.textureFor(m, new float[] {x0, y0, z, x1, y0, z, x1, y1, z, x0, y1, z})));
            int c = player.state() == VideoPlayer.State.PAUSED || player.state() == VideoPlayer.State.ENDED ? 0xFFB8B8B8 : 0xFFFFFFFF;
            v.addVertex(m, x0, y0, z).setColor(c).setUv(0, 1).setLight(LightTexture.FULL_BRIGHT);
            v.addVertex(m, x1, y0, z).setColor(c).setUv(1, 1).setLight(LightTexture.FULL_BRIGHT);
            v.addVertex(m, x1, y1, z).setColor(c).setUv(1, 0).setLight(LightTexture.FULL_BRIGHT);
            v.addVertex(m, x0, y1, z).setColor(c).setUv(0, 0).setLight(LightTexture.FULL_BRIGHT);
            if (player.state() == VideoPlayer.State.PAUSED) {
                pauseMark(buffers.getBuffer(RenderType.textBackground()), m, cx, cy, Math.min(pw, ph) * 0.12F, FRONT - 0.006F);
            }
        } else {
            String line, sub = "";
            int colour = 0xFFB8C2D2;
            if (player == null) {
                line = "Starting...";
            } else if (player.state() == VideoPlayer.State.ERROR) {
                line = "Can't play this";
                sub = player.error();
                colour = 0xFFFF8A7A;
            } else {
                int dots = (int) (System.currentTimeMillis() / 400 % 4);
                line = "Loading" + ".".repeat(dots);
                sub = player.title();
            }
            float hgt = Math.min(ah * 0.09F, aw * 0.06F);
            text(poseStack, buffers, line, cx, cy + hgt * 0.2F, aw * 0.9F, hgt, colour);
            if (!sub.isEmpty()) {
                text(poseStack, buffers, sub, cx, cy - hgt * 1.3F, aw * 0.9F, hgt * 0.6F, 0xFF8A96AA);
            }
        }
    }

    /**
     * A song (YouTube Music): the background in its cover's colour, the cover on the left with its title and artist
     * under it, and its words on the right - the line being sung bright in the middle, the ones before and after it
     * fading, moving up as it goes on - and how far along it is, along the bottom.
     */
    private void music(PoseStack poseStack, MultiBufferSource buffers, VideoPlayer player, com.example.skyblocks.client.tv.Music m,
                       float left, float bottom, float right, float top) {
        Matrix4f mat = poseStack.last().pose();
        float aw = left - right, ah = top - bottom;
        int base = m.colour;
        VertexConsumer bg = buffers.getBuffer(RenderType.textBackground());
        int hi = 0xFF000000 | MachineUi.shade(base, 0.55F) & 0xFFFFFF, lo = 0xFF000000 | MachineUi.shade(base, 0.28F) & 0xFFFFFF;
        float z = FRONT - 0.003F;
        bg.addVertex(mat, left, bottom, z).setColor(lo).setLight(LightTexture.FULL_BRIGHT);
        bg.addVertex(mat, right, bottom, z).setColor(lo).setLight(LightTexture.FULL_BRIGHT);
        bg.addVertex(mat, right, top, z).setColor(hi).setLight(LightTexture.FULL_BRIGHT);
        bg.addVertex(mat, left, top, z).setColor(hi).setLight(LightTexture.FULL_BRIGHT);
        // its progress, along the bottom
        long dur = player.duration();
        float f = dur > 0 ? Math.min(1.0F, player.position() / (float) dur) : 0;
        float by = bottom + ah * 0.03F, bh = Math.max(0.01F, ah * 0.008F);
        rect(bg, mat, left - aw * 0.04F, by, right + aw * 0.04F, by + bh, z - 0.0005F, 0x40FFFFFF, LightTexture.FULL_BRIGHT);
        rect(bg, mat, left - aw * 0.04F, by, left - aw * 0.04F - aw * 0.92F * f, by + bh, z - 0.001F, 0xE6FFFFFF, LightTexture.FULL_BRIGHT);

        // the cover
        float cs = Math.min(ah * 0.6F, aw * 0.34F);
        float cx0 = left - aw * 0.07F, cx1 = cx0 - cs;
        float cyTop = bottom + ah * 0.5F + cs * 0.55F, cyBottom = cyTop - cs;
        ResourceLocation cover = player.cover();
        if (cover != null) {
            VertexConsumer v = buffers.getBuffer(RenderType.text(cover));
            float cz = FRONT - 0.0045F;
            v.addVertex(mat, cx0, cyBottom, cz).setColor(0xFFFFFFFF).setUv(0, 1).setLight(LightTexture.FULL_BRIGHT);
            v.addVertex(mat, cx1, cyBottom, cz).setColor(0xFFFFFFFF).setUv(1, 1).setLight(LightTexture.FULL_BRIGHT);
            v.addVertex(mat, cx1, cyTop, cz).setColor(0xFFFFFFFF).setUv(1, 0).setLight(LightTexture.FULL_BRIGHT);
            v.addVertex(mat, cx0, cyTop, cz).setColor(0xFFFFFFFF).setUv(0, 0).setLight(LightTexture.FULL_BRIGHT);
        } else {
            VertexConsumer v = buffers.getBuffer(RenderType.textBackground());
            rect(v, mat, cx0, cyBottom, cx1, cyTop, FRONT - 0.0045F, 0xFF000000 | MachineUi.shade(base, 0.8F) & 0xFFFFFF, LightTexture.FULL_BRIGHT);
            textAt(poseStack, buffers, "\u266B", cx0 - cs / 2, cyBottom + cs * 0.3F, cs * 0.4F, cs, 0x80FFFFFF, true);
        }
        float th = Math.min(ah * 0.055F, aw * 0.03F);
        textAt(poseStack, buffers, m.title, cx0, cyBottom - th * 1.9F, th, cs * 1.6F, 0xFFFFFFFF, false);
        textAt(poseStack, buffers, m.artist, cx0, cyBottom - th * 3.3F, th * 0.85F, cs * 1.6F, 0xB4FFFFFF, false);

        // its words
        float lx = left - aw * 0.47F, room = aw * 0.48F, mid = bottom + ah * 0.52F;
        float lh = Math.min(ah * 0.11F, aw * 0.06F), lt = lh * 0.55F;
        java.util.List<com.example.skyblocks.client.tv.Music.Line> lines = m.lyrics;
        if (lines == null || lines.isEmpty()) {
            textAt(poseStack, buffers, lines == null ? "Looking for the lyrics..." : "No lyrics found", lx, mid, lt * 0.8F, room, 0x80FFFFFF, false);
            return;
        }
        long pos = player.position();
        float at;
        if (m.timed) {
            int ci = -1;
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).ms() <= pos) ci = i;
            }
            at = ci;
            if (ci + 1 < lines.size()) {
                long next = lines.get(ci + 1).ms();
                float k = Math.max(0.0F, Math.min(1.0F, (pos - (next - 300)) / 300.0F)); // (moving up just before the next line)
                at += k * k * (3 - 2 * k);
            }
        } else {
            at = dur > 0 ? f * lines.size() - 1.5F : 0;
        }
        int now = Math.round(at);
        for (int k = (int) Math.floor(at) - 3; k <= (int) Math.ceil(at) + 5; k++) {
            if (k < 0 || k >= lines.size()) continue;
            float y = mid - (k - at) * lh;
            if (y < bottom + ah * 0.08F || y > top - lh * 0.6F) continue;
            String text = lines.get(k).text();
            if (text.isEmpty()) text = "\u266A";
            float d = Math.abs(k - at);
            int alpha = k == now && m.timed ? 0xFF : Math.max(0x18, (int) (0x78 - d * 0x16));
            textAt(poseStack, buffers, text, lx, y, lt, room, alpha << 24 | 0xFFFFFF, false);
        }
    }

    /** A line of text: its left edge (or its middle) at x, its foot at y, this tall unless too wide for the room. */
    private void textAt(PoseStack poseStack, MultiBufferSource buffers, String line, float x, float y, float height, float room, int colour, boolean centred) {
        float scale = height / 9.0F;
        if (font.width(line) * scale > room) scale = room / Math.max(1, font.width(line));
        poseStack.pushPose();
        poseStack.translate(x, y + 9 * scale, FRONT - 0.006F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        poseStack.scale(scale, -scale, scale);
        font.drawInBatch(line, centred ? -font.width(line) / 2.0F : 0.0F, 0.0F, colour, false, poseStack.last().pose(), buffers,
                Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        poseStack.popPose();
    }

    private static void rect(VertexConsumer v, Matrix4f m, float x0, float y0, float x1, float y1, float z, int c, int light) {
        v.addVertex(m, x0, y0, z).setColor(c).setLight(light);
        v.addVertex(m, x1, y0, z).setColor(c).setLight(light);
        v.addVertex(m, x1, y1, z).setColor(c).setLight(light);
        v.addVertex(m, x0, y1, z).setColor(c).setLight(light);
    }

    private static void sheen(VertexConsumer v, Matrix4f m, float xa, float xb, float y0, float y1, float z, int light) {
        float slant = (y1 - y0) * 0.35F, wdt = (xa - xb);
        int c = 0x10FFFFFF;
        v.addVertex(m, xa, y0, z).setColor(c).setLight(light);
        v.addVertex(m, xa - wdt * 0.35F, y0, z).setColor(c).setLight(light);
        v.addVertex(m, xb - slant * 0.2F, y1, z).setColor(c).setLight(light);
        v.addVertex(m, xb + wdt * 0.25F, y1, z).setColor(c).setLight(light);
    }

    /** Two bars in the middle: paused. */
    private static void pauseMark(VertexConsumer v, Matrix4f m, float cx, float cy, float s, float z) {
        int c = 0xC0FFFFFF;
        rect(v, m, cx + s * 0.55F, cy - s * 0.6F, cx + s * 0.2F, cy + s * 0.6F, z, c, LightTexture.FULL_BRIGHT);
        rect(v, m, cx - s * 0.2F, cy - s * 0.6F, cx - s * 0.55F, cy + s * 0.6F, z, c, LightTexture.FULL_BRIGHT);
    }

    private void text(PoseStack poseStack, MultiBufferSource buffers, String line, float x, float y, float room, float height, int colour) {
        float scale = height / 9.0F;
        if (font.width(line) * scale > room) scale = room / Math.max(1, font.width(line));
        poseStack.pushPose();
        poseStack.translate(x, y + 9 * scale, FRONT - 0.006F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        poseStack.scale(scale, -scale, scale);
        font.drawInBatch(line, -font.width(line) / 2.0F, 0.0F, colour, false, poseStack.last().pose(), buffers,
                Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        poseStack.popPose();
    }

    // ---- the ambient glow: a soft light on the wall round the screen, in the colour of what's playing ----

    private static final java.util.Map<TelevisionBlockEntity, float[]> GLOWS = new java.util.WeakHashMap<>();
    /** How far the glow reaches out from the screen's edges (blocks). */
    private static final float HALO = 0.75F;

    /** Its glow now (r, g, b, how strong; eased towards the picture's colour), or null if none. */
    @org.jetbrains.annotations.Nullable
    private static float[] ambient(TelevisionBlockEntity be, @org.jetbrains.annotations.Nullable VideoPlayer player) {
        boolean showing = be.ambient() && player != null && player.hasPicture() && player.music() == null
                && (player.state() == VideoPlayer.State.PLAYING || player.state() == VideoPlayer.State.PAUSED);
        float[] g = GLOWS.get(be);
        if (!showing && g == null) return null;
        if (g == null) GLOWS.put(be, g = new float[] {0, 0, 0, 0, System.nanoTime()});
        long now = System.nanoTime();
        float dt = Math.min(0.25F, Math.max(0, (now - g[4]) / 1.0e9F));
        g[4] = now;
        int c = showing ? player.ambient() : 0;
        float want = !showing ? 0 : player.state() == VideoPlayer.State.PLAYING ? 0.5F : 0.22F, k = 1 - (float) Math.exp(-dt * 5);
        g[0] += (((c >> 16) & 255) / 255.0F - g[0]) * k;
        g[1] += (((c >> 8) & 255) / 255.0F - g[1]) * k;
        g[2] += ((c & 255) / 255.0F - g[2]) * k;
        g[3] += (want - g[3]) * (1 - (float) Math.exp(-dt * 3));
        if (!showing && g[3] < 0.01F) {
            GLOWS.remove(be);
            return null;
        }
        return g;
    }

    /** Which of its columns have a wall right behind them (the glow needs one to fall on). */
    private static boolean[] backed(Level level, com.example.skyblocks.TvWall wall) {
        boolean[] b = new boolean[wall.width()];
        for (int i = 0; i < b.length; i++) {
            com.example.skyblocks.TvWall.Column c = wall.columns().get(i);
            BlockPos behind = c.bottom().relative(c.facing().getOpposite());
            b[i] = level.getBlockState(behind).isFaceSturdy(level, behind, c.facing());
        }
        return b;
    }

    /**
     * The glow on the wall round one column (x from xl down to xr, y 0 to h, in a column's frame): soft strips fading
     * out from its top and bottom edges, and from its sides where they're the end of the lit wall.
     */
    private static void halo(MultiBufferSource buffers, Matrix4f m, float xl, float xr, float h, boolean leftEnd, boolean rightEnd, float[] g) {
        VertexConsumer v = buffers.getBuffer(RenderType.lightning());
        float z = 1.0F - 0.004F, a = g[3], ol = leftEnd ? xl + HALO : xl, or = rightEnd ? xr - HALO : xr;
        // top and bottom (out to the corners at the ends)
        glowQuad(v, m, xl, h, xr, h, or, h + HALO, ol, h + HALO, z, g, a);
        glowQuad(v, m, xr, 0, xl, 0, ol, -HALO, or, -HALO, z, g, a);
        if (leftEnd) glowQuad(v, m, xl, 0, xl, h, xl + HALO, h + HALO, xl + HALO, -HALO, z, g, a);
        if (rightEnd) glowQuad(v, m, xr, h, xr, 0, xr - HALO, -HALO, xr - HALO, h + HALO, z, g, a);
    }

    /** A quad from an inner edge (a, b: glowing) to an outer one (c, d: dark), facing out from the wall both ways. */
    private static void glowQuad(VertexConsumer v, Matrix4f m, float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy, float z, float[] g, float a) {
        float r = g[0] * a, gg = g[1] * a, b = g[2] * a;
        v.addVertex(m, ax, ay, z).setColor(r, gg, b, 1.0F);
        v.addVertex(m, bx, by, z).setColor(r, gg, b, 1.0F);
        v.addVertex(m, cx, cy, z).setColor(0, 0, 0, 1.0F);
        v.addVertex(m, dx, dy, z).setColor(0, 0, 0, 1.0F);
        v.addVertex(m, dx, dy, z).setColor(0, 0, 0, 1.0F);
        v.addVertex(m, cx, cy, z).setColor(0, 0, 0, 1.0F);
        v.addVertex(m, bx, by, z).setColor(r, gg, b, 1.0F);
        v.addVertex(m, ax, ay, z).setColor(r, gg, b, 1.0F);
    }

    /** Where a wall is: all its columns, all its height. */
    private static AABB box(com.example.skyblocks.TvWall wall) {
        int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        for (com.example.skyblocks.TvWall.Column c : wall.columns()) {
            x0 = Math.min(x0, c.bottom().getX());
            z0 = Math.min(z0, c.bottom().getZ());
            x1 = Math.max(x1, c.bottom().getX());
            z1 = Math.max(z1, c.bottom().getZ());
        }
        int y = wall.anchor().getY();
        return new AABB(x0, y, z0, x1 + 1, y + wall.height(), z1 + 1).inflate(1.0); // (its ambient glow round it too)
    }

    @Override
    public boolean shouldRenderOffScreen(TelevisionBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    @Override
    public AABB getRenderBoundingBox(TelevisionBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(com.example.skyblocks.TvWall.MAX_COLUMNS / 2.0, 0, com.example.skyblocks.TvWall.MAX_COLUMNS / 2.0)
                .expandTowards(0, com.example.skyblocks.TvWall.MAX_H, 0);
    }
}
