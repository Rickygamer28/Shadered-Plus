package com.example.skyblocks.client;

import com.example.skyblocks.QuarryBlockEntity;
import com.example.skyblocks.QuarryUpgradeItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A quarry's progress map (QuarryRenderer, while its area's shown): a little hologram over it of its whole area - the
 * part still to dig a glowing block of light, shrinking from the top layer by layer as it digs (the layer it's on cut
 * away row by row, its digging head a bright spark), a scan plane sweeping through it - and, with an ore radar in it,
 * the ores left in it as glowing dots in their colours (found by looking through the area here, a little each frame).
 */
final class QuarryMap {
    private QuarryMap() {}

    /** What's been found of a quarry's ores here: their places and colours, and how far the look through has got. */
    private static final class Scan {
        long[] ores = new long[0];
        int[] colours = new int[0];
        final it.unimi.dsi.fastutil.longs.LongArrayList found = new it.unimi.dsi.fastutil.longs.LongArrayList();
        final it.unimi.dsi.fastutil.ints.IntArrayList foundColours = new it.unimi.dsi.fastutil.ints.IntArrayList();
        int y = Integer.MIN_VALUE, i, j;
        long doneAt = Long.MIN_VALUE;
    }

    private static final Map<QuarryBlockEntity, Scan> SCANS = new WeakHashMap<>();
    private static final int MOST_ORES = 600, PER_FRAME = 1500;

