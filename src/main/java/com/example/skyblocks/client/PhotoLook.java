package com.example.skyblocks.client;

import com.example.skyblocks.ModComponents;
import com.example.skyblocks.PhotoShapes;
import net.minecraft.client.Minecraft;

/**
 * How a photo shows (frames, the photo item, albums): its shape - fitted into the room it's given, as wide as it is for
 * how high - and, for its first ten seconds after it's printed, developing: a milky veil over it clearing, the picture
 * coming up through it, faint and cool at first.
 */
public final class PhotoLook {
    private PhotoLook() {}

    /** How long a print takes to develop (ticks). */
    public static final int DEVELOP = 200;

    public static float aspect(ModComponents.Photo p) {
        return p == null ? PhotoShapes.aspect(PhotoShapes.CLASSIC) : PhotoShapes.aspect(p.shape());
    }

    /** How developed it is (0 just printed .. 1 done). */
    public static float developed(ModComponents.Photo p, float partialTick) {
        if (p == null || p.printed() <= 0 || Minecraft.getInstance().level == null) return 1.0F;
        float t = Minecraft.getInstance().level.getGameTime() + partialTick - p.printed();
        return t < 0 || t > DEVELOP ? 1.0F : t / DEVELOP;
    }

    /** The veil over it while it develops, as ARGB (clear once it's done). */
    public static int veil(float developed) {
        if (developed >= 1.0F) return 0;
        float a = (float) Math.pow(1.0F - developed, 1.25);
        // (milky white at first, cooling to a grey-blue as the picture comes up through it)
        int r = (int) (236 - 60 * developed), g = (int) (232 - 48 * developed), b = (int) (222 - 30 * developed);
        return Math.round(a * 255) << 24 | r << 16 | g << 8 | b;
    }

    /** The part of (x0, y0) .. (x1, y1) a picture this wide for its height fills, in the middle of it (bottom-aligned if asked). */
    public static float[] fit(float x0, float y0, float x1, float y1, float aspect, boolean bottom) {
        float w = x1 - x0, h = y1 - y0;
        if (w / h > aspect) {
            float nw = h * aspect;
            return new float[] {x0 + (w - nw) / 2, y0, x0 + (w + nw) / 2, y1};
        }
        float nh = w / aspect;
        float oy = bottom ? 0 : (h - nh) / 2;
        return new float[] {x0, y0 + oy, x1, y0 + oy + nh};
    }
}
