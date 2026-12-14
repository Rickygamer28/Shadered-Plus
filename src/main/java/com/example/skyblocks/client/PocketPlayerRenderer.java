package com.example.skyblocks.client;

import com.example.skyblocks.ModComponents;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.TabletState;
import com.example.skyblocks.client.tv.Music;
import com.example.skyblocks.client.tv.TvPlayers;
import com.example.skyblocks.client.tv.VideoPlayer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import com.example.skyblocks.compat.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import com.example.skyblocks.compat.DataComponents.DyedItemColor;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A pocket player: a slim anodised body (in its dye's colour) with polished chamfered edges, its screen (the song's
 * cover, name and artist, how far along, its sound's bands dancing), three soft-touch buttons (back, play or pause,
 * next) with a volume slider under them, a rocker on its side, a headphone socket and a lanyard loop on top, a glowing
 * light while it plays - and on its back a speaker grille and its name.
 */
public class PocketPlayerRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ResourceLocation BODY = new ResourceLocation(SkyBlocksMod.MOD_ID, "textures/item/pocket_player_body.png");
    public static final int DEFAULT = 0x3E7C8C;
    private static final float X0 = 0.31F, X1 = 0.69F, Y0 = 0.12F, Y1 = 0.88F, Z0 = 0.465F, Z1 = 0.535F, R = 0.06F, CH = 0.008F;
    private static final int CORNER = 6, FULL = LightTexture.FULL_BRIGHT;
    /** The screen's glass, and inside it what's shown. */
    private static final float GX0 = 0.335F, GX1 = 0.665F, GY0 = 0.46F, GY1 = 0.845F, SX0 = 0.345F, SX1 = 0.655F, SY0 = 0.47F, SY1 = 0.835F;
    private static final float[][] OUTER = outline(X0, Y0, X1, Y1, R), INNER = outline(X0 + CH, Y0 + CH, X1 - CH, Y1 - CH, R - CH);

    public PocketPlayerRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static int colour(ItemStack stack) {
        DyedItemColor d = DataComponents.DYED_COLOR.get(stack);
        return d == null ? DEFAULT : d.rgb();
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        PoseStack.Pose p = pose.last();
        int tint = 0xFF000000 | colour(stack), edge = 0xFF000000 | MachineUi.mix(tint, 0xFFFFFFFF, 0.5F) & 0xFFFFFF;
        VertexConsumer body = buffers.getBuffer(RenderType.entitySolid(BODY));
        body(body, p, tint, edge, light, overlay);
        TabletState s = ModComponents.TABLET.get().get(stack);
        VideoPlayer player = s == null || s.source().isEmpty() ? null : TvPlayers.tablet(s.id());
        boolean playing = player != null && player.state() == VideoPlayer.State.PLAYING;
        float vol = s == null ? 0.7F : s.volume() / 100.0F;
        controls(body, p, tint, edge, playing, vol, light, overlay);
        VertexConsumer flat = buffers.getBuffer(RenderType.textBackground());
        icons(flat, p.pose(), playing, light);
        Matrix4f m = p.pose();
        // the LED: green while it plays, a faint dot when not
        float glow = playing ? 0.75F + 0.25F * Mth.sin(System.currentTimeMillis() * 0.006F) : 0;
        disc(flat, m, 0.62F, 0.862F, 0.006F, Z1 + 0.0008F, playing ? (int) (glow * 255) << 24 | 0x5CFF8A : 0xFF20262A, playing ? FULL : light);
        // the glass
        rrect(flat, m, GX0, GY0, GX1, GY1, 0.018F, Z1 + 0.0006F, 0xFF07090C, light);
        screen(pose, buffers, flat, s, player, light);
        back(pose, buffers, null, light);
    }

    // ---- the body

    private static float[][] outline(float x0, float y0, float x1, float y1, float r) {
        float[][] c = {{x1 - r, y1 - r}, {x0 + r, y1 - r}, {x0 + r, y0 + r}, {x1 - r, y0 + r}};
        float[][] out = new float[4 * (CORNER + 1)][];
        int n = 0;
        for (int k = 0; k < 4; k++) {
            for (int i = 0; i <= CORNER; i++) {
                float a = (k + i / (float) CORNER) * Mth.HALF_PI;
                out[n++] = new float[] {c[k][0] + Mth.cos(a) * r, c[k][1] + Mth.sin(a) * r};
            }
        }
        return out;
    }

    private static void body(VertexConsumer v, PoseStack.Pose p, int tint, int edge, int light, int overlay) {
        int n = OUTER.length;
        float cx = 0.5F, cy = 0.5F;
        for (int i = 0; i < n; i++) {
            float[] a = INNER[i], b = INNER[(i + 1) % n], oa = OUTER[i], ob = OUTER[(i + 1) % n];
            // front and back (the brushed metal, mapped across the face)
            quad(v, p, cx, cy, Z1, cx, cy, Z1, a[0], a[1], Z1, b[0], b[1], Z1, u(cx), w(cy), u(cx), w(cy), u(a[0]), w(a[1]), u(b[0]), w(b[1]), tint, light, overlay);
            quad(v, p, cx, cy, Z0, cx, cy, Z0, b[0], b[1], Z0, a[0], a[1], Z0, u(cx), w(cy), u(cx), w(cy), u(b[0]), w(b[1]), u(a[0]), w(a[1]), tint, light, overlay);
            // the polished chamfers, and the band round its side
            quad(v, p, oa[0], oa[1], Z1 - CH, ob[0], ob[1], Z1 - CH, b[0], b[1], Z1, a[0], a[1], Z1, 0.52F, 0.1F, 0.73F, 0.1F, 0.73F, 0.5F, 0.52F, 0.5F, edge, light,
                    overlay);
            quad(v, p, a[0], a[1], Z0, b[0], b[1], Z0, ob[0], ob[1], Z0 + CH, oa[0], oa[1], Z0 + CH, 0.52F, 0.1F, 0.73F, 0.1F, 0.73F, 0.5F, 0.52F, 0.5F, edge, light,
                    overlay);
            quad(v, p, oa[0], oa[1], Z0 + CH, ob[0], ob[1], Z0 + CH, ob[0], ob[1], Z1 - CH, oa[0], oa[1], Z1 - CH, 0.05F, 0.2F, 0.45F, 0.2F, 0.45F, 0.3F, 0.05F, 0.3F,
                    tint, light, overlay);
        }
        // the lanyard loop: a little polished ring by its top left corner, half sunk into it
        float lx = 0.375F, ly = Y1 - 0.004F, lr = 0.02F, lt = 0.0055F;
        for (int i = 0; i < 14; i++) {
            float a0 = i * Mth.PI / 13, a1 = (i + 1) * Mth.PI / 13;
            float x0 = lx + Mth.cos(a0) * lr, y0 = ly + Mth.sin(a0) * lr, x1 = lx + Mth.cos(a1) * lr, y1 = ly + Mth.sin(a1) * lr;
            box(v, p, Math.min(x0, x1) - lt, Math.min(y0, y1) - lt, 0.5F - lt, Math.max(x0, x1) + lt, Math.max(y0, y1) + lt, 0.5F + lt, 0.52F, 0.1F, 0.73F, 0.5F,
                    edge, light, overlay);
        }
        // the volume rocker on its right side, and the headphone socket on top
        box(v, p, X1 - 0.002F, 0.6F, 0.488F, X1 + 0.007F, 0.71F, 0.512F, 0.52F, 0.1F, 0.73F, 0.5F, edge, light, overlay);
        box(v, p, X1 - 0.002F, 0.47F, 0.49F, X1 + 0.005F, 0.53F, 0.51F, 0.78F, 0.1F, 0.97F, 0.9F, 0xFF3A3E44, light, overlay);
        float jx = 0.6F, jy = Y1 + 0.0006F;
        for (int i = 0; i < 12; i++) {
            float a0 = i * Mth.TWO_PI / 12, a1 = (i + 1) * Mth.TWO_PI / 12;
            quad(v, p, jx, jy, 0.5F, jx, jy, 0.5F, jx + Mth.cos(a1) * 0.011F, jy, 0.5F + Mth.sin(a1) * 0.011F, jx + Mth.cos(a0) * 0.011F, jy, 0.5F + Mth.sin(a0) * 0.011F,
                    0.85F, 0.5F, 0.85F, 0.5F, 0.85F, 0.5F, 0.85F, 0.5F, 0xFF101214, light, overlay);
        }
    }

    private static float u(float x) {
        return (x - X0) / (X1 - X0) * 0.5F;
    }

    private static float w(float y) {
        return 1 - (y - Y0) / (Y1 - Y0);
    }

    /** Its three buttons (raised soft-touch discs in a polished collar) and the volume slider's groove and knob. */
    private static void controls(VertexConsumer v, PoseStack.Pose p, int tint, int edge, boolean playing, float vol, int light, int overlay) {
        float by = 0.34F;
        float[][] b = {{0.405F, 0.032F}, {0.5F, 0.043F}, {0.595F, 0.032F}};
        for (float[] k : b) {
            cylinder(v, p, k[0], by, k[1] + 0.006F, Z1, Z1 + 0.003F, edge, 0.6F, 0.3F, light, overlay);
            cylinder(v, p, k[0], by, k[1], Z1 + 0.003F, Z1 + (k[1] > 0.04F && playing ? 0.006F : 0.008F), 0xFF2A2D32, 0.88F, 0.5F, light, overlay);
        }
        // the groove (sunk into the face) and the knob along it
        float gy0 = 0.215F, gy1 = 0.235F, gx0 = 0.37F, gx1 = 0.63F;
        quad(v, p, gx0, gy0, Z1 + 0.0004F, gx1, gy0, Z1 + 0.0004F, gx1, gy1, Z1 + 0.0004F, gx0, gy1, Z1 + 0.0004F, 0.8F, 0.2F, 0.95F, 0.2F, 0.95F, 0.3F, 0.8F, 0.3F,
                0xFF16181B, light, overlay);
        float kx = gx0 + 0.012F + (gx1 - gx0 - 0.024F) * Mth.clamp(vol, 0, 1);
        quad(v, p, gx0, gy0, Z1 + 0.0006F, kx, gy0, Z1 + 0.0006F, kx, gy1, Z1 + 0.0006F, gx0, gy1, Z1 + 0.0006F, 0.8F, 0.2F, 0.95F, 0.2F, 0.95F, 0.3F, 0.8F, 0.3F,
                0xFF000000 | MachineUi.mix(tint, 0xFFFFFFFF, 0.25F) & 0xFFFFFF, light, overlay);
        box(v, p, kx - 0.012F, gy0 - 0.012F, Z1, kx + 0.012F, gy1 + 0.012F, Z1 + 0.007F, 0.52F, 0.1F, 0.73F, 0.5F, edge, light, overlay);
    }

    /** The symbols on the buttons. */
    private static void icons(VertexConsumer v, Matrix4f m, boolean playing, int light) {
        float by = 0.34F, z = Z1 + 0.0085F, zb = Z1 + 0.0082F;
        int c = 0xFFE4E8EE;
        // back: a bar and a triangle pointing left
        quad(v, m, 0.388F, by - 0.012F, 0.393F, by + 0.012F, zb, c, light);
        tri(v, m, 0.42F, by - 0.012F, 0.42F, by + 0.012F, 0.395F, by, zb, c, light);
        // next
        quad(v, m, 0.607F, by - 0.012F, 0.612F, by + 0.012F, zb, c, light);
        tri(v, m, 0.58F, by + 0.012F, 0.58F, by - 0.012F, 0.605F, by, zb, c, light);
        if (playing) {
            quad(v, m, 0.488F, by - 0.016F, 0.496F, by + 0.016F, z - (Z1 + 0.008F - (Z1 + 0.006F)), c, light);
            quad(v, m, 0.504F, by - 0.016F, 0.512F, by + 0.016F, z - 0.002F, c, light);
        } else {
            tri(v, m, 0.49F, by - 0.018F, 0.518F, by, 0.49F, by + 0.018F, z, c, light);
        }
    }

    /** What's on its screen. */
    private void screen(PoseStack pose, MultiBufferSource buffers, VertexConsumer flat, TabletState s, VideoPlayer player, int light) {
        Matrix4f m = pose.last().pose();
        float z = Z1 + 0.0012F, aw = SX1 - SX0, ah = SY1 - SY0;
        if (player == null) {
            // (off: a sheen across the glass, a note)
            quad(flat, m, SX0 + aw * 0.1F, SY0, SX0 + aw * 0.3F, SY1, z, 0x0FFFFFFF, light);
            if (s != null && !s.source().isEmpty()) text(pose, buffers, "Loading...", 0.5F, 0.64F, 0.026F, aw * 0.9F, 0xFFB8C2D2, z);
            else text(pose, buffers, "♪", 0.5F, 0.635F, 0.05F, aw, 0x30FFFFFF, z);
            return;
        }
        Music mu = player.music();
        boolean paused = player.state() != VideoPlayer.State.PLAYING;
        if (mu == null) {
            String line = player.state() == VideoPlayer.State.ERROR ? "Can't play this" : player.title().isEmpty() ? "Loading..." : player.title();
            text(pose, buffers, line, 0.5F, 0.64F, 0.024F, aw * 0.9F, player.state() == VideoPlayer.State.ERROR ? 0xFFFF8A7A : 0xFFB8C2D2, z);
            return;
        }
        int hi = 0xFF000000 | MachineUi.shade(mu.colour, 0.7F) & 0xFFFFFF, lo = 0xFF000000 | MachineUi.shade(mu.colour, 0.22F) & 0xFFFFFF;
        com.example.skyblocks.compat.V.of(flat).addVertex(m, SX0, SY0, z).setColor(lo).setLight(FULL).endVertex();
        com.example.skyblocks.compat.V.of(flat).addVertex(m, SX1, SY0, z).setColor(lo).setLight(FULL).endVertex();
        com.example.skyblocks.compat.V.of(flat).addVertex(m, SX1, SY1, z).setColor(hi).setLight(FULL).endVertex();
        com.example.skyblocks.compat.V.of(flat).addVertex(m, SX0, SY1, z).setColor(hi).setLight(FULL).endVertex();
        // its cover
        float cs = 0.17F, cx0 = 0.5F - cs / 2, cy1 = SY1 - 0.022F, cy0 = cy1 - cs;
        ResourceLocation cover = player.cover();
        if (cover != null) {
            VertexConsumer c = buffers.getBuffer(RenderType.text(cover));
            int col = paused ? 0xFF9A9A9A : 0xFFFFFFFF;
            float cz = z + 0.0006F;
            com.example.skyblocks.compat.V.of(c).addVertex(m, cx0, cy0, cz).setColor(col).setUv(0, 1).setLight(FULL).endVertex();
            com.example.skyblocks.compat.V.of(c).addVertex(m, cx0 + cs, cy0, cz).setColor(col).setUv(1, 1).setLight(FULL).endVertex();
            com.example.skyblocks.compat.V.of(c).addVertex(m, cx0 + cs, cy1, cz).setColor(col).setUv(1, 0).setLight(FULL).endVertex();
            com.example.skyblocks.compat.V.of(c).addVertex(m, cx0, cy1, cz).setColor(col).setUv(0, 0).setLight(FULL).endVertex();
        } else {
            quad(buffers.getBuffer(RenderType.textBackground()), m, cx0, cy0, cx0 + cs, cy1, z + 0.0004F, 0x30FFFFFF, FULL);
        }
        text(pose, buffers, mu.title, 0.5F, cy0 - 0.034F, 0.021F, aw * 0.9F, 0xFFFFFFFF, z);
        text(pose, buffers, mu.artist, 0.5F, cy0 - 0.058F, 0.016F, aw * 0.9F, 0xB4FFFFFF, z);
        flat = buffers.getBuffer(RenderType.textBackground());
        // how far along
        long dur = player.duration();
        float f = dur > 0 ? Mth.clamp(player.position() / (float) dur, 0, 1) : 0, py = cy0 - 0.075F;
        quad(flat, m, SX0 + 0.02F, py, SX1 - 0.02F, py + 0.004F, z + 0.0004F, 0x40FFFFFF, FULL);
        quad(flat, m, SX0 + 0.02F, py, SX0 + 0.02F + (aw - 0.04F) * f, py + 0.004F, z + 0.0006F, 0xE6FFFFFF, FULL);
        // its sound's bands
        float[] bands = player.bands();
        int nb = 14;
        float bw = (aw - 0.04F) / nb, base = SY0 + 0.012F, top = py - 0.012F;
        for (int i = 0; i < nb; i++) {
            float k = paused || bands == null || bands.length == 0 ? 0.06F : Mth.clamp(bands[Math.min(bands.length - 1, i * bands.length / nb)], 0.06F, 1);
            float x0 = SX0 + 0.02F + i * bw + bw * 0.18F, x1 = x0 + bw * 0.64F;
            int col = 0xFF000000 | MachineUi.mix(0xFFFFFFFF, mu.colour | 0xFF000000, 0.35F) & 0xFFFFFF;
            quad(flat, m, x0, base, x1, base + (top - base) * k, z + 0.0004F, (paused ? 0x50 : 0xD0) << 24 | col & 0xFFFFFF, FULL);
        }
    }

    /** Its back: a speaker grille near the top, and its name. */
    private void back(PoseStack pose, MultiBufferSource buffers, VertexConsumer flat, int light) {
        Matrix4f m = pose.last().pose();
        flat = buffers.getBuffer(RenderType.textBackground());
        float z = Z0 - 0.0006F;
        for (int r = 0; r < 5; r++) {
            for (int c = 0; c < 9; c++) {
                float x = 0.42F + c * 0.02F + (r % 2) * 0.01F, y = 0.72F + r * 0.02F;
                if (x > 0.59F) continue;
                backDisc(flat, m, x, y, 0.0045F, z, 0xFF14161A, light);
            }
        }
        pose.pushPose();
        pose.translate(0.5F, 0.3F, Z0 - 0.0012F);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180));
        Font font = Minecraft.getInstance().font;
        float sc = 0.0032F;
        pose.scale(sc, -sc, sc);
        String a = "SHADERED+", b = "POCKET PLAYER";
        font.drawInBatch(a, -font.width(a) / 2.0F, -10, 0x90202428, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        pose.scale(0.6F, 0.6F, 0.6F);
        font.drawInBatch(b, -font.width(b) / 2.0F, 4, 0x80202428, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        pose.popPose();
    }

    private static void text(PoseStack pose, MultiBufferSource buffers, String line, float x, float y, float height, float room, int colour, float z) {
        Font font = Minecraft.getInstance().font;
        float scale = height / 9.0F;
        if (font.width(line) * scale > room) {
            line = font.plainSubstrByWidth(line, (int) (room / scale) - font.width("...")) + "...";
        }
        pose.pushPose();
        pose.translate(x, y + 9 * scale, z + 0.0012F);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(line, -font.width(line) / 2.0F, 0.0F, colour, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, FULL);
        pose.popPose();
    }

    // ---- shapes

    private static void cylinder(VertexConsumer v, PoseStack.Pose p, float x, float y, float r, float z0, float z1, int c, float u, float vv, int light,
                                 int overlay) {
        int n = 16;
        for (int i = 0; i < n; i++) {
            float a0 = i * Mth.TWO_PI / n, a1 = (i + 1) * Mth.TWO_PI / n;
            float ax = x + Mth.cos(a0) * r, ay = y + Mth.sin(a0) * r, bx = x + Mth.cos(a1) * r, by = y + Mth.sin(a1) * r;
            quad(v, p, x, y, z1, x, y, z1, ax, ay, z1, bx, by, z1, u, vv, u, vv, u, vv, u, vv, c, light, overlay);
            quad(v, p, ax, ay, z0, bx, by, z0, bx, by, z1, ax, ay, z1, u, vv, u, vv, u, vv, u, vv, c, light, overlay);
        }
    }

    private static void box(VertexConsumer v, PoseStack.Pose p, float x0, float y0, float z0, float x1, float y1, float z1, float u0, float v0, float u1, float v1,
                            int c, int light, int overlay) {
        quad(v, p, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, u0, v1, u1, v1, u1, v0, u0, v0, c, light, overlay);
        quad(v, p, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, u0, v1, u1, v1, u1, v0, u0, v0, c, light, overlay);
        quad(v, p, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, u0, v1, u1, v1, u1, v0, u0, v0, c, light, overlay);
        quad(v, p, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, u0, v1, u1, v1, u1, v0, u0, v0, c, light, overlay);
        quad(v, p, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, u0, v1, u1, v1, u1, v0, u0, v0, c, light, overlay);
        quad(v, p, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, u0, v1, u1, v1, u1, v0, u0, v0, c, light, overlay);
    }

    /** A textured quad, its normal worked out from its corners (a, b, c, d going round). */
    private static void quad(VertexConsumer v, PoseStack.Pose p, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                             float dx, float dy, float dz, float ua, float va, float ub, float vb, float uc, float vc, float ud, float vd, int col, int light, int overlay) {
        Vector3f n = new Vector3f(cx - ax, cy - ay, cz - az).cross(dx - bx, dy - by, dz - bz);
        if (n.lengthSquared() < 1e-12F) n.set(0, 0, 1);
        n.normalize();
        com.example.skyblocks.compat.V.of(v).addVertex(p, ax, ay, az).setColor(col).setUv(ua, va).setOverlay(overlay).setLight(light).setNormal(p, n.x, n.y, n.z).endVertex();
        com.example.skyblocks.compat.V.of(v).addVertex(p, bx, by, bz).setColor(col).setUv(ub, vb).setOverlay(overlay).setLight(light).setNormal(p, n.x, n.y, n.z).endVertex();
        com.example.skyblocks.compat.V.of(v).addVertex(p, cx, cy, cz).setColor(col).setUv(uc, vc).setOverlay(overlay).setLight(light).setNormal(p, n.x, n.y, n.z).endVertex();
        com.example.skyblocks.compat.V.of(v).addVertex(p, dx, dy, dz).setColor(col).setUv(ud, vd).setOverlay(overlay).setLight(light).setNormal(p, n.x, n.y, n.z).endVertex();
    }

    private static void quad(VertexConsumer v, Matrix4f m, float x0, float y0, float x1, float y1, float z, int c, int light) {
        com.example.skyblocks.compat.V.of(v).addVertex(m, x0, y0, z).setColor(c).setLight(light).endVertex();
        com.example.skyblocks.compat.V.of(v).addVertex(m, x1, y0, z).setColor(c).setLight(light).endVertex();
        com.example.skyblocks.compat.V.of(v).addVertex(m, x1, y1, z).setColor(c).setLight(light).endVertex();
        com.example.skyblocks.compat.V.of(v).addVertex(m, x0, y1, z).setColor(c).setLight(light).endVertex();
    }

    private static void tri(VertexConsumer v, Matrix4f m, float ax, float ay, float bx, float by, float cx, float cy, float z, int c, int light) {
        // (going round anticlockwise, seen from the front)
        if ((bx - ax) * (cy - ay) - (by - ay) * (cx - ax) < 0) {
            float tx = bx, ty = by;
            bx = cx;
            by = cy;
            cx = tx;
            cy = ty;
        }
        com.example.skyblocks.compat.V.of(v).addVertex(m, ax, ay, z).setColor(c).setLight(light).endVertex();
        com.example.skyblocks.compat.V.of(v).addVertex(m, bx, by, z).setColor(c).setLight(light).endVertex();
        com.example.skyblocks.compat.V.of(v).addVertex(m, cx, cy, z).setColor(c).setLight(light).endVertex();
        com.example.skyblocks.compat.V.of(v).addVertex(m, cx, cy, z).setColor(c).setLight(light).endVertex();
    }

    private static void disc(VertexConsumer v, Matrix4f m, float x, float y, float r, float z, int c, int light) {
        for (int i = 0; i < 12; i++) {
            float a0 = i * Mth.TWO_PI / 12, a1 = (i + 1) * Mth.TWO_PI / 12;
            com.example.skyblocks.compat.V.of(v).addVertex(m, x, y, z).setColor(c).setLight(light).endVertex();
            com.example.skyblocks.compat.V.of(v).addVertex(m, x + Mth.cos(a0) * r, y + Mth.sin(a0) * r, z).setColor(c).setLight(light).endVertex();
            com.example.skyblocks.compat.V.of(v).addVertex(m, x + Mth.cos(a1) * r, y + Mth.sin(a1) * r, z).setColor(c).setLight(light).endVertex();
            com.example.skyblocks.compat.V.of(v).addVertex(m, x + Mth.cos(a1) * r, y + Mth.sin(a1) * r, z).setColor(c).setLight(light).endVertex();
        }
    }

    /** A disc facing back (-z). */
    private static void backDisc(VertexConsumer v, Matrix4f m, float x, float y, float r, float z, int c, int light) {
        for (int i = 0; i < 8; i++) {
            float a0 = i * Mth.TWO_PI / 8, a1 = (i + 1) * Mth.TWO_PI / 8;
            com.example.skyblocks.compat.V.of(v).addVertex(m, x, y, z).setColor(c).setLight(light).endVertex();
            com.example.skyblocks.compat.V.of(v).addVertex(m, x + Mth.cos(a1) * r, y + Mth.sin(a1) * r, z).setColor(c).setLight(light).endVertex();
            com.example.skyblocks.compat.V.of(v).addVertex(m, x + Mth.cos(a0) * r, y + Mth.sin(a0) * r, z).setColor(c).setLight(light).endVertex();
            com.example.skyblocks.compat.V.of(v).addVertex(m, x + Mth.cos(a0) * r, y + Mth.sin(a0) * r, z).setColor(c).setLight(light).endVertex();
        }
    }

    /** A rounded rectangle, flat, facing the front. */
    private static void rrect(VertexConsumer v, Matrix4f m, float x0, float y0, float x1, float y1, float r, float z, int c, int light) {
        float[][] o = outline(x0, y0, x1, y1, r);
        float cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
        for (int i = 0; i < o.length; i++) {
            float[] a = o[i], b = o[(i + 1) % o.length];
            com.example.skyblocks.compat.V.of(v).addVertex(m, cx, cy, z).setColor(c).setLight(light).endVertex();
            com.example.skyblocks.compat.V.of(v).addVertex(m, a[0], a[1], z).setColor(c).setLight(light).endVertex();
            com.example.skyblocks.compat.V.of(v).addVertex(m, b[0], b[1], z).setColor(c).setLight(light).endVertex();
            com.example.skyblocks.compat.V.of(v).addVertex(m, b[0], b[1], z).setColor(c).setLight(light).endVertex();
        }
    }
}