    static void render(QuarryBlockEntity q, float partialTick, PoseStack pose, MultiBufferSource buffers) {
        Level level = q.getLevel();
        if (level == null) return;
        BlockPos o = q.getBlockPos(), a = q.cornerA(), b = q.cornerB();
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (cam.distanceToSqr(o.getX() + 0.5, o.getY() + 2.0, o.getZ() + 0.5) > 32 * 32) return; // (a small thing: seen close up)
        float w = b.getX() + 1 - a.getX(), l = b.getZ() + 1 - a.getZ(), h = b.getY() + 1 - a.getY();
        float s = 1.3F / Math.max(w, l), sv = Math.min(s, 1.15F / h);
        float t = level.getGameTime() + partialTick;
        float baseY = 1.65F + 0.03F * Mth.sin(t * 0.05F);
        float cx = (a.getX() + b.getX() + 1) * 0.5F, cz = (a.getZ() + b.getZ() + 1) * 0.5F;
        // (a world spot into the map, quarry-relative)
        Mapper mp = new Mapper(o, cx, cz, a.getY(), s, sv, baseY);
        Matrix4f m = pose.last().pose();
        // its frame: the whole area, top to bottom
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        LevelRenderer.renderLineBox(pose, lines, mp.x(a.getX()), mp.y(a.getY()), mp.z(a.getZ()), mp.x(b.getX() + 1), mp.y(b.getY() + 1), mp.z(b.getZ() + 1),
                0.35F, 0.95F, 0.85F, 0.7F);
        int layer = q.layer();
        boolean working = q.working();
        float remainTop = working ? layer : b.getY() + 1; // (the layer it's on cut away row by row, drawn by itself)
        // what's left under the layer it's on: its strata faintly lined (all the lines first: fetching another batch ends theirs)
        if (remainTop > a.getY()) {
            int every = Math.max(1, Math.round((remainTop - a.getY()) / 10.0F));
            for (float y = a.getY() + every; y < remainTop - 0.01F; y += every) {
                LevelRenderer.renderLineBox(pose, lines, mp.x(a.getX()), mp.y(y), mp.z(a.getZ()), mp.x(b.getX() + 1), mp.y(y), mp.z(b.getZ() + 1), 0.3F, 0.8F, 0.8F, 0.18F);
            }
        }
        if (com.example.skyblocks.client.iris.IrisDefer.drawing()) { // (a shader pack: lines alone - its glows can't be laid over it faintly)
            packLines(q, level, pose, lines, mp, a, b, remainTop, layer, working);
            return;
        }
        // (drawn with the quarry's own glow - its shader)
        VertexConsumer v = buffers.getBuffer(QuarryRenderer.Types.GLOW);
        Vector3f[] camv = MachineRenderers.camera();
        // ... and itself, a box of light, its edges glowing
        if (remainTop > a.getY()) {
            box(v, m, mp.x(a.getX()), mp.y(a.getY()), mp.z(a.getZ()), mp.x(b.getX() + 1), mp.y(remainTop), mp.z(b.getZ() + 1), CYAN, 0.32F);
        }
        if (working) {
            // the layer it's on: what's left of it - the rows after this one, and the rest of this row
            int len = q.length(), wid = q.width(), row = q.row(), across = q.across();
            if (row + 1 < len) slab(v, m, mp, q.at(row + 1, 0, layer), q.at(len - 1, wid - 1, layer), layer);
            if (across < wid) slab(v, m, mp, q.at(row, across, layer), q.at(row, wid - 1, layer), layer);
            // the digging head: a bright spark, flickering
            BlockPos cur = q.current();
            float f = 0.75F + 0.25F * Mth.sin(t * 0.9F);
            dot(v, m, camv, mp.x(cur.getX() + 0.5F), mp.y(cur.getY() + 1.0F) + 0.01F, mp.z(cur.getZ() + 0.5F), 0.09F, SPARK, f);
        }
        // a scan plane sweeping up and down through what's left, a block's grid on it
        if (remainTop > a.getY()) {
            float sweep = 0.5F - 0.5F * Mth.cos(t * 0.04F);
            float y = mp.y(a.getY() + (remainTop - a.getY()) * sweep);
            float x0 = mp.x(a.getX()), x1 = mp.x(b.getX() + 1), z0 = mp.z(a.getZ()), z1 = mp.z(b.getZ() + 1);
            QuarryRenderer.v(v, m, x0, y, z0, a.getX(), a.getZ(), CYAN, 0.6F, 2);
            QuarryRenderer.v(v, m, x1, y, z0, b.getX() + 1, a.getZ(), CYAN, 0.6F, 2);
            QuarryRenderer.v(v, m, x1, y, z1, b.getX() + 1, b.getZ() + 1, CYAN, 0.6F, 2);
            QuarryRenderer.v(v, m, x0, y, z1, a.getX(), b.getZ() + 1, CYAN, 0.6F, 2);
        }
        // the ores left (an ore radar in it): looked for here, a little each frame
        if (q.has(QuarryUpgradeItem.Kind.ORE_RADAR)) {
            Scan sc = SCANS.computeIfAbsent(q, k -> new Scan());
            look(q, level, sc, layer);
            float[] oc = new float[3];
            for (int k = 0; k < sc.ores.length; k++) {
                BlockPos p = BlockPos.of(sc.ores[k]);
                if (working && p.getY() > layer) continue; // (dug already)
                int c = sc.colours[k];
                oc[0] = (c >> 16 & 255) / 255F;
                oc[1] = (c >> 8 & 255) / 255F;
                oc[2] = (c & 255) / 255F;
                float tw = 0.75F + 0.25F * Mth.sin(t * 0.15F + k * 1.7F);
                dot(v, m, camv, mp.x(p.getX() + 0.5F), mp.y(p.getY() + 0.5F), mp.z(p.getZ() + 0.5F), Mth.clamp(s * 0.9F, 0.05F, 0.16F), oc, 0.85F * tw);
            }
        }
        // the projector's glow under it, on the quarry's top
        dot(v, m, camv, 0.5F, 1.06F, 0.5F, 0.45F, CYAN, 0.7F);
    }

    private static final float[] CYAN = {0.3F, 0.95F, 1.0F}, SPARK = {1.0F, 0.85F, 0.5F}, LAYER = {0.45F, 1.0F, 1.0F};

