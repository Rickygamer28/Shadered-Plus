package com.example.skyblocks.client;

import com.example.skyblocks.OiiaCatEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

/**
 * What the cat companion wears on its head, and its tongue: drawn in its head's space (the model's units, at rest -
 * the head bone's pose put on first), so they move with its head. A beanie in its leather's dye colour (ribbed, a
 * rolled cuff, a pom-pom; its ears poking through); a crown of the flower it was given, on a leafy vine; a tiny
 * jack-o'-lantern. Its tongue: lapping at its water.
 */
final class OiiaCatHat {
    private OiiaCatHat() {}

    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/misc/white.png");
    /** The crown of its head (between the ears), and the mouth (model units). */
    private static final float CX = 1.2F, CY = 32.4F, CZ = 18.4F, MX = -0.8F, MY = 21.9F, MZ = 26.6F;
    private static final int LON = 18, LAT = 5;
    private static final float[] COS = new float[LON + 1], SIN = new float[LON + 1];

    static {
        for (int i = 0; i <= LON; i++) {
            COS[i] = Mth.cos(i * Mth.TWO_PI / LON);
            SIN[i] = Mth.sin(i * Mth.TWO_PI / LON);
        }
    }

    /** Its hat, if it has one (pose: the head's). */
    static void draw(OiiaCatEntity cat, PoseStack pose, MultiBufferSource buffers, int light) {
        ItemStack hat = cat.hat();
        switch (OiiaCatEntity.hatKind(hat)) {
            case 1 -> beanie(pose.last(), buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE)),
                    net.minecraft.world.item.component.DyedItemColor.getOrDefault(hat, 0xFFA06540), light);
            case 2 -> crown(pose.last(), buffers, hat, light);
            case 3 -> pumpkin(pose.last(), buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS)), light);
            default -> {}
        }
    }

    /** Its tongue, lapping (0 in .. 1 out and curled down). */
    static void tongue(PoseStack pose, MultiBufferSource buffers, int light, float out) {
        if (out <= 0.02F) return;
        VertexConsumer v = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        pose.pushPose();
        pose.translate(MX, MY, MZ);
        pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(25.0F + 40.0F * out)); // (out and curling down)
        box(pose.last(), v, -0.7F, -0.15F, -0.3F, 0.7F, 0.25F, 2.4F * out, 0xFFE0707E, 0xFFC85A68, light);
        pose.popPose();
    }

    /** A knitted beanie: a ribbed dome, a rolled cuff round its base, a pom-pom on top. */
    private static void beanie(PoseStack.Pose p, VertexConsumer v, int colour, int light) {
        float rx = 4.7F, rz = 5.1F, h = 3.6F;
        for (int j = 0; j < LAT; j++) {
            float a0 = j * Mth.HALF_PI / LAT, a1 = (j + 1) * Mth.HALF_PI / LAT;
            float c0 = Mth.cos(a0), c1 = Mth.cos(a1), y0 = CY + h * Mth.sin(a0), y1 = CY + h * Mth.sin(a1);
            for (int i = 0; i < LON; i++) {
                int c = shade(colour, (i % 2 == 0 ? 1.0F : 0.88F) * (0.86F + 0.14F * Mth.sin(a1))); // (its ribs)
                quad(p, v, CX + rx * COS[i] * c0, y0, CZ + rz * SIN[i] * c0, CX + rx * COS[i + 1] * c0, y0, CZ + rz * SIN[i + 1] * c0,
                        CX + rx * COS[i + 1] * c1, y1, CZ + rz * SIN[i + 1] * c1, CX + rx * COS[i] * c1, y1, CZ + rz * SIN[i] * c1, c, light);
            }
        }
        // its cuff: a fatter band round the base
        float cr = 1.1F;
        for (int i = 0; i < LON; i++) {
            int c = shade(colour, 0.78F);
            float x0 = CX + rx * cr * COS[i], z0 = CZ + rz * cr * SIN[i], x1 = CX + rx * cr * COS[i + 1], z1 = CZ + rz * cr * SIN[i + 1];
            quad(p, v, x0, CY - 0.9F, z0, x1, CY - 0.9F, z1, x1, CY + 0.9F, z1, x0, CY + 0.9F, z0, c, light);
            quad(p, v, x0, CY + 0.9F, z0, x1, CY + 0.9F, z1, CX + rx * COS[i + 1], CY + 0.9F, CZ + rz * SIN[i + 1], CX + rx * COS[i], CY + 0.9F,
                    CZ + rz * SIN[i], shade(colour, 0.9F), light);
        }
        // its pom-pom
        float pr = 1.35F, py = CY + h + 0.9F;
        int pc = shade(colour, 1.12F);
        for (int j = 0; j < 4; j++) {
            float a0 = -Mth.HALF_PI + j * Mth.PI / 4, a1 = a0 + Mth.PI / 4;
            for (int i = 0; i < LON; i += 2) {
                int k = Math.min(LON, i + 2);
                float c0 = Mth.cos(a0) * pr, c1 = Mth.cos(a1) * pr, y0 = py + Mth.sin(a0) * pr, y1 = py + Mth.sin(a1) * pr;
                quad(p, v, CX + c0 * COS[i], y0, CZ + c0 * SIN[i], CX + c0 * COS[k], y0, CZ + c0 * SIN[k], CX + c1 * COS[k], y1, CZ + c1 * SIN[k],
                        CX + c1 * COS[i], y1, CZ + c1 * SIN[i], shade(pc, (j + i / 2) % 2 == 0 ? 1.0F : 0.92F), light);
            }
        }
    }

    /** A crown of the flower: eight of them round its head on a leafy vine. */
    private static void crown(PoseStack.Pose p, MultiBufferSource buffers, ItemStack flower, int light) {
        float rx = 6.7F, rz = 7.0F, y = CY - 0.9F;
        VertexConsumer vine = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        for (int i = 0; i < LON; i++) {
            float x0 = CX + rx * COS[i], z0 = CZ + rz * SIN[i], x1 = CX + rx * COS[i + 1], z1 = CZ + rz * SIN[i + 1];
            int c = i % 3 == 0 ? 0xFF4F8A36 : 0xFF3E7A2E;
            quad(p, vine, x0, y - 0.35F, z0, x1, y - 0.35F, z1, x1, y + 0.35F, z1, x0, y + 0.35F, z0, c, light);
        }
        net.minecraft.world.level.block.Block block = net.minecraft.world.level.block.Block.byItem(flower.getItem());
        TextureAtlasSprite s = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(block.defaultBlockState());
        VertexConsumer v = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        for (int k = 0; k < 8; k++) {
            float a = k * Mth.TWO_PI / 8 + 0.2F;
            float fx = CX + rx * Mth.cos(a), fz = CZ + rz * Mth.sin(a), half = 1.5F;
            // (two crossed cards, like a flower in the world, sitting on the vine)
            for (int c = 0; c < 2; c++) {
                float ang = a + (c == 0 ? 0.785F : -0.785F), dx = Mth.cos(ang) * half, dz = Mth.sin(ang) * half;
                sprite(p, v, s, fx - dx, y - 0.2F, fz - dz, fx + dx, y - 0.2F, fz + dz, fx + dx, y + 2.8F, fz + dz, fx - dx, y + 2.8F, fz - dz, light);
            }
        }
    }

    /** A tiny jack-o'-lantern, its face to the front. */
    private static void pumpkin(PoseStack.Pose p, VertexConsumer v, int light) {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        TextureAtlasSprite side = atlas.apply(ResourceLocation.withDefaultNamespace("block/pumpkin_side")),
                top = atlas.apply(ResourceLocation.withDefaultNamespace("block/pumpkin_top")),
                face = atlas.apply(ResourceLocation.withDefaultNamespace("block/carved_pumpkin"));
        float x0 = CX - 2.6F, x1 = CX + 2.6F, y0 = CY + 0.4F, y1 = CY + 4.8F, z0 = CZ - 2.6F, z1 = CZ + 2.6F;
        sprite(p, v, face, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, light); // front (+z)
        sprite(p, v, side, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, light);
        sprite(p, v, side, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, light);
        sprite(p, v, side, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, light);
        sprite(p, v, top, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, light);
        sprite(p, v, top, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, light);
        // its stem
        TextureAtlasSprite stem = atlas.apply(ResourceLocation.withDefaultNamespace("block/pumpkin_stem"));
        float sx0 = CX - 0.4F, sx1 = CX + 0.4F, sz0 = CZ - 0.4F, sz1 = CZ + 0.4F, sy1 = y1 + 1.3F;
        sprite(p, v, stem, sx0, y1, sz1, sx1, y1, sz1, sx1, sy1, sz1, sx0, sy1, sz1, light);
        sprite(p, v, stem, sx1, y1, sz0, sx0, y1, sz0, sx0, sy1, sz0, sx1, sy1, sz0, light);
        sprite(p, v, stem, sx1, y1, sz1, sx1, y1, sz0, sx1, sy1, sz0, sx1, sy1, sz1, light);
        sprite(p, v, stem, sx0, y1, sz0, sx0, y1, sz1, sx0, sy1, sz1, sx0, sy1, sz0, light);
    }

    /** A box, x0..x1 etc.: its top and sides one colour, underneath another. */
    private static void box(PoseStack.Pose p, VertexConsumer v, float x0, float y0, float z0, float x1, float y1, float z1, int top, int under, int light) {
        quad(p, v, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, top, light);
        quad(p, v, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, under, light);
        quad(p, v, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, top, light);
        quad(p, v, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, under, light);
        quad(p, v, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, under, light);
    }

    private static void quad(PoseStack.Pose p, VertexConsumer v, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                             float dx, float dy, float dz, int colour, int light) {
        float[] n = normal(ax, ay, az, bx, by, bz, cx, cy, cz);
        v.addVertex(p, ax, ay, az).setColor(colour).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, n[0], n[1], n[2]);
        v.addVertex(p, bx, by, bz).setColor(colour).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, n[0], n[1], n[2]);
        v.addVertex(p, cx, cy, cz).setColor(colour).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, n[0], n[1], n[2]);
        v.addVertex(p, dx, dy, dz).setColor(colour).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, n[0], n[1], n[2]);
    }

    /** A quad with a block texture (bottom-left, bottom-right, top-right, top-left). */
    private static void sprite(PoseStack.Pose p, VertexConsumer v, TextureAtlasSprite s, float ax, float ay, float az, float bx, float by, float bz,
                               float cx, float cy, float cz, float dx, float dy, float dz, int light) {
        float[] n = normal(ax, ay, az, bx, by, bz, cx, cy, cz);
        v.addVertex(p, ax, ay, az).setColor(-1).setUv(s.getU0(), s.getV1()).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, n[0], n[1], n[2]);
        v.addVertex(p, bx, by, bz).setColor(-1).setUv(s.getU1(), s.getV1()).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, n[0], n[1], n[2]);
        v.addVertex(p, cx, cy, cz).setColor(-1).setUv(s.getU1(), s.getV0()).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, n[0], n[1], n[2]);
        v.addVertex(p, dx, dy, dz).setColor(-1).setUv(s.getU0(), s.getV0()).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, n[0], n[1], n[2]);
    }

    private static final float[] N = new float[3];

    private static float[] normal(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz) {
        float ux = bx - ax, uy = by - ay, uz = bz - az, vx = cx - ax, vy = cy - ay, vz = cz - az;
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float l = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-6F) {
            N[0] = 0;
            N[1] = 1;
            N[2] = 0;
        } else {
            N[0] = nx / l;
            N[1] = ny / l;
            N[2] = nz / l;
        }
        return N;
    }

    private static int shade(int c, float k) {
        int r = Math.min(255, (int) ((c >> 16 & 255) * k)), g = Math.min(255, (int) ((c >> 8 & 255) * k)), b = Math.min(255, (int) ((c & 255) * k));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }
}
