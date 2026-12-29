package com.example.skyblocks.client;

import com.example.skyblocks.ModComponents;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** Drawing records: their vinyl, their labels (the cover printed round), sleeves and boxes - shared by the record's renderers. */
public final class RecordDraw {
    public static final ResourceLocation VINYL = ResourceLocation.fromNamespaceAndPath("skyblocks", "textures/entity/record_vinyl.png");
    public static final ResourceLocation PLAIN_LABEL = ResourceLocation.fromNamespaceAndPath("skyblocks", "textures/entity/record_label.png");
    public static final ResourceLocation BLANK = ResourceLocation.fromNamespaceAndPath("skyblocks", "textures/entity/record_blank.png");
    public static final ResourceLocation BLANK_LABEL = ResourceLocation.fromNamespaceAndPath("skyblocks", "textures/entity/record_label_blank.png");
    /** The vinyl and a blank, pale: tinted by a coloured record's colour (ModComponents.VINYL). */
    public static final ResourceLocation VINYL_LIGHT = ResourceLocation.fromNamespaceAndPath("skyblocks", "textures/entity/record_vinyl_light.png");
    public static final ResourceLocation BLANK_LIGHT = ResourceLocation.fromNamespaceAndPath("skyblocks", "textures/entity/record_blank_light.png");
    /** (The colour the next discs, rings and rims are drawn in: white, or a coloured record's vinyl.) */
    public static int tint = -1;

    /** A record's vinyl colour, as drawn (opaque ARGB), or -1 for black vinyl. */
    public static int vinyl(ItemStack stack) {
        Integer c = stack.get(com.example.skyblocks.ModComponents.VINYL.get());
        return c == null ? -1 : 0xFF000000 | c;
    }

    public static final ResourceLocation SLEEVE = ResourceLocation.fromNamespaceAndPath("skyblocks", "textures/entity/record_sleeve.png");
    private static final int SEG = 40;

    private RecordDraw() {}

    /** Its cover (once come), or the plain label. */
    public static ResourceLocation label(ItemStack stack) {
        ModComponents.Burned b = stack.get(com.example.skyblocks.ModComponents.RECORD.get());
        ResourceLocation c = b == null ? null : CoverArt.get(b.cover());
        return c != null ? c : PLAIN_LABEL;
    }

    /**
     * A disc in the XY plane, centred at cx, cy, radius r, at depth z, facing +z (front) or -z: its texture's inscribed
     * circle round it.
     */
    public static void disc(VertexConsumer v, PoseStack.Pose p, float cx, float cy, float r, float z, boolean front, int light, int overlay) {
        float nz = front ? 1 : -1;
        for (int i = 0; i < SEG; i++) {
            float a0 = i * Mth.TWO_PI / SEG, a1 = (i + 1) * Mth.TWO_PI / SEG;
            if (!front) {
                float t = a0;
                a0 = a1;
                a1 = t;
            }
            vert(v, p, cx, cy, z, 0.5F, 0.5F, nz, light, overlay);
            vert(v, p, cx + Mth.cos(a0) * r, cy + Mth.sin(a0) * r, z, 0.5F + Mth.cos(a0) * 0.5F, 0.5F - Mth.sin(a0) * 0.5F, nz, light, overlay);
            vert(v, p, cx + Mth.cos(a1) * r, cy + Mth.sin(a1) * r, z, 0.5F + Mth.cos(a1) * 0.5F, 0.5F - Mth.sin(a1) * 0.5F, nz, light, overlay);
            vert(v, p, cx, cy, z, 0.5F, 0.5F, nz, light, overlay);
        }
    }