    /** With a shader pack: the map in lines - what's left outlined, the layer it's on, its head, its ores as little boxes. */
    private static void packLines(QuarryBlockEntity q, Level level, PoseStack pose, VertexConsumer lines, Mapper mp, BlockPos a, BlockPos b, float remainTop,
                                  int layer, boolean working) {
        if (remainTop > a.getY()) {
            LevelRenderer.renderLineBox(pose, lines, mp.x(a.getX()), mp.y(a.getY()), mp.z(a.getZ()), mp.x(b.getX() + 1), mp.y(remainTop), mp.z(b.getZ() + 1),
                    0.45F, 1.0F, 1.0F, 1.0F);
        }
        if (working) {
            int len = q.length(), wid = q.width(), row = q.row(), across = q.across();
            if (row + 1 < len) lineSlab(pose, lines, mp, q.at(row + 1, 0, layer), q.at(len - 1, wid - 1, layer), layer);
            if (across < wid) lineSlab(pose, lines, mp, q.at(row, across, layer), q.at(row, wid - 1, layer), layer);
            BlockPos cur = q.current();
            float h = 0.04F, x = mp.x(cur.getX() + 0.5F), y = mp.y(cur.getY() + 1.0F), z = mp.z(cur.getZ() + 0.5F);
            LevelRenderer.renderLineBox(pose, lines, x - h, y - h, z - h, x + h, y + h, z + h, 1.0F, 0.85F, 0.5F, 1.0F);
        }
        if (q.has(QuarryUpgradeItem.Kind.ORE_RADAR)) {
            Scan sc = SCANS.computeIfAbsent(q, k -> new Scan());
            look(q, level, sc, layer);
            float h = Mth.clamp(mp.s() * 0.3F, 0.02F, 0.06F);
            for (int k = 0; k < sc.ores.length; k++) {
                BlockPos p = BlockPos.of(sc.ores[k]);
                if (working && p.getY() > layer) continue;
                int c = sc.colours[k];
                float x = mp.x(p.getX() + 0.5F), y = mp.y(p.getY() + 0.5F), z = mp.z(p.getZ() + 0.5F);
                LevelRenderer.renderLineBox(pose, lines, x - h, y - h, z - h, x + h, y + h, z + h, (c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, 1.0F);
            }
        }
    }

    private static void lineSlab(PoseStack pose, VertexConsumer lines, Mapper mp, BlockPos p, BlockPos q, int y) {
        int x0 = Math.min(p.getX(), q.getX()), x1 = Math.max(p.getX(), q.getX()) + 1, z0 = Math.min(p.getZ(), q.getZ()), z1 = Math.max(p.getZ(), q.getZ()) + 1;
        LevelRenderer.renderLineBox(pose, lines, mp.x(x0), mp.y(y), mp.z(z0), mp.x(x1), mp.y(y + 1), mp.z(z1), 0.6F, 1.0F, 1.0F, 1.0F);
    }

    /** (The render test: what's been found of a quarry's ores here, and whether it has a radar, as words.) */
    static String debug(QuarryBlockEntity q) {
        Scan sc = SCANS.get(q);
        return "radar " + q.has(QuarryUpgradeItem.Kind.ORE_RADAR) + ", ores found " + (sc == null ? "-" : sc.ores.length) + ", show " + q.showArea()
                + ", area " + q.width() + "x" + q.length() + " bottom " + q.bottom() + " layer " + q.layer();
    }

    /** A soft round glow facing you. */
    private static void dot(VertexConsumer v, Matrix4f m, Vector3f[] cam, float x, float y, float z, float size, float[] c, float a) {
        Vector3f r = cam[0], u = cam[1];
        float h = size * 0.5F;
        QuarryRenderer.v(v, m, x - (r.x + u.x) * h, y - (r.y + u.y) * h, z - (r.z + u.z) * h, 0, 0, c, a, 9);
        QuarryRenderer.v(v, m, x + (r.x - u.x) * h, y + (r.y - u.y) * h, z + (r.z - u.z) * h, 1, 0, c, a, 9);
        QuarryRenderer.v(v, m, x + (r.x + u.x) * h, y + (r.y + u.y) * h, z + (r.z + u.z) * h, 1, 1, c, a, 9);
        QuarryRenderer.v(v, m, x - (r.x - u.x) * h, y - (r.y - u.y) * h, z - (r.z - u.z) * h, 0, 1, c, a, 9);
    }

    /** A world spot into the map. */
    private record Mapper(BlockPos o, float cx, float cz, int bottom, float s, float sv, float baseY) {
        float x(float wx) {
            return 0.5F + (wx - cx) * s;
        }

        float z(float wz) {
            return 0.5F + (wz - cz) * s;
        }

        float y(float wy) {
            return baseY + (wy - bottom) * sv;
        }
    }

    /** One layer's worth of the area between two of its blocks (any corners), as a box of light. */
    private static void slab(VertexConsumer v, Matrix4f m, Mapper mp, BlockPos p, BlockPos q, int y) {
        int x0 = Math.min(p.getX(), q.getX()), x1 = Math.max(p.getX(), q.getX()) + 1, z0 = Math.min(p.getZ(), q.getZ()), z1 = Math.max(p.getZ(), q.getZ()) + 1;
        box(v, m, mp.x(x0), mp.y(y), mp.z(z0), mp.x(x1), mp.y(y + 1), mp.z(z1), LAYER, 0.5F);
    }

    /** A box of light: its six faces, each faint with its edges glowing (the quarry's ore look). */
    private static void box(VertexConsumer v, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, float[] c, float a) {
        float[][][] f = {
                {{x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}}, {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}},
                {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}}, {{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}},
                {{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}}, {{x1, y0, z0}, {x1, y0, z1}, {x1, y1, z1}, {x1, y1, z0}}};
        for (float[][] face : f) {
            for (int i = 0; i < 4; i++) {
                QuarryRenderer.v(v, m, face[i][0], face[i][1], face[i][2], i == 1 || i == 2 ? 1 : 0, i >= 2 ? 1 : 0, c, a, 3);
            }
        }
    }

    /** Looks on through the area for ores (from the layer it's on down), a little each frame; looked through again every 10 s. */
    private static void look(QuarryBlockEntity q, Level level, Scan sc, int layer) {
        long now = level.getGameTime();
        if (sc.y == Integer.MIN_VALUE) {
            if (sc.doneAt != Long.MIN_VALUE && now - sc.doneAt < 200 && now >= sc.doneAt) return; // (looked through lately)
            sc.y = layer;
            sc.i = sc.j = 0;
            sc.found.clear();
            sc.foundColours.clear();
        }
        int bottom = q.bottom(), len = q.length(), wid = q.width();
        for (int n = 0; n < PER_FRAME; n++) {
            if (sc.y < bottom || sc.found.size() >= MOST_ORES) {
                sc.ores = sc.found.toLongArray();
                sc.colours = sc.foundColours.toIntArray();
                sc.y = Integer.MIN_VALUE;
                sc.doneAt = now;
                return;
            }
            BlockPos p = q.at(sc.i, sc.j, sc.y);
            BlockState st = level.getBlockState(p);
            if (st.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) {
                sc.found.add(p.asLong());
                sc.foundColours.add(colour(st));
            }
            if (++sc.j >= wid) {
                sc.j = 0;
                if (++sc.i >= len) {
                    sc.i = 0;
                    sc.y--;
                }
            }
        }
    }

    /** An ore's dot colour, by what it is. */
    private static int colour(BlockState st) {
        String id = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
        if (id.contains("diamond")) return 0x55F0FF;
        if (id.contains("emerald")) return 0x40FF70;
        if (id.contains("gold")) return 0xFFD030;
        if (id.contains("redstone")) return 0xFF3030;
        if (id.contains("lapis")) return 0x3060FF;
        if (id.contains("copper")) return 0xFF8A40;
        if (id.contains("iron")) return 0xE8C0A0;
        if (id.contains("coal")) return 0x8A8A8A;
        if (id.contains("quartz")) return 0xF4F0E8;
        if (id.contains("debris")) return 0xA06040;
        return 0xE060FF;
    }
}
