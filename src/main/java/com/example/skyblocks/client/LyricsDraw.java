package com.example.skyblocks.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * A line of a song's words, as LyricsSettings asks: its letters laid out (each with its own place, height, colour and
 * fading, by the animation chosen, how long since the line began, and - karaoke - how much of it is sung), then drawn
 * (in the world, round whoever's playing: LyricsWorld; on screen; in the settings' preview).
 */
public final class LyricsDraw {
    private LyricsDraw() {}

    /** A letter: what, where along the line (font pixels, the line centred on 0), how wide, raised by, how solid, its colour. */
    public record Glyph(String g, float x, float w, float dy, float alpha, int colour) {}

    /** The colour the words are, for a song of this colour (letter i of the line, at this time). */
    public static int colour(LyricsSettings s, int song, int i, long now) {
        switch (s.colours) {
            case RAINBOW:
                return Mth.hsvToRgb(((now % 6000) / 6000.0F + i * 0.035F) % 1.0F, 0.6F, 1.0F);
            case WHITE:
                return 0xFFFFFF;
            case CUSTOM:
                return s.pickedColour & 0xFFFFFF;
            default:
                float[] hsb = java.awt.Color.RGBtoHSB(song >> 16 & 255, song >> 8 & 255, song & 255, null);
                if (hsb[1] < 0.12F) return 0xE8F0FF; // (a grey song: soft white)
                return Mth.hsvToRgb(hsb[0], Math.min(0.62F, Math.max(0.35F, hsb[1])), 1.0F);
        }
    }

    /** Text in the letters chosen. */
    public static FormattedCharSequence seq(String text, LyricsSettings s) {
        return FormattedCharSequence.forward(text, s.letters.style);
    }

    /** How wide text is in the letters chosen (font pixels). */
    public static float width(String text, LyricsSettings s) {
        return Minecraft.getInstance().font.width(seq(text, s));
    }

    /** How big the line is as it comes in (pop). */
    public static float scale(LyricsSettings s, long age) {
        if (s.animation != LyricsSettings.Animation.POP) return 1.0F;
        float t = Mth.clamp(age / 420.0F, 0, 1);
        float c1 = 1.70158F, c3 = c1 + 1, u = t - 1;
        return Math.max(0.02F, 1 + c3 * u * u * u + c1 * u * u);
    }

    /** Its letters. fill: how much is sung (0-1; -1: no karaoke). */
    public static List<Glyph> layout(String text, long age, float fill, float alpha, LyricsSettings s, int song, long now) {
        Font font = Minecraft.getInstance().font;
        int[] cps = text.codePoints().toArray();
        float w = width(text, s), t = Mth.clamp(age / 450.0F, 0, 1), ease = 1 - (1 - t) * (1 - t) * (1 - t);
        float slide = 0;
        switch (s.animation) {
            case FADE -> alpha *= t * t * (3 - 2 * t);
            case POP -> alpha *= Math.min(1, t * 3);
            case SLIDE -> {
                slide = (1 - ease) * Math.max(30, w * 0.5F);
                alpha *= ease;
            }
            default -> { }
        }
        List<Glyph> out = new ArrayList<>(cps.length);
        float x = -w / 2;
        for (int i = 0; i < cps.length; i++) {
            String g = new String(Character.toChars(cps[i]));
            float cw = width(g, s), a = alpha, dy = 0;
            switch (s.animation) {
                case WAVE -> {
                    dy = Mth.sin(now * 0.005F + i * 0.6F) * 1.4F;
                    a *= Mth.clamp((age - i * 22) / 260.0F, 0, 1);
                }
                case BOUNCE -> {
                    float ti = Mth.clamp((age - i * 28) / 420.0F, 0, 1);
                    dy = (1 - bounce(ti)) * 10;
                    a *= ti > 0 ? Math.min(1, ti * 4) : 0;
                }
                case TYPEWRITER -> {
                    float shown = age / 38.0F;
                    a *= Mth.clamp(shown - i, 0, 1);
                }
                default -> { }
            }
            int c = colour(s, song, i, now);
            if (fill >= 0) {
                // (karaoke: sung in its colour, still to sing in the second colour)
                float mid = (x + cw / 2 + w / 2) / Math.max(1, w);
                if (mid > fill) {
                    c = s.second();
                    a *= 0.85F;
                }
            }
            out.add(new Glyph(g, x + slide, cw, dy, a, c));
            x += cw;
        }
        return out;
    }

    private static float bounce(float t) {
        float n = 7.5625F, d = 2.75F;
        if (t < 1 / d) return n * t * t;
        if (t < 2 / d) return n * (t -= 1.5F / d) * t + 0.75F;
        if (t < 2.5 / d) return n * (t -= 2.25F / d) * t + 0.9375F;
        return n * (t -= 2.625F / d) * t + 0.984375F;
    }