    /**
     * A ring in the XY plane from radius r0 out to r1 (of a record of radius whole), facing +z: the texture's matching
     * ring on it - a record's grooves, as far as they're cut.
     */
    public static void ring(VertexConsumer v, PoseStack.Pose p, float cx, float cy, float r0, float r1, float whole, float z, int light, int overlay) {
        float f0 = r0 / whole * 0.5F, f1 = r1 / whole * 0.5F;
        for (int i = 0; i < SEG; i++) {
            float a0 = i * Mth.TWO_PI / SEG, a1 = (i + 1) * Mth.TWO_PI / SEG;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            v.addVertex(p, cx + c0 * r0, cy + s0 * r0, z).setColor(tint).setUv(0.5F + c0 * f0, 0.5F - s0 * f0).setOverlay(overlay).setLight(light).setNormal(p, 0, 0, 1);
            v.addVertex(p, cx + c0 * r1, cy + s0 * r1, z).setColor(tint).setUv(0.5F + c0 * f1, 0.5F - s0 * f1).setOverlay(overlay).setLight(light).setNormal(p, 0, 0, 1);
            v.addVertex(p, cx + c1 * r1, cy + s1 * r1, z).setColor(tint).setUv(0.5F + c1 * f1, 0.5F - s1 * f1).setOverlay(overlay).setLight(light).setNormal(p, 0, 0, 1);
            v.addVertex(p, cx + c1 * r0, cy + s1 * r0, z).setColor(tint).setUv(0.5F + c1 * f0, 0.5F - s1 * f0).setOverlay(overlay).setLight(light).setNormal(p, 0, 0, 1);
        }
    }

