package com.example.skyblocks.client.arcade;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * The cabinet games' little effects, shared: sparks and bursts, numbers that float up, the screen shaking and flashing -
 * and drawing helpers (bevelled tiles, soft glows, discs, pixel pictures, chunky digits).
 */
public final class Fx {
    private final List<float[]> parts = new ArrayList<>(); // x y vx vy life max size colour gravity drag
    private final List<Object[]> texts = new ArrayList<>(); // text, x, y, life, colour
    private final java.util.Random random = new java.util.Random();
    private float shake, flash;
    private int flashColour;
    private float time;

    public void clear() {
        parts.clear();
        texts.clear();
        shake = flash = 0;
    }

    /** A burst of sparks from a point: n of them, flying out up to speed (pixels a second), falling with gravity. */
    public void burst(float x, float y, int colour, int n, float speed, float gravity) {
        for (int i = 0; i < n && parts.size() < 500; i++) {
            float a = random.nextFloat() * 6.2832F, s = speed * (0.25F + random.nextFloat() * 0.75F);
            float life = 0.35F + random.nextFloat() * 0.45F;
            parts.add(new float[] {x, y, (float) Math.cos(a) * s, (float) Math.sin(a) * s, life, life, random.nextFloat() < 0.35F ? 2 : 1, colour,
                    gravity, 0.9F});
        }
    }

    /** Sparks out of a rectangle (a brick breaking, a row clearing). */
    public void shatter(float x, float y, float w, float h, int colour, int n, float speed) {
        for (int i = 0; i < n && parts.size() < 500; i++) {
            float px = x + random.nextFloat() * w, py = y + random.nextFloat() * h;
            float a = random.nextFloat() * 6.2832F, s = speed * (0.3F + random.nextFloat() * 0.7F);
            float life = 0.3F + random.nextFloat() * 0.4F;
            parts.add(new float[] {px, py, (float) Math.cos(a) * s, (float) Math.sin(a) * s - speed * 0.3F, life, life, random.nextFloat() < 0.4F ? 2 : 1,
                    colour, 160, 0.92F});
        }
    }

    /** One spark, as given. */
    public void spark(float x, float y, float vx, float vy, float life, int colour, float size) {
        if (parts.size() < 500) parts.add(new float[] {x, y, vx, vy, life, life, size, colour, 0, 0.94F});
    }

    /** A word or number floating up from a point. */
    public void text(String s, float x, float y, int colour) {
        texts.add(new Object[] {s, x, y, 0.9F, colour});
        if (texts.size() > 8) texts.remove(0);
    }

    public void shake(float amount) {
        shake = Math.max(shake, amount);
    }

    public void flash(int colour, float amount) {
        flashColour = colour;
        flash = Math.max(flash, amount);
    }

    /** Everything moved on by dt seconds. */
    public void tick(float dt) {
        time += dt;
        for (int i = parts.size() - 1; i >= 0; i--) {
            float[] p = parts.get(i);
            p[0] += p[2] * dt;
            p[1] += p[3] * dt;
            p[3] += p[8] * dt;
            float d = (float) Math.pow(p[9], dt * 20);
            p[2] *= d;
            p[3] *= d;
            p[4] -= dt;
            if (p[4] <= 0) parts.remove(i);
        }
        for (int i = texts.size() - 1; i >= 0; i--) {
            Object[] t = texts.get(i);
            t[2] = (Float) t[2] - 14 * dt;
            t[3] = (Float) t[3] - dt;
            if ((Float) t[3] <= 0) texts.remove(i);
        }
        shake = Math.max(0, shake - dt * 4);
        flash = Math.max(0, flash - dt * 3.5F);
    }

    /** How far to move the picture now (the shake): x, y. */
    public float[] offset() {
        if (shake <= 0) return new float[] {0, 0};
        return new float[] {(random.nextFloat() - 0.5F) * shake * 5, (random.nextFloat() - 0.5F) * shake * 5};
    }

