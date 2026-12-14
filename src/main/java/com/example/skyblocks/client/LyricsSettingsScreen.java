package com.example.skyblocks.client;

import com.example.skyblocks.client.tv.Music;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import java.util.function.ToDoubleFunction;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * How a pocket player's song words look (LyricsSettings): the style, how each line comes in, colours, size, how far
 * and how high, timing, and more - with the words of a made-up song playing in the preview as you change them.
 */
public class LyricsSettingsScreen extends Screen {
    private static final int W = 372, H = 234, ACCENT = 0xFFB98CFF;
    private final Screen back;
    private final LyricsSettings s;
    private final Music sample = Music.sample();
    private final long opened = System.currentTimeMillis();

    public LyricsSettingsScreen(Screen back) {
        super(Component.literal("Lyrics style"));
        this.back = back;
        this.s = LyricsSettings.get().copy();
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return Math.max(2, (height - H) / 2);
    }

    @Override
    protected void init() {
        int x = left() + 10, y = top() + 90, cw = (W - 28) / 3;
        LyricsSettings.Style[] styles = LyricsSettings.Style.values();
        int sw = (W - 20 - 3 * (styles.length - 1)) / styles.length;
        for (int i = 0; i < styles.length; i++) {
            LyricsSettings.Style st = styles[i];
            addRenderableWidget(MachineUi.button(x + i * (sw + 3), y, sw, 16, Component.literal(st.label), b -> s.style = st,
                    () -> s.style == st ? ACCENT : 0xFF34405A));
        }
        y += 22;
        // the letters: the button shows each style in its own letters
        MachineUi.Flat letters = (MachineUi.Flat) MachineUi.button(x, y, cw, 16, lettersLabel(), b -> minecraft.setScreen(new LettersScreen(this, s)),
                () -> 0xFFFFB347);
        addRenderableWidget(letters);
        addRenderableWidget(cycle(x + cw + 4, y, cw, "Intro", () -> s.animation.label, () -> s.animation = next(s.animation)));
        addRenderableWidget(cycle(x + 2 * (cw + 4), y, cw, "Colours", () -> s.colours.label, () -> s.colours = next(s.colours)));
        y += 20;
        addRenderableWidget(new Slider(x, y, cw, 16, "Size", v -> s.size = (float) (0.5 + v * 2.5), st -> (st.size - 0.5) / 2.5,
                v -> String.format(": %.1fx", 0.5 + v * 2.5)));
        // (the colours: each opens a picker - red, green and blue sliders and a hex code)
        colourButton = addRenderableWidget(MachineUi.button(x + cw + 4, y, cw, 16, Component.literal("Colour"), b -> minecraft.setScreen(new ColourScreen(this, s,
                "Colour", s.pickedColour, c -> {
                    s.pickedColour = c;
                    s.colours = LyricsSettings.Colours.CUSTOM;
                })), () -> 0xFF34405A));
        secondButton = addRenderableWidget(MachineUi.button(x + 2 * (cw + 4), y, cw, 16, Component.literal("Karaoke 2nd"), b -> minecraft.setScreen(new ColourScreen(this, s,
                "Karaoke's second colour", s.secondColour, c -> s.secondColour = c)), () -> 0xFF34405A));
        y += 20;
        addRenderableWidget(new Slider(x, y, cw, 16, "How far", v -> s.distance = (float) (1.2 + v * 3.8), st -> (st.distance - 1.2) / 3.8,
                v -> String.format(": %.1f", 1.2 + v * 3.8)));
        addRenderableWidget(new Slider(x + cw + 4, y, cw, 16, "Height", v -> s.height = (float) (-1 + v * 2.5), st -> (st.height + 1) / 2.5,
                v -> String.format(": %+.1f", -1 + v * 2.5)));
        addRenderableWidget(new Slider(x + 2 * (cw + 4), y, cw, 16, "Timing", v -> s.offset = (int) Math.round((-1 + v * 2) * 1000 / 50) * 50,
                st -> (st.offset / 1000.0 + 1) / 2, v -> {
                    int ms = (int) Math.round((-1 + v * 2) * 1000 / 50) * 50;
                    return ms == 0 ? ": in step" : String.format(": %+.2fs", ms / 1000.0);
                }));
        y += 22;
        int tw = (W - 36) / 5;
        toggle(x, y, tw, "Outline", () -> s.outline, v -> s.outline = v);
        toggle(x + (tw + 4), y, tw, "Panel", () -> s.background, v -> s.background = v);
        toggle(x + 2 * (tw + 4), y, tw, "Next line", () -> s.next, v -> s.next = v);
        toggle(x + 3 * (tw + 4), y, tw, "Song name", () -> s.title, v -> s.title = v);
        toggle(x + 4 * (tw + 4), y, tw, "Others'", () -> s.others, v -> s.others = v);
        y = top() + H - 24;
        addRenderableWidget(MachineUi.button(x, y, 70, 16, Component.literal("Reset"), b -> {
            LyricsSettings d = new LyricsSettings();
            LyricsSettings.set(d);
            LyricsSettings.save();
            minecraft.setScreen(new LyricsSettingsScreen(back));
        }, () -> 0xFFFF8A7A));
        addRenderableWidget(MachineUi.button(left() + W - 160, y, 70, 16, Component.literal("Cancel"), b -> minecraft.setScreen(back), () -> 0xFF34405A));
        addRenderableWidget(MachineUi.button(left() + W - 80, y, 70, 16, Component.literal("Done"), b -> {
            LyricsSettings.set(s);
            LyricsSettings.save();
            minecraft.setScreen(back);
        }, () -> MachineUi.GOOD));
    }