    /** A disc's edge: a band round it from z0 to z1 (its texture's outer ring). */
    public static void rim(VertexConsumer v, PoseStack.Pose p, float cx, float cy, float r, float z0, float z1, int light, int overlay) {
        for (int i = 0; i < SEG; i++) {
            float a0 = i * Mth.TWO_PI / SEG, a1 = (i + 1) * Mth.TWO_PI / SEG;
            float x0 = cx + Mth.cos(a0) * r, y0 = cy + Mth.sin(a0) * r, x1 = cx + Mth.cos(a1) * r, y1 = cy + Mth.sin(a1) * r;
            float nx = Mth.cos((a0 + a1) / 2), ny = Mth.sin((a0 + a1) / 2);
            v.addVertex(p, x0, y0, z0).setColor(tint).setUv(0.98F, 0.5F).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, 0);
            v.addVertex(p, x1, y1, z0).setColor(tint).setUv(0.98F, 0.5F).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, 0);
            v.addVertex(p, x1, y1, z1).setColor(tint).setUv(0.99F, 0.5F).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, 0);
            v.addVertex(p, x0, y0, z1).setColor(tint).setUv(0.99F, 0.5F).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, 0);
        }
    }

    /** A whole record in the XY plane: vinyl both sides, its edge, its label both sides. */
    public static void record(MultiBufferSource buffers, PoseStack.Pose p, ItemStack stack, float cx, float cy, float r, float z, float thick, int light, int overlay) {
        if (Boolean.TRUE.equals(stack.get(com.example.skyblocks.ModComponents.PICTURE.get())) && stack.is(com.example.skyblocks.ModItems.BURNED_RECORD.get())) {
            picture(buffers, p, stack, cx, cy, r, z, thick, light, overlay);
            return;
        }
        int colour = vinyl(stack); // (coloured vinyl: the pale vinyl in its colour)
        boolean blank = stack.is(com.example.skyblocks.ModItems.BLANK_RECORD.get()); // (a dyed blank: smooth, its label blank)
        VertexConsumer v = buffers.getBuffer(RenderType.entityCutoutNoCull(blank ? (colour == -1 ? BLANK : BLANK_LIGHT) : colour == -1 ? VINYL : VINYL_LIGHT));
        tint = colour;
        disc(v, p, cx, cy, r, z + thick / 2, true, light, overlay);
        disc(v, p, cx, cy, r, z - thick / 2, false, light, overlay);
        rim(v, p, cx, cy, r, z - thick / 2, z + thick / 2, light, overlay);
        tint = -1;
        VertexConsumer l = buffers.getBuffer(RenderType.entityCutoutNoCull(blank ? BLANK_LABEL : label(stack)));
        float lr = r * 0.36F;
        disc(l, p, cx, cy, lr, z + thick / 2 + 0.0015F, true, light, overlay);
        disc(l, p, cx, cy, lr, z - thick / 2 - 0.0015F, false, light, overlay);
        // (its spindle hole)
        VertexConsumer h = buffers.getBuffer(RenderType.entityCutoutNoCull(VINYL));
        disc(h, p, cx, cy, r * 0.03F, z + thick / 2 + 0.003F, true, light, overlay);
        disc(h, p, cx, cy, r * 0.03F, z - thick / 2 - 0.003F, false, light, overlay);
    }

    /**
     * A picture disc: its cover printed across the whole record, both sides, under clear vinyl - its grooves a faint sheen
     * over the picture, its edge clear.
     */
    private static void picture(MultiBufferSource buffers, PoseStack.Pose p, ItemStack stack, float cx, float cy, float r, float z, float thick, int light, int overlay) {
        VertexConsumer pic = buffers.getBuffer(RenderType.entityCutoutNoCull(label(stack)));
        disc(pic, p, cx, cy, r, z + thick / 2, true, light, overlay);
        disc(pic, p, cx, cy, r, z - thick / 2, false, light, overlay);
        VertexConsumer clear = buffers.getBuffer(RenderType.entityCutoutNoCull(VINYL_LIGHT));
        tint = 0xFFE6E6E6;
        rim(clear, p, cx, cy, r, z - thick / 2, z + thick / 2, light, overlay);
        VertexConsumer sheen = buffers.getBuffer(RenderType.entityTranslucent(VINYL_LIGHT));
        tint = 0x40FFFFFF;
        ring(sheen, p, cx, cy, r * 0.38F, r * 0.97F, r, z + thick / 2 + 0.0015F, light, overlay);
        tint = -1;
        VertexConsumer h = buffers.getBuffer(RenderType.entityCutoutNoCull(VINYL));
        disc(h, p, cx, cy, r * 0.03F, z + thick / 2 + 0.003F, true, light, overlay);
        disc(h, p, cx, cy, r * 0.03F, z - thick / 2 - 0.003F, false, light, overlay);
    }

    /** A box, x0..x1 etc., its faces the whole of the texture (each), facing out. */
    public static void box(VertexConsumer v, PoseStack.Pose p, float x0, float y0, float z0, float x1, float y1, float z1, float u0, float v0, float u1, float v1, int light, int overlay) {
        // north (-z), south (+z), west (-x), east (+x), down, up
        quad(v, p, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, u0, v0, u1, v1, light, overlay);
        quad(v, p, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, u0, v0, u1, v1, light, overlay);
        quad(v, p, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, u0, v0, u1, v1, light, overlay);
        quad(v, p, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, u0, v0, u1, v1, light, overlay);
        quad(v, p, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, u0, v0, u1, v1, light, overlay);
        quad(v, p, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, u0, v0, u1, v1, light, overlay);
    }

    /** A quad: a (u0, v1), b (u1, v1), c (u1, v0), d (u0, v0). */
    public static void quad(VertexConsumer v, PoseStack.Pose p, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                            float dx, float dy, float dz, float nx, float ny, float nz, float u0, float v0, float u1, float v1, int light, int overlay) {
        v.addVertex(p, ax, ay, az).setColor(-1).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        v.addVertex(p, bx, by, bz).setColor(-1).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        v.addVertex(p, cx, cy, cz).setColor(-1).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        v.addVertex(p, dx, dy, dz).setColor(-1).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
    }

    private static void vert(VertexConsumer v, PoseStack.Pose p, float x, float y, float z, float u, float vv, float nz, int light, int overlay) {
        v.addVertex(p, x, y, z).setColor(tint).setUv(u, vv).setOverlay(overlay).setLight(light).setNormal(p, 0, 0, nz);
    }
}