    /** The sparks (drawn over the game). */
    public void draw(GuiGraphics g, int x0, int y0) {
        for (float[] p : parts) {
            float k = p[4] / p[5];
            int a = Math.round(255 * Math.min(1, k * 1.6F));
            int c = (a << 24) | ((int) p[7] & 0xFFFFFF);
            int s = (int) p[6];
            int x = Math.round(p[0]), y = Math.round(p[1]);
            g.fill(x0 + x, y0 + y, x0 + x + s, y0 + y + s, c);
        }
    }

    /** The floating words, and the flash (over everything). */
    public void drawTop(GuiGraphics g, Font font, int x0, int y0, int w, int h) {
        for (Object[] t : texts) {
            float life = (Float) t[3];
            int a = Math.round(255 * Math.min(1, life * 2.5F));
            if (a < 8) continue;
            String s = (String) t[0];
            int x = Math.round((Float) t[1]) - font.width(s) / 2, y = Math.round((Float) t[2]);
            g.drawString(font, s, x0 + x + 1, y0 + y + 1, (a << 24), false);
            g.drawString(font, s, x0 + x, y0 + y, (a << 24) | ((Integer) t[4] & 0xFFFFFF), false);
        }
        if (flash > 0) g.fill(x0, y0, x0 + w, y0 + h, (Math.round(Math.min(1, flash) * 110) << 24) | (flashColour & 0xFFFFFF));
    }

    public float time() {
        return time;
    }

    // ================================================================ drawing helpers

    public static int shade(int c, float k) {
        int r = Math.min(255, Math.round((c >> 16 & 255) * k)), g = Math.min(255, Math.round((c >> 8 & 255) * k)),
                b = Math.min(255, Math.round((c & 255) * k));
        return (c & 0xFF000000) | r << 16 | g << 8 | b;
    }