    /** A letter, at its place (its x, or at 0 if centred: its middle on 0), the line's middle at y 0. */
    public static void glyph(PoseStack pose, MultiBufferSource buffers, Glyph g, LyricsSettings s, boolean centred, int light) {
        if (g.alpha() < 0.02F || g.g().isBlank()) return;
        Font font = Minecraft.getInstance().font;
        int a = Mth.clamp((int) (g.alpha() * 255), 4, 255);
        int c = a << 24 | g.colour() & 0xFFFFFF;
        float x = centred ? -g.w() / 2 : g.x(), y = -4.5F - g.dy();
        if (s.outline && g.alpha() > 0.55F) {
            int o = Mth.clamp((int) (g.alpha() * g.alpha() * 230), 4, 255) << 24 | MachineUi.shade(g.colour(), 0.18F) & 0xFFFFFF;
            font.drawInBatch8xOutline(seq(g.g(), s), x, y, c, o, pose.last().pose(), buffers, light);
        } else {
            font.drawInBatch(seq(g.g(), s), x, y, c, g.alpha() > 0.55F, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, light);
        }
    }

    /** A whole line, flat, centred on 0 (bg: a dark panel behind it). */
    /** How wide a row may be (font pixels) before a line is split into rows. */
    public static final float WRAP = 150;
    /** How far apart rows are (font pixels). */
    public static final float ROW = 11;

    /** A line split into rows of about the same width (at the spaces), so a long one stays compact: one row if it's short. */
    public static List<String> rows(String text, LyricsSettings s) {
        // (asked several times a frame for each line showing: remembered)
        String key = s.letters.name() + '\u0000' + text;
        List<String> known = ROWS.get(key);
        if (known != null) return known;
        if (ROWS.size() > 96) ROWS.clear();
        List<String> made = split(text, s);
        ROWS.put(key, made);
        return made;
    }

    private static final java.util.Map<String, List<String>> ROWS = new java.util.HashMap<>();

    private static List<String> split(String text, LyricsSettings s) {
        float w = width(text, s);
        if (w <= WRAP || !text.contains(" ")) return List.of(text);
        int n = (int) Math.ceil(w / WRAP);
        float target = w / n;
        List<String> out = new ArrayList<>();
        StringBuilder row = new StringBuilder();
        for (String word : text.split(" ")) {
            if (word.isEmpty()) continue;
            String tryRow = row.length() == 0 ? word : row + " " + word;
            if (row.length() > 0 && width(tryRow, s) > target * 1.12F && out.size() < n - 1) {
                out.add(row.toString());
                row = new StringBuilder(word);
            } else {
                row = new StringBuilder(tryRow);
            }
        }
        if (row.length() > 0) out.add(row.toString());
        return List.copyOf(out);
    }

    /** How wide a line is once split into rows (its widest), font pixels. */
    public static float wrappedWidth(String text, LyricsSettings s) {
        float w = 0;
        for (String r : rows(text, s)) w = Math.max(w, width(r, s));
        return w;
    }

    /** How much taller than one row a line is once split, as a share of a row (0: one row). */
    public static int extraRows(String text, LyricsSettings s) {
        return text == null || text.isEmpty() ? 0 : rows(text, s).size() - 1;
    }

    /** A whole line, flat, centred on 0 - in rows if it's long (bg: a dark panel behind it). */
    public static void line(PoseStack pose, MultiBufferSource buffers, String text, long age, float fill, float alpha, LyricsSettings s, int song, long now,
                            float pulse, boolean bg) {
        if (alpha < 0.02F || text.isEmpty()) return;
        pose.pushPose();
        float k = scale(s, age) * (1 + pulse * 0.07F);
        pose.scale(k, k, 1);
        List<String> rows = rows(text, s);
        float total = 0, before = 0;
        int chars = 0;
        for (String r : rows) total += width(r, s);
        for (int i = 0; i < rows.size(); i++) {
            String r = rows.get(i);
            float rw = width(r, s), y = (i - (rows.size() - 1) / 2.0F) * ROW;
            // (each row comes in just after the one above; karaoke fills them in turn)
            long rowAge = s.animation == LyricsSettings.Animation.TYPEWRITER ? age - chars * 38L : age - i * 90L;
            float rowFill = fill < 0 ? -1 : Mth.clamp((fill * total - before) / Math.max(1, rw), 0, 1);
            pose.pushPose();
            pose.translate(0, y, 0);
            if (bg || s.background) {
                Font font = Minecraft.getInstance().font;
                int ba = Mth.clamp((int) (alpha * 0x70), 4, 255);
                font.drawInBatch(seq(r, s), -rw / 2.0F, -4.5F, 0x04FFFFFF, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, ba << 24,
                        LightTexture.FULL_BRIGHT);
                pose.translate(0, 0, 0.02F);
            }
            for (Glyph g : layout(r, rowAge, rowFill, alpha, s, song, now)) glyph(pose, buffers, g, s, false, LightTexture.FULL_BRIGHT);
            pose.popPose();
            before += rw;
            chars += r.codePointCount(0, r.length()) + 1;
        }
        pose.popPose();
    }
}