    private net.minecraft.client.gui.components.Button colourButton, secondButton;

    /** A little square of a colour at a button's left. */
    private static void swatch(GuiGraphics g, net.minecraft.client.gui.components.Button b, int rgb) {
        if (b == null) return;
        int x = b.getX() + 5, y = b.getY() + 4;
        g.fill(x - 1, y - 1, x + 9, y + 9, 0xFF0A0C10);
        g.fill(x, y, x + 8, y + 8, 0xFF000000 | rgb);
    }

    private Component lettersLabel() {
        return Component.literal("Letters: ").append(Component.literal(s.letters.label).withStyle(s.letters.style));
    }

    private static <E extends Enum<E>> E next(E e) {
        E[] all = e.getDeclaringClass().getEnumConstants();
        return all[(e.ordinal() + 1) % all.length];
    }

    private net.minecraft.client.gui.components.Button cycle(int x, int y, int w, String name, java.util.function.Supplier<String> value, Runnable step) {
        MachineUi.Flat b = (MachineUi.Flat) MachineUi.button(x, y, w, 16, Component.literal(name + ": " + value.get()), bb -> {
            step.run();
            bb.setMessage(Component.literal(name + ": " + value.get()));
        }, () -> ACCENT);
        return b;
    }

    private void toggle(int x, int y, int w, String name, java.util.function.BooleanSupplier on, Consumer<Boolean> set) {
        addRenderableWidget(MachineUi.button(x, y, w, 16, Component.literal(name), b -> set.accept(!on.getAsBoolean()),
                () -> on.getAsBoolean() ? MachineUi.GOOD : 0xFF34405A));
    }

    private final class Slider extends AbstractSliderButton {
        private final String name;
        private final DoubleFunction<String> shows;
        private final java.util.function.DoubleConsumer set;

        Slider(int x, int y, int w, int h, String name, java.util.function.DoubleConsumer set, ToDoubleFunction<LyricsSettings> get, DoubleFunction<String> shows) {
            super(x, y, w, h, Component.empty(), Mth.clamp(get.applyAsDouble(s), 0, 1));
            this.name = name;
            this.shows = shows;
            this.set = set;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(name + shows.apply(value)));
        }