    public static int mix(int a, int b, float k) {
        k = Math.max(0, Math.min(1, k));
        int aa = a >>> 24, ba = b >>> 24;
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * k);
        int g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * k);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * k);
        return Math.round(aa + (ba - aa) * k) << 24 | r << 16 | g << 8 | bl;
    }

    public static int alpha(int c, float a) {
        return (Math.round(Math.max(0, Math.min(1, a)) * 255) << 24) | (c & 0xFFFFFF);
    }

    /** A raised tile: lit on its top and left, shadowed on its bottom and right. */
    public static void bevel(GuiGraphics g, int x, int y, int w, int h, int base) {
        base |= 0xFF000000;
        g.fill(x, y, x + w, y + h, base);
        g.fill(x, y, x + w, y + 1, shade(base, 1.45F));
        g.fill(x, y, x + 1, y + h, shade(base, 1.25F));
        g.fill(x, y + h - 1, x + w, y + h, shade(base, 0.55F));
        g.fill(x + w - 1, y, x + w, y + h, shade(base, 0.7F));
        if (w > 4 && h > 4) g.fill(x + 1, y + 1, x + 3, y + 2, 0x88FFFFFF); // (a glint)
    }

    /** A sunken tile: the other way round. */
    public static void sunken(GuiGraphics g, int x, int y, int w, int h, int base) {
        base |= 0xFF000000;
        g.fill(x, y, x + w, y + h, base);
        g.fill(x, y, x + w, y + 1, shade(base, 0.6F));
        g.fill(x, y, x + 1, y + h, shade(base, 0.7F));
    }

    /** A soft glow round a rectangle: rings fading out. */
    public static void glow(GuiGraphics g, float x, float y, float w, float h, int colour, int radius, float strength) {
        for (int r = radius; r >= 1; r--) {
            float a = strength * (1 - (r - 1) / (float) radius) * 0.35F;
            int c = alpha(colour, a);
            g.fill(Math.round(x - r), Math.round(y - r), Math.round(x + w + r), Math.round(y - r + 1), c);
            g.fill(Math.round(x - r), Math.round(y + h + r - 1), Math.round(x + w + r), Math.round(y + h + r), c);
            g.fill(Math.round(x - r), Math.round(y - r + 1), Math.round(x - r + 1), Math.round(y + h + r - 1), c);
            g.fill(Math.round(x + w + r - 1), Math.round(y - r + 1), Math.round(x + w + r), Math.round(y + h + r - 1), c);
        }
    }

    /** A filled disc. */
    public static void disc(GuiGraphics g, float cx, float cy, float r, int colour) {
        for (int y = (int) Math.floor(-r); y <= Math.ceil(r); y++) {
            float k = r * r - (y + 0.5F) * (y + 0.5F);
            if (k < 0) continue;
            float half = (float) Math.sqrt(k);
            g.fill(Math.round(cx - half), Math.round(cy + y), Math.round(cx + half), Math.round(cy + y + 1), colour);
        }
    }

    /** A soft round glow: discs, fainter outward. */
    public static void softDisc(GuiGraphics g, float cx, float cy, float r, int colour, float strength) {
        for (int k = 3; k >= 1; k--) disc(g, cx, cy, r * k / 3.0F, alpha(colour, strength * 0.28F));
    }

    /** A rectangle with its corners cut (rounded, roughly). */
    public static void rounded(GuiGraphics g, int x, int y, int w, int h, int colour) {
        g.fill(x + 1, y, x + w - 1, y + h, colour);
        g.fill(x, y + 1, x + 1, y + h - 1, colour);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, colour);
    }

    /**
     * A pixel picture: rows of letters, each a colour from the palette string's same place in cols ('.' clear); scaled,
     * flipped left to right if asked.
     */
    public static void sprite(GuiGraphics g, int x, int y, String[] rows, String palette, int[] cols, int scale, boolean flip) {
        for (int r = 0; r < rows.length; r++) {
            String row = rows[r];
            int n = row.length();
            int run = 0, runCol = 0;
            for (int c = 0; c <= n; c++) {
                int col = 0;
                if (c < n) {
                    int k = palette.indexOf(row.charAt(flip ? n - 1 - c : c));
                    col = k <= 0 ? 0 : cols[k];
                }
                if (col != runCol || c == n) {
                    if (runCol != 0) g.fill(x + run * scale, y + r * scale, x + c * scale, y + (r + 1) * scale, runCol);
                    run = c;
                    runCol = col;
                }
            }
        }
    }

    private static final int[] DIGITS = {0x7B6F, 0x2C97, 0x73E7, 0x73CF, 0x5BC9, 0x79CF, 0x79EF, 0x7249, 0x7BEF, 0x7BCF};

    /** A number in chunky 3 x 5 digits, each pixel scale x scale, centred on cx. */
    public static void digits(GuiGraphics g, int cx, int y, int value, int scale, int colour) {
        String s = Integer.toString(Math.max(0, value));
        int w = s.length() * 4 * scale - scale;
        int x = cx - w / 2;
        for (char ch : s.toCharArray()) {
            int bits = DIGITS[ch - '0'];
            for (int r = 0; r < 5; r++) {
                for (int c = 0; c < 3; c++) {
                    if ((bits >> (14 - r * 3 - c) & 1) != 0) g.fill(x + c * scale, y + r * scale, x + (c + 1) * scale, y + (r + 1) * scale, colour);
                }
            }
            x += 4 * scale;
        }
    }

    /** A vertical gradient in bands (cheap, and it looks like the old screens). */
    public static void bands(GuiGraphics g, int x, int y, int w, int h, int top, int bottom, int steps) {
        for (int i = 0; i < steps; i++) {
            int y1 = y + h * i / steps, y2 = y + h * (i + 1) / steps;
            g.fill(x, y1, x + w, y2, mix(top, bottom, i / (float) Math.max(1, steps - 1)));
        }
    }

    /** A few stars, twinkling (seeded: the same stars every time). */
    public static void stars(GuiGraphics g, int x0, int y0, int w, int h, int n, int seed, float time) {
        java.util.Random r = new java.util.Random(seed);
        for (int i = 0; i < n; i++) {
            int x = r.nextInt(w), y = r.nextInt(h);
            float tw = (float) (0.5 + 0.5 * Math.sin(time * (1.5 + r.nextFloat() * 2) + i));
            g.fill(x0 + x, y0 + y, x0 + x + 1, y0 + y + 1, alpha(0xFFFFFF, 0.15F + tw * 0.5F));
        }
    }
}
