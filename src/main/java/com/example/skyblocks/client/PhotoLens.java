package com.example.skyblocks.client;

import net.minecraft.client.Minecraft;

/**
 * A photo's lens work, from how far away each of its pixels is (the world's depth, read on the frame it's taken, just
 * after the world is drawn - before the game clears it for the hand and HUD): in the dark, a flash - what's near lit up,
 * less and less further off, the sky untouched; and portrait focus - what the camera's pointed at sharp, the rest blurred
 * more the further it is in front of it or behind it. (With a shader pack the depth may not be the world's: then neither.)
 */
final class PhotoLens {
    private PhotoLens() {}

    /** The last depth read: each pixel's distance in blocks (the sky: far), for a picture w x h; null if none usable. */
    private static float[] depth;
    private static int depthW, depthH;

    static void clear() {
        depth = null;
    }

    /**
     * Reads the main picture's depth over the part (ox, oy, cw, ch) of it that'll be the photo (rows from the top), into
     * w x h distances. Called on the render thread, the world just drawn.
     */
    static void readDepth(int ox, int oy, int cw, int ch, int w, int h) {
        depth = null;
        Minecraft mc = Minecraft.getInstance();
        com.mojang.blaze3d.pipeline.RenderTarget target = mc.getMainRenderTarget();
        if (cw <= 0 || ch <= 0 || !target.useDepth) return;
        java.nio.FloatBuffer px = org.lwjgl.system.MemoryUtil.memAllocFloat(cw * ch);
        try {
            int was = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING);
            com.mojang.blaze3d.platform.GlStateManager._glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, target.frameBufferId);
            com.mojang.blaze3d.platform.GlStateManager._glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, 0);
            com.mojang.blaze3d.platform.GlStateManager._pixelStore(org.lwjgl.opengl.GL11.GL_PACK_ALIGNMENT, 4);
            org.lwjgl.opengl.GL11.glReadPixels(ox, target.height - oy - ch, cw, ch, org.lwjgl.opengl.GL11.GL_DEPTH_COMPONENT, org.lwjgl.opengl.GL11.GL_FLOAT, px);
            com.mojang.blaze3d.platform.GlStateManager._glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, was);
            float near = 0.05F, far = Math.max(16.0F, mc.gameRenderer.getDepthFar());
            float[] out = new float[w * h];
            int sky = 0;
            float lo = 1, hi = 0;
            for (int y = 0; y < h; y++) {
                int row = ch - 1 - Math.min(ch - 1, (int) ((y + 0.5F) * ch / h)); // (the card's rows: bottom first)
                for (int x = 0; x < w; x++) {
                    int col = Math.min(cw - 1, (int) ((x + 0.5F) * cw / w));
                    float d = px.get(row * cw + col);
                    lo = Math.min(lo, d);
                    hi = Math.max(hi, d);
                    if (d >= 0.99999F) {
                        out[y * w + x] = far;
                        sky++;
                    } else {
                        float z = d * 2.0F - 1.0F;
                        out[y * w + x] = 2.0F * near * far / (far + near - z * (far - near));
                    }
                }
            }
            if (hi - lo < 1e-6F || sky == w * h) return; // (nothing to go on: the depth isn't the world's)
            depth = out;
            depthW = w;
            depthH = h;
        } catch (RuntimeException e) {
            depth = null;
        } finally {
            org.lwjgl.system.MemoryUtil.memFree(px);
        }
    }

    /** The depth read for a w x h picture (and forgotten: each is used once), or null. */
    static float[] takeDepth(int w, int h) {
        float[] d = depth;
        depth = null;
        return d != null && depthW == w && depthH == h ? d : null;
    }

    /** Whether a picture's dark enough for the flash (its average brightness low). */
    static boolean dark(int[] rgb) {
        long sum = 0;
        for (int i = 0; i < rgb.length; i += 3) {
            int c = rgb[i];
            sum += ((c >> 16 & 255) * 3 + (c >> 8 & 255) * 6 + (c & 255)) / 10;
        }
        return sum / (float) ((rgb.length + 2) / 3) < 46;
    }

    /**
     * The flash: what's near lit up - brought up to a well-lit brightness, its own colours kept, a touch warm - less and
     * less further off (falling away with distance), the sky as it was.
     */
    static void flash(int[] rgb, float[] depth, int w, int h) {
        for (int i = 0; i < rgb.length; i++) {
            float d = depth[i];
            if (d > 200.0F) continue;
            float e = (float) Math.exp(-d / 6.0);
            int c = rgb[i];
            float r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            float lum = 0.3F * r + 0.59F * g + 0.11F * b;
            float gain = Math.max(1.0F, Math.min(16.0F, 190.0F * e / Math.max(lum, 5.0F))); // (up to what a flash lights it to, there)
            float lift = 10.0F * e;
            rgb[i] = Math.min(255, (int) (r * gain + lift)) << 16 | Math.min(255, (int) (g * gain * 0.98F + lift)) << 8 | Math.min(255, (int) (b * gain * 0.93F + lift * 0.9F));
        }
    }

    /**
     * Portrait focus: what's in the middle sharp, everything else blurred by how far it is from that distance (in front
     * or behind) - three blur strengths made once, each pixel mixed from them by how out of focus it is.
     */
    static void focus(int[] rgb, float[] depth, int w, int h) {
        // (the distance in focus: the nearest of the middle's few pixels - what you're pointing at)
        float f = Float.MAX_VALUE;
        for (int y = h / 2 - 3; y <= h / 2 + 3; y++) {
            for (int x = w / 2 - 3; x <= w / 2 + 3; x++) {
                f = Math.min(f, depth[y * w + x]);
            }
        }
        int[] b1 = blur(rgb, w, h, Math.max(1, w / 192)), b2 = blur(b1, w, h, Math.max(2, w / 96)), b3 = blur(b2, w, h, Math.max(3, w / 55));
        for (int i = 0; i < rgb.length; i++) {
            float d = depth[i];
            float coc = Math.min(3.0F, Math.abs(d - f) / Math.max(d, 0.5F) * 5.0F); // (0 sharp .. 3 the most blurred)
            if (coc < 0.15F) continue;
            int lo, hi;
            float t;
            if (coc < 1.0F) {
                lo = rgb[i];
                hi = b1[i];
                t = coc;
            } else if (coc < 2.0F) {
                lo = b1[i];
                hi = b2[i];
                t = coc - 1.0F;
            } else {
                lo = b2[i];
                hi = b3[i];
                t = coc - 2.0F;
            }
            rgb[i] = mix(lo, hi, t);
        }
    }

    private static int mix(int a, int b, float t) {
        int r = (int) ((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t);
        int g = (int) ((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | bl;
    }

    /** A soft blur (a box blur across, then down, twice: near enough round), radius r. */
    private static int[] blur(int[] src, int w, int h, int r) {
        int[] a = box(src, w, h, r, true);
        a = box(a, w, h, r, false);
        a = box(a, w, h, r, true);
        return box(a, w, h, r, false);
    }

    private static int[] box(int[] src, int w, int h, int r, boolean across) {
        int[] out = new int[src.length];
        int n = across ? w : h, lines = across ? h : w;
        for (int line = 0; line < lines; line++) {
            long sr = 0, sg = 0, sb = 0;
            int count = 0;
            for (int k = -r; k <= r; k++) {
                int c = src[idx(line, Math.max(0, Math.min(n - 1, k)), w, across)];
                sr += c >> 16 & 255;
                sg += c >> 8 & 255;
                sb += c & 255;
                count++;
            }
            for (int k = 0; k < n; k++) {
                out[idx(line, k, w, across)] = (int) (sr / count) << 16 | (int) (sg / count) << 8 | (int) (sb / count);
                int add = src[idx(line, Math.min(n - 1, k + r + 1), w, across)], drop = src[idx(line, Math.max(0, k - r), w, across)];
                sr += (add >> 16 & 255) - (drop >> 16 & 255);
                sg += (add >> 8 & 255) - (drop >> 8 & 255);
                sb += (add & 255) - (drop & 255);
            }
        }
        return out;
    }

    private static int idx(int line, int k, int w, boolean across) {
        return across ? line * w + k : k * w + line;
    }
}
