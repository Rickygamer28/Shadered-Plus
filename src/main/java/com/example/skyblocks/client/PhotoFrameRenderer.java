package com.example.skyblocks.client;

import com.example.skyblocks.ModComponents;
import com.example.skyblocks.PhotoFrameBlock;
import com.example.skyblocks.PhotoFrameBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Photo frames: the picture in each; and the bigger frames themselves (the small ones are block models) - medium in light
 * wood, large gilded; on a wall, two or three blocks wide; standing, on a wooden easel, leaning back a little.
 */
public class PhotoFrameRenderer implements BlockEntityRenderer<PhotoFrameBlockEntity> {
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/misc/white.png");
    private static final ResourceLocation BIRCH = ResourceLocation.withDefaultNamespace("block/birch_planks");
    private static final ResourceLocation GOLD = ResourceLocation.withDefaultNamespace("block/gold_block");
    private static final ResourceLocation EASEL = ResourceLocation.withDefaultNamespace("block/stripped_spruce_log");

    public PhotoFrameRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(PhotoFrameBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof PhotoFrameBlock)) {
            return;
        }
        if (!EntitySightCulling.inView(getRenderBoundingBox(be))) return; // (hidden behind walls)
        ModComponents.Photo photo = be.photo();
        String caption = be.caption();
        // (far off - a photo is a few pixels there - its picture isn't fetched, nor a slideshow's next: the frame alone)
        boolean far = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(be.getBlockPos().getCenter()) > 64 * 64;
        // an album in it: its photos in turn, a few seconds each, the next fading in over the last moment
        next = null;
        fade = 0.0F;
        if (!far && !be.album().isEmpty() && be.getLevel() != null) {
            java.util.List<net.minecraft.world.item.ItemStack> photos = com.example.skyblocks.AlbumItem.album(be.album()).photos();
            if (!photos.isEmpty()) {
                float t = (be.getLevel().getGameTime() + partialTick) / SLIDE;
                int n = photos.size(), i = (int) Math.floorMod((long) Math.floor(t), (long) n);
                float f = t - (float) Math.floor(t);
                photo = photos.get(i).get(com.example.skyblocks.ModComponents.PHOTO.get());
                caption = com.example.skyblocks.PhotoItem.caption(photos.get(i));
                if (n > 1 && f > 1.0F - FADE) {
                    ModComponents.Photo after = photos.get((i + 1) % n).get(com.example.skyblocks.ModComponents.PHOTO.get());
                    next = after == null ? null : PhotoCache.get(after.id());
                    fade = (f - (1.0F - FADE)) / FADE;
                    if (fade > 0.5F && f > 1.0F - FADE / 2) { // (its caption changing halfway through)
                        caption = com.example.skyblocks.PhotoItem.caption(photos.get((i + 1) % n));
                    }
                }
            }
        }
        ResourceLocation tex = photo == null ? null : far ? PhotoCache.loaded(photo.id()) : PhotoCache.get(photo.id());
        // its shape: the photo's (an album's slideshow: a classic frame, each photo fitted in it); developing, if just printed
        boolean slideshow = !be.album().isEmpty();
        float aspect = slideshow ? PhotoLook.aspect(null) : PhotoLook.aspect(photo);
        picAspect = PhotoLook.aspect(photo);
        develop = PhotoLook.developed(photo, partialTick);
        if (be.glow()) { // (glowing: full brightness)
            light = net.minecraft.client.renderer.LightTexture.FULL_BRIGHT;
        }
        PhotoFrameBlock.Size size = state.getValue(PhotoFrameBlock.SIZE);
        boolean standing = state.getValue(PhotoFrameBlock.STANDING);
        poseStack.pushPose();
        poseStack.translate(0.5F, 0, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - state.getValue(PhotoFrameBlock.FACING).toYRot()));
        poseStack.translate(-0.5F, 0, -0.5F);
        // (as built facing north: the picture's front towards -z)
        if (size == PhotoFrameBlock.Size.SMALL) {
            // (the picture in the room it has: on a wall 12 x 12 pixels round the block's middle, standing 8 x 8 on its foot)
            float[] r = standing ? PhotoLook.fit(4 / 16.0F, 2 / 16.0F, 12 / 16.0F, 10 / 16.0F, aspect, true)
                    : PhotoLook.fit(2 / 16.0F, 2 / 16.0F, 14 / 16.0F, 14 / 16.0F, aspect, false);
            float x0 = r[0], x1 = r[2], y0 = r[1], y1 = r[3];
            float z = (standing ? 7.48F : 14.98F) / 16.0F;
            if (tex != null) {
                float[] p = slideshow ? PhotoLook.fit(x0, y0, x1, y1, picAspect, false) : r;
                if (slideshow) picture(buffers.getBuffer(RenderType.entitySolid(WHITE)), poseStack.last(), x0, y0, x1, y1, z + 0.001F, light, overlay);
                picture(buffers.getBuffer(RenderType.entitySolid(tex)), poseStack.last(), p[0], p[1], p[2], p[3], z, light, overlay);
                fadeIn(buffers, poseStack.last(), x0, y0, x1, y1, z - 0.001F, light, overlay);
                veil(buffers, poseStack.last(), p[0], p[1], p[2], p[3], z - 0.0015F, light, overlay);
            }
            if (!standing && !caption.isEmpty()) { // (its plate under it, on the wall)
                TextureAtlasSprite wood = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(BIRCH);
                plate(buffers, poseStack, wood, 0xFF6B5238, 0xFFF0E6D2, 0.5F, 1.8F / 16, 1.4F / 16, 7.0F / 16, 1.0F - 0.5F / 16, caption, light, overlay);
            }
            poseStack.popPose();
            return;
        }
        boolean large = size == PhotoFrameBlock.Size.LARGE;
        TextureAtlasSprite wood = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(large ? GOLD : BIRCH);
        VertexConsumer solid = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
        float w, h, border = large ? 2.2F / 16 : 1.6F / 16, depth = large ? 2.0F / 16 : 1.5F / 16;
        if (standing) {
            // an easel: two front legs and a back one, a ledge; the picture resting on it, leaning back
            float side = large ? 1.5F : 1.0F;
            w = aspect >= 1.0F ? side : side * aspect; // (its long side: across, or up for a tall one)
            h = aspect >= 1.0F ? side / aspect : side;
            float base = large ? 0.55F : 0.5F, top = base + h + border * 2;
            TextureAtlasSprite leg = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(EASEL);
            poseStack.pushPose();
            poseStack.translate(0.5F, 0, 0.5F);
            poseStack.mulPose(Axis.XP.rotationDegrees(10.0F)); // (leaning back: its top towards +z)
            float half = w / 2 + border, legW = 1.2F / 16;
            // (the front legs just behind the picture, showing above and below it)
            box(solid, poseStack.last(), leg, -half * 0.75F - legW / 2, 0, depth, -half * 0.75F + legW / 2, top + 0.1F, depth + legW, 0xFFFFFFFF, light, overlay);
            box(solid, poseStack.last(), leg, half * 0.75F - legW / 2, 0, depth, half * 0.75F + legW / 2, top + 0.1F, depth + legW, 0xFFFFFFFF, light, overlay);
            box(solid, poseStack.last(), leg, -half - 0.05F, base - border - 1.6F / 16, -2.4F / 16, half + 0.05F, base - border, 0.4F / 16, 0xFFFFFFFF, light,
                    overlay); // (the ledge)
            frame(solid, buffers, poseStack.last(), wood, tex, -w / 2, base, w / 2, base + h, 0, border, depth, light, overlay);
            if (!caption.isEmpty()) { // (its plate on the front of the ledge)
                plate(buffers, poseStack, wood, large ? 0xFFFFFFFF : 0xFFB8A27A, 0xFF3A2A1A, 0.0F, base - border - 0.1F / 16, 1.4F / 16, w * 0.7F,
                        -2.4F / 16, caption, light, overlay);
            }
            poseStack.popPose();
            poseStack.pushPose();
            poseStack.translate(0.5F, 0, 0.5F + 0.62F);
            poseStack.mulPose(Axis.XP.rotationDegrees(-13.0F)); // (the back leg, from behind up to the top, sloping the other way)
            box(solid, poseStack.last(), leg, -legW / 2, 0, 0, legW / 2, top * 0.9F, legW, 0xFFFFFFFF, light, overlay);
            poseStack.popPose();
        } else {
            // on the wall: centred on its block, two (three) blocks wide
            float side = large ? 3.0F : 2.0F;
            float wi = aspect >= 1.0F ? side - 2 * border : (side - 2 * border) * aspect; // (the picture itself exactly its shape, the frame round it)
            float hi = aspect >= 1.0F ? (side - 2 * border) / aspect : side - 2 * border;
            w = wi + 2 * border;
            h = hi + 2 * border;
            frame(solid, buffers, poseStack.last(), wood, tex, 0.5F - wi / 2, 0.5F - hi / 2, 0.5F + wi / 2, 0.5F + hi / 2,
                    1.0F - depth, border, depth, light, overlay);
            if (!caption.isEmpty()) { // (its plate under it, on the wall)
                float ph = large ? 3.0F / 16 : 2.2F / 16;
                plate(buffers, poseStack, wood, large ? 0xFFFFFFFF : 0xFFB8A27A, 0xFF3A2A1A, 0.5F, 0.5F - h / 2 - 0.5F / 16, ph, w * 0.6F, 1.0F - 0.7F / 16, caption,
                        light, overlay);
            }
        }
        poseStack.popPose();
    }

    /**
     * A frame round the picture area (x0, y0) .. (x1, y1), its front at z (the picture just behind it), the border round it,
     * as deep as given (towards +z); a white backing; the photo if there is one.
     */
    private static void frame(VertexConsumer solid, MultiBufferSource buffers, PoseStack.Pose pose, TextureAtlasSprite wood, ResourceLocation tex,
                              float x0, float y0, float x1, float y1, float z, float b, float depth, int light, int overlay) {
        int c = 0xFFFFFFFF;
        box(solid, pose, wood, x0 - b, y1, z, x1 + b, y1 + b, z + depth, c, light, overlay);
        box(solid, pose, wood, x0 - b, y0 - b, z, x1 + b, y0, z + depth, c, light, overlay);
        box(solid, pose, wood, x0 - b, y0, z, x0, y1, z + depth, c, light, overlay);
        box(solid, pose, wood, x1, y0, z, x1 + b, y1, z + depth, c, light, overlay);
        float back = z + depth * 0.5F;
        VertexConsumer white = buffers.getBuffer(RenderType.entitySolid(WHITE));
        picture(white, pose, x0, y0, x1, y1, back, light, overlay);
        if (tex != null) {
            float[] p = PhotoLook.fit(x0, y0, x1, y1, picAspect, false); // (the whole of it, if it's its own frame; fitted in, in a slideshow)
            picture(buffers.getBuffer(RenderType.entitySolid(tex)), pose, p[0], p[1], p[2], p[3], back - 0.002F, light, overlay);
            fadeIn(buffers, pose, x0, y0, x1, y1, back - 0.003F, light, overlay);
            veil(buffers, pose, p[0], p[1], p[2], p[3], back - 0.0035F, light, overlay);
        }
    }

    /** (This frame's photo's shape, and how developed it is.) */
    private static float picAspect = 4.0F / 3.0F, develop = 1.0F;

    /** A just-printed photo's veil, clearing as it develops (PhotoLook). */
    private static void veil(MultiBufferSource buffers, PoseStack.Pose pose, float x0, float y0, float x1, float y1, float z, int light, int overlay) {
        int c = PhotoLook.veil(develop);
        if (c == 0) return;
        int a = c >>> 24, r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
        vc.addVertex(pose, x1, y1, z).setColor(r, g, b, a).setUv(0, 0).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x1, y0, z).setColor(r, g, b, a).setUv(0, 1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x0, y0, z).setColor(r, g, b, a).setUv(1, 1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x0, y1, z).setColor(r, g, b, a).setUv(1, 0).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
    }

    /** How long each of an album's photos is shown (ticks); the part of that the next one fades in over. */
    private static final float SLIDE = 100.0F, FADE = 0.2F;
    /** (This frame's next photo, fading in - and how far - if it's showing an album.) */
    private static ResourceLocation next;
    private static float fade;

    /** The next of an album's photos, fading in over this one. */
    private static void fadeIn(MultiBufferSource buffers, PoseStack.Pose pose, float x0, float y0, float x1, float y1, float z, int light, int overlay) {
        if (next == null || fade <= 0.0F) {
            return;
        }
        int a = Math.round(Math.min(1.0F, fade) * 255.0F);
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(next));
        vc.addVertex(pose, x1, y1, z).setColor(255, 255, 255, a).setUv(0, 0).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x1, y0, z).setColor(255, 255, 255, a).setUv(0, 1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x0, y0, z).setColor(255, 255, 255, a).setUv(1, 1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x0, y1, z).setColor(255, 255, 255, a).setUv(1, 0).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
    }

    /**
     * A small name plate with the caption engraved on it: centred at x, its top at y, this high, at most this wide (as
     * wide as its words need), its front at z (half a pixel thick, behind towards +z).
     */
    private static void plate(MultiBufferSource buffers, PoseStack pose, TextureAtlasSprite wood, int tint, int ink, float x, float top, float high, float most,
                              float z, String caption, int light, int overlay) {
        net.minecraft.client.gui.Font font = Minecraft.getInstance().font;
        float scale = high * 0.6F / 9.0F, pad = high * 0.5F;
        String text = caption;
        int fits = (int) ((most - pad * 2) / scale);
        if (font.width(text) > fits) {
            text = font.plainSubstrByWidth(text, fits - font.width("...")) + "...";
        }
        float wide = Math.max(high * 2.5F, font.width(text) * scale + pad * 2);
        VertexConsumer solid = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
        box(solid, pose.last(), wood, x - wide / 2, top - high, z, x + wide / 2, top, z + 0.5F / 16, tint, light, overlay);
        pose.pushPose();
        pose.translate(x, top - high / 2, z - 0.002F);
        pose.mulPose(Axis.YP.rotationDegrees(180.0F)); // (facing out, -z; read left to right from in front)
        pose.scale(scale, -scale, scale);
        font.drawInBatch(text, -font.width(text) / 2.0F, -4.0F, ink, false, pose.last().pose(), buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, light);
        pose.popPose();
    }

    /** The picture (or the backing) facing -z, at z. */
    private static void picture(VertexConsumer vc, PoseStack.Pose pose, float x0, float y0, float x1, float y1, float z, int light, int overlay) {
        v(vc, pose, x1, y1, z, 0, 0, light, overlay);
        v(vc, pose, x1, y0, z, 0, 1, light, overlay);
        v(vc, pose, x0, y0, z, 1, 1, light, overlay);
        v(vc, pose, x0, y1, z, 1, 0, light, overlay);
    }

    private static void v(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v, int light, int overlay) {
        vc.addVertex(pose, x, y, z).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
    }

    /** A box (blocks) with a block texture: each side the part of the sprite as big as it (wound to be seen from outside). */
    private static void box(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sp, float x0, float y0, float z0, float x1, float y1, float z1,
                            int colour, int light, int overlay) {
        float ux = Math.min(1, x1 - x0), uy = Math.min(1, y1 - y0), uz = Math.min(1, z1 - z0);
        q(vc, pose, sp, colour, light, overlay, 0, 1, 0, ux, uz, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        q(vc, pose, sp, colour, light, overlay, 0, -1, 0, ux, uz, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1);
        q(vc, pose, sp, colour, light, overlay, 0, 0, -1, ux, uy, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0);
        q(vc, pose, sp, colour, light, overlay, 0, 0, 1, ux, uy, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1);
        q(vc, pose, sp, colour, light, overlay, -1, 0, 0, uz, uy, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1);
        q(vc, pose, sp, colour, light, overlay, 1, 0, 0, uz, uy, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0);
    }

    /** Corners: top-left, bottom-left, bottom-right, top-right (as seen from outside). */
    private static void q(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sp, int colour, int light, int overlay, float nx, float ny, float nz,
                          float uw, float vh, float... p) {
        float u0 = sp.getU(0), u1 = sp.getU(uw), v0 = sp.getV(0), v1 = sp.getV(vh);
        float[][] uv = {{u0, v0}, {u0, v1}, {u1, v1}, {u1, v0}};
        for (int i = 0; i < 4; i++) {
            vc.addVertex(pose, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).setColor(colour).setUv(uv[i][0], uv[i][1]).setOverlay(overlay).setLight(light)
                    .setNormal(pose, nx, ny, nz);
        }
    }

    @Override
    public AABB getRenderBoundingBox(PhotoFrameBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(1.8); // (a tall photo on a large frame reaches a block and a half up and down)
    }
}
