package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * The terrarium geckos' skins: the house gecko's own scan (textures/entity/gecko_house.png), and the others made from
 * it once, when first needed - its scales kept (the fine detail of its brightness), its back and belly mapped onto each
 * one's colours, and its markings from masks measured off the model (textures/entity/gecko_masks.png - red: spots,
 * green: a crested gecko's pale stripe and pinstripes, blue: tail bands, alpha: how much is its back; tools/models/gecko).
 */
final class GeckoSkins {
    private GeckoSkins() {}

    static final String[] NAMES = {"house", "leopard", "crested", "tokay", "albino"};
    private static final ResourceLocation HOUSE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/gecko_house.png"),
            MASKS = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/gecko_masks.png");
    /** Each skin: its back's shades (dark, middle, light), its belly's, its spots', its stripe's (-1 none), its tail bands' (-1 none). */
    private static final int[][] SKINS = {
            null,
            {0x8A5A12, 0xE0A530, 0xF8E08A, 0xB8A890, 0xF0E8D8, 0xFFFAF0, 0x241E1A, -1, 0x3A2E26}, // leopard
            {0x5A3418, 0xB8742E, 0xE8B678, 0xA08060, 0xE0C8A0, 0xF8ECD0, 0x3A2414, 0xF2E2BE, -1}, // crested
            {0x2E3A58, 0x6878A0, 0xB0BCD8, 0x8A909A, 0xCFD4DC, 0xF2F4F8, 0xE8642A, -1, 0xE8642A}, // tokay
            {0xC89A7A, 0xF0D0B0, 0xFFF4E8, 0xD8C8C0, 0xF6ECE6, 0xFFFFFF, 0xC88A6A, -1, 0xD8A080}, // albino
    };
    private static final ResourceLocation[] MADE = new ResourceLocation[NAMES.length];

    /** This skin's texture (0 the house gecko's own). */
    static ResourceLocation texture(int skin) {
        if (skin <= 0 || skin >= NAMES.length) return HOUSE;
        if (MADE[skin] == null) {
            ResourceLocation at = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "gecko_skin_" + NAMES[skin]);
            try (NativeImage base = read(HOUSE); NativeImage masks = read(MASKS)) {
                NativeImage out = new NativeImage(base.getWidth(), base.getHeight(), false);
                make(base, masks, out, SKINS[skin]);
                Minecraft.getInstance().getTextureManager().register(at, new DynamicTexture(out));
            } catch (Exception e) {
                SkyBlocksMod.LOGGER.warn("Shadered+ terrarium: couldn't make its {} gecko skin", NAMES[skin], e);
                return HOUSE;
            }
            MADE[skin] = at;
        }
        return MADE[skin];
    }

    private static void make(NativeImage base, NativeImage masks, NativeImage out, int[] s) {
        int w = base.getWidth(), h = base.getHeight(), mw = masks.getWidth(), mh = masks.getHeight();
        float[] lum = new float[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) lum[y * w + x] = lum(base.getPixelRGBA(x, y));
        // (its scales: its brightness less a blur of it - the fine detail, put back on top)
        float[] blur = lum.clone(), tmp = new float[w * h];
        for (int pass = 0; pass < 3; pass++) {
            box(blur, tmp, w, h, 3, true);
            box(tmp, blur, w, h, 3, false);
        }
        for (int y = 0; y < h; y++) {
            float my = (y + 0.5F) * mh / h - 0.5F;
            for (int x = 0; x < w; x++) {
                float mx = (x + 0.5F) * mw / w - 0.5F;
                float l = lum[y * w + x], ln = Math.max(0, Math.min(1, (l - 0.15F) / 0.6F));
                float dors = sample(masks, mx, my, 24), spots = sample(masks, mx, my, 0), stripe = sample(masks, mx, my, 8), bands = sample(masks, mx, my, 16);
                float[] c = mix(shade(s[3], s[4], s[5], ln), shade(s[0], s[1], s[2], ln), dors);
                c = mix(c, scale(s[6], 0.75F + 0.5F * ln), spots * 0.95F);
                if (s[7] >= 0) c = mix(c, shade(0xB8A080, s[7], 0xFFFFFF, ln), stripe * 0.9F);
                if (s[8] >= 0) c = mix(c, scale(s[8], 0.7F + 0.6F * ln), bands * 0.85F);
                float d = (l - blur[y * w + x]) * 0.9F;
                int r = clamp(c[0] + d), g = clamp(c[1] + d), b = clamp(c[2] + d);
                out.setPixelRGBA(x, y, 0xFF000000 | b << 16 | g << 8 | r);
            }
        }
    }

    /** A box blur (radius r) along rows or columns, from into to. */
    private static void box(float[] from, float[] to, int w, int h, int r, boolean rows) {
        int n = rows ? w : h, lines = rows ? h : w;
        for (int line = 0; line < lines; line++) {
            float sum = 0;
            int count = 0;
            for (int i = -r; i <= r; i++) {
                if (i >= 0 && i < n) {
                    sum += at(from, w, rows, line, i);
                    count++;
                }
            }
            for (int i = 0; i < n; i++) {
                to[rows ? line * w + i : i * w + line] = sum / count;
                int out = i - r, in = i + r + 1;
                if (out >= 0) {
                    sum -= at(from, w, rows, line, out);
                    count--;
                }
                if (in < n) {
                    sum += at(from, w, rows, line, in);
                    count++;
                }
            }
        }
    }

    private static float at(float[] a, int w, boolean rows, int line, int i) {
        return rows ? a[line * w + i] : a[i * w + line];
    }

    private static NativeImage read(ResourceLocation at) throws java.io.IOException {
        try (var in = Minecraft.getInstance().getResourceManager().open(at)) {
            return NativeImage.read(in);
        }
    }

    private static float sample(NativeImage m, float x, float y, int shift) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        float fx = x - x0, fy = y - y0;
        float a = ch(m, x0, y0, shift), b = ch(m, x0 + 1, y0, shift), c = ch(m, x0, y0 + 1, shift), d = ch(m, x0 + 1, y0 + 1, shift);
        return ((a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy) / 255.0F;
    }

    private static float ch(NativeImage m, int x, int y, int shift) {
        x = Math.max(0, Math.min(m.getWidth() - 1, x));
        y = Math.max(0, Math.min(m.getHeight() - 1, y));
        return m.getPixelRGBA(x, y) >>> shift & 0xFF;
    }

    private static float lum(int p) {
        return (0.299F * (p & 0xFF) + 0.587F * (p >> 8 & 0xFF) + 0.114F * (p >> 16 & 0xFF)) / 255.0F;
    }

    private static float[] rgb(int c) {
        return new float[] {(c >> 16 & 255) / 255.0F, (c >> 8 & 255) / 255.0F, (c & 255) / 255.0F};
    }

    private static float[] shade(int a, int b, int c, float l) {
        return l < 0.5F ? mix(rgb(a), rgb(b), l * 2) : mix(rgb(b), rgb(c), l * 2 - 1);
    }

    private static float[] scale(int c, float k) {
        float[] v = rgb(c);
        return new float[] {v[0] * k, v[1] * k, v[2] * k};
    }

    private static float[] mix(float[] a, float[] b, float k) {
        k = Math.max(0, Math.min(1, k));
        return new float[] {a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
    }

    private static int clamp(float v) {
        return Math.max(0, Math.min(255, (int) (v * 255)));
    }
}