        @Override
        protected void applyValue() {
            set.accept(value);
        }
    }

    public void renderBackground121(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g);
        int x = left(), y = top();
        MachineUi.panel(g, x, y, W, H, ACCENT);
        MachineUi.header(g, font, title, Component.literal(s.style.label), x, y, W, ACCENT);
        // the preview: a night sky, the words of a song going round
        int px0 = x + 10, py0 = y + 22, px1 = x + W - 10, py1 = y + 74;
        g.fillGradient(px0, py0, px1, py1, 0xFF141A2E, 0xFF2A2140);
        long t = System.currentTimeMillis() - opened;
        for (int i = 0; i < 26; i++) {
            int sx = px0 + 4 + (i * 97) % (px1 - px0 - 8), sy = py0 + 3 + (i * 37) % (py1 - py0 - 20);
            int a = (int) (90 + 80 * Math.sin(t * 0.002 + i));
            g.fill(sx, sy, sx + 1, sy + 1, a << 24 | 0xFFFFFF);
        }
        g.fill(px0, py1 - 10, px1, py1, 0xFF1E3322);
        g.fill(px0, py1 - 10, px1, py1 - 9, 0xFF3C6B3E);
        g.drawString(font, MachineUi.fit(font, s.style.about, W - 20), x + 10, y + 78, MachineUi.DIM, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        this.renderBackground121(g, mx, my, pt);
        super.render(g, mx, my, pt);
        swatch(g, colourButton, s.colours == LyricsSettings.Colours.CUSTOM ? s.pickedColour : LyricsDraw.colour(s, 0xB98CFF, 0, System.currentTimeMillis()));
        swatch(g, secondButton, s.secondColour);
        preview(g);
    }

    private void preview(GuiGraphics g) {
        if (s.style == LyricsSettings.Style.OFF) {
            g.drawCenteredString(font, "(no words)", left() + W / 2, top() + 44, MachineUi.FAINT);
            return;
        }
        long now = System.currentTimeMillis(), t = now - opened;
        List<Music.Line> lines = sample.lyrics;
        long cycle = 2600 + lines.size() * 1500L + 1500;
        long pos = t % cycle;
        LyricsWorld.Now n;
        if (pos < 2600) {
            if (!s.title) pos = 2600;
            n = new LyricsWorld.Now("♪ " + sample.title, "", lines.get(0).text(), pos, -1, Mth.clamp((2600 - pos) / 400.0F, 0, 1), true, sample.artist, -1);
        } else {
            n = null;
        }
        if (n == null) n = LyricsWorld.now(sample, pos - 2600, s);
        if (n == null) return;
        float pulse = 0.5F + 0.5F * Mth.sin(now * 0.012F);
        float cx = left() + W / 2.0F, cy = top() + 46;
        g.enableScissor(left() + 10, top() + 22, left() + W - 10, top() + 74);
        if (s.style == LyricsSettings.Style.SPIRAL && !n.titleCard()) {
            // (round in a ring, seen from a little above)
            var pose = g.pose();
            float base = now % 3_600_000L * 0.00045F, k = 0.8F + s.size * 0.35F, radius = 30 + s.distance * 10;
            for (LyricsDraw.Glyph gl : LyricsDraw.layout(n.line(), n.age(), -1, n.fade(), s, sample.colour, now)) {
                float along = (gl.x() + gl.w() / 2) * k;
                float a = base - along / radius;
                float depth = (Mth.sin(a) + 1) / 2;
                pose.pushPose();
                pose.translate(cx + Mth.cos(a) * radius * 1.6F, cy + Mth.sin(a) * radius * 0.28F - gl.dy() * k - along * 0.05F, 200);
                pose.scale(k * (0.75F + depth * 0.4F), k * (0.75F + depth * 0.4F), 1);
                LyricsDraw.glyph(pose, g.bufferSource(), new LyricsDraw.Glyph(gl.g(), 0, gl.w(), 0, gl.alpha() * (0.45F + depth * 0.55F), gl.colour()), s, true,
                        net.minecraft.client.renderer.LightTexture.FULL_BRIGHT);
                pose.popPose();
            }
            g.flush();
        } else {
            LyricsWorld.screen(g, s, n, sample.colour, pulse * 0.4F, now, cx, cy - (s.next ? 4 : 0));
        }
        g.disableScissor();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
