package com.example.skyblocks;

/**
 * The camera's filters, baked into a photo when it's taken (so everyone sees the same picture, at no cost to show it):
 * here on the photo's pixels, and the same in the viewfinder's live look (shaders/core/photo_filter.fsh - keep the two
 * alike). 0: none.
 */
public final class PhotoFilters {
    private PhotoFilters() {}

    public static final int NONE = 0, BLACK_WHITE = 1, SEPIA = 2, VINTAGE = 3, VIVID = 4, NOIR = 5, COUNT = 6;
    private static final String[] KEYS = {"none", "black_white", "sepia", "vintage", "vivid", "noir"};

    public static int clamp(int filter) {
        return filter < 0 || filter >= COUNT ? NONE : filter;
    }

    public static String key(int filter) {
        return "filter.skyblocks." + KEYS[clamp(filter)];
    }

    /** The photo's pixels (0xRRGGBB, w x h, rows from the top) through the filter, in place. */
    public static void apply(int[] rgb, int w, int h, int filter) {
        filter = clamp(filter);
        if (filter == NONE) {
            return;
        }
        float[] c = new float[3];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x, p = rgb[i];
                c[0] = (p >> 16 & 255) / 255.0F;
                c[1] = (p >> 8 & 255) / 255.0F;
                c[2] = (p & 255) / 255.0F;
                pixel(c, (x + 0.5F) / w, (y + 0.5F) / h, x, y, filter);
                rgb[i] = channel(c[0]) << 16 | channel(c[1]) << 8 | channel(c[2]);
            }
        }
    }

    private static int channel(float v) {
        return Math.round(Math.max(0.0F, Math.min(1.0F, v)) * 255.0F);
    }

    /** One pixel: its colour (0-1), where it is in the photo (u, v: 0-1 from the top left) and which pixel (for grain). */
    static void pixel(float[] c, float u, float v, int px, int py, int filter) {
        float r = c[0], g = c[1], b = c[2];
        float l = 0.299F * r + 0.587F * g + 0.114F * b;
        switch (filter) {
            case BLACK_WHITE -> {
                float k = contrast(l, 1.08F);
                r = g = b = k;
            }
            case SEPIA -> {
                float sr = 0.393F * r + 0.769F * g + 0.189F * b, sg = 0.349F * r + 0.686F * g + 0.168F * b, sb = 0.272F * r + 0.534F * g + 0.131F * b;
                r = sr;
                g = sg;
                b = sb;
                float vig = vignette(u, v, 0.25F);
                r *= vig;
                g *= vig;
                b *= vig;
            }
            case VINTAGE -> {
                // faded (a little colour gone, blacks lifted and warm), a dark edge, and grain
                r = mix(r, l, 0.25F) * 0.82F + 0.10F;
                g = mix(g, l, 0.25F) * 0.80F + 0.08F;
                b = mix(b, l, 0.25F) * 0.74F + 0.06F;
                float vig = vignette(u, v, 0.45F), n = (grain(px, py) - 0.5F) * 0.09F;
                r = r * vig + n;
                g = g * vig + n;
                b = b * vig + n;
            }
            case VIVID -> {
                r = contrast(mix(l, r, 1.35F), 1.1F);
                g = contrast(mix(l, g, 1.35F), 1.1F);
                b = contrast(mix(l, b, 1.35F), 1.1F);
            }
            case NOIR -> {
                float k = contrast(l, 1.6F) * vignette(u, v, 0.55F) + (grain(px, py) - 0.5F) * 0.05F;
                r = g = b = k;
            }
            default -> {
            }
        }
        c[0] = r;
        c[1] = g;
        c[2] = b;
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float contrast(float v, float by) {
        return Math.max(0.0F, Math.min(1.0F, (v - 0.5F) * by + 0.5F));
    }

    /** Darker towards the corners (1 in the middle). */
    private static float vignette(float u, float v, float strength) {
        float dx = (u - 0.5F) * 1.6F, dy = (v - 0.5F) * 1.2F; // (0 to 1 at the corners)
        float d = dx * dx + dy * dy;
        return 1.0F - strength * d * (float) Math.sqrt(d);
    }

    /** Film grain: a steady 0-1 for each pixel of the photo. */
    private static float grain(int x, int y) {
        int n = x * 374761393 + y * 668265263;
        n = (n ^ (n >>> 13)) * 1274126177;
        n ^= n >>> 16;
        return (n & 0xFFFF) / 65535.0F;
    }
}
