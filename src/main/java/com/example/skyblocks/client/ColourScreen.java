package com.example.skyblocks.client;

import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Picking a colour for the song's words: red, green and blue sliders, its hex code (type one in), quick swatches, and a preview. */
public class ColourScreen extends Screen {
    private static final int W = 300, H = 214, ACCENT = 0xFFB98CFF;
    private static final int[] SWATCHES = {0xFFFFFF, 0xFF5C5C, 0xFFA040, 0xFFE15C, 0x7CFF6B, 0x4FE3C1, 0x7FE0FF, 0x5C8CFF, 0xB98CFF, 0xFF7AD9, 0xC0C0C0, 0x303030};
    private final Screen back;
    private final LyricsSettings s;
    private final String name;
    private final IntConsumer done;
    private int rgb;
    private final Channel[] channels = new Channel[3];
    private EditBox hex;
    private final net.minecraft.client.gui.components.Button[] swatches = new net.minecraft.client.gui.components.Button[SWATCHES.length];
    private boolean typing;

    public ColourScreen(Screen back, LyricsSettings s, String name, int rgb, IntConsumer done) {
        super(Component.literal(name));
        this.back = back;
        this.s = s;
        this.name = name;
        this.rgb = rgb & 0xFFFFFF;
        this.done = done;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return Math.max(2, (height - H) / 2);
    }

    @Override
    public void init() {
        int x = left() + 10, y = top() + 74;
        String[] names = {"Red", "Green", "Blue"};
        for (int i = 0; i < 3; i++) {
            channels[i] = addRenderableWidget(new Channel(x, y + i * 20, W - 20, 16, names[i], 16 - 8 * i));
        }
        y += 62;
        hex = new EditBox(font, x + 40, y, 70, 16, Component.literal("Hex"));
        hex.setMaxLength(7);
        hex.setValue(String.format("#%06X", rgb));
        hex.setResponder(t -> {
            String v = t.startsWith("#") ? t.substring(1) : t;
            if (v.matches("[0-9a-fA-F]{6}")) {
                typing = true;
                set(Integer.parseInt(v, 16));
                typing = false;
            }
        });
        addRenderableWidget(hex);
        y += 22;
        int sw = (W - 20 - 2 * (SWATCHES.length - 1)) / SWATCHES.length;
        for (int i = 0; i < SWATCHES.length; i++) {
            int c = SWATCHES[i];
            swatches[i] = addRenderableWidget(MachineUi.button(x + i * (sw + 2), y, sw, 14, Component.empty(), b -> set(c), () -> 0xFF000000 | c));
        }
        addRenderableWidget(MachineUi.button(left() + W - 160, top() + H - 22, 70, 16, Component.literal("Cancel"), b -> onClose(), () -> 0xFF34405A));
        addRenderableWidget(MachineUi.button(left() + W - 80, top() + H - 22, 70, 16, Component.literal("Done"), b -> {
            done.accept(rgb);
            onClose();
        }, () -> MachineUi.GOOD));
    }

    /** This colour now (from a swatch, the hex code, or a slider): everything else shows it. */
    private void set(int c) {
        rgb = c & 0xFFFFFF;
        for (Channel ch : channels) {
            if (ch != null) ch.show();
        }
        if (hex != null && !typing) hex.setValue(String.format("#%06X", rgb));
    }

    private final class Channel extends AbstractSliderButton {
        private final String label;
        private final int shift;

        Channel(int x, int y, int w, int h, String label, int shift) {
            super(x, y, w, h, Component.empty(), (rgb >> shift & 255) / 255.0);
            this.label = label;
            this.shift = shift;
            updateMessage();
        }

        void show() {
            value = (rgb >> shift & 255) / 255.0;
            updateMessage();
        }

        @Override
        public void updateMessage() {
            setMessage(Component.literal(label + ": " + (int) Math.round(value * 255)));
        }

        @Override
        public void applyValue() {
            int v = (int) Math.round(value * 255);
            set(rgb & ~(255 << shift) | v << shift);
        }

        @Override
        public void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            // (its track: from none of this to all of it, the others as they are)
            int lo = rgb & ~(255 << shift), hi = lo | 255 << shift;
            g.fillGradient(getX(), getY(), getX() + width, getY() + height, 0xFF000000 | lo, 0xFF000000 | lo);
            for (int i = 0; i < width; i += 2) {
                int v = i * 255 / Math.max(1, width - 1);
                g.fill(getX() + i, getY(), getX() + i + 2, getY() + height, 0xFF000000 | lo | v << shift);
            }
            int kx = getX() + (int) (value * (width - 6));
            g.fill(kx - 1, getY() - 1, kx + 7, getY() + height + 1, 0xFF101010);
            g.fill(kx, getY(), kx + 6, getY() + height, 0xFFF0F0F0);
            int text = (lo >> 16 & 255) + (lo >> 8 & 255) + (lo & 255) > 400 ? 0xFF101010 : 0xFFFFFFFF;
            g.drawCenteredString(Minecraft().font, getMessage(), getX() + width / 2, getY() + (height - 8) / 2, text);
        }
    }

    private static net.minecraft.client.Minecraft Minecraft() {
        return net.minecraft.client.Minecraft.getInstance();
    }

    public void renderBackground121(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g);
        int x = left(), y = top();
        MachineUi.panel(g, x, y, W, H, ACCENT);
        MachineUi.header(g, font, title, Component.literal(String.format("#%06X", rgb)), x, y, W, 0xFF000000 | rgb);
        // the preview: the colour, and a line of words in it (karaoke: sung in the first colour, still to sing in the second)
        g.fillGradient(x + 10, y + 22, x + W - 10, y + 68, 0xFF141A2E, 0xFF2A2140);
        g.fill(x + 16, y + 30, x + 46, y + 60, 0xFF000000 | rgb);
        g.drawString(font, "Hex", x + 10, y + 140, MachineUi.DIM, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        this.renderBackground121(g, mx, my, pt);
        super.render(g, mx, my, pt);
        // (each swatch in its colour; the one picked outlined)
        for (int i = 0; i < SWATCHES.length; i++) {
            var b = swatches[i];
            if (b == null) continue;
            if (SWATCHES[i] == rgb) g.fill(b.getX() - 1, b.getY() - 1, b.getX() + b.getWidth() + 1, b.getY() + b.getHeight() + 1, 0xFFFFFFFF);
            g.fill(b.getX() + 1, b.getY() + 1, b.getX() + b.getWidth() - 1, b.getY() + b.getHeight() - 1, 0xFF000000 | SWATCHES[i]);
        }
        boolean second = name.startsWith("Karaoke");
        int first = second ? LyricsDraw.colour(s, 0xB98CFF, 0, System.currentTimeMillis()) : rgb, rest = second ? rgb : s.second();
        Component sung = Component.literal("Sing it ").withStyle(s.letters.style).withStyle(st121 -> st121.withColor(first));
        Component left = Component.literal("loud").withStyle(s.letters.style).withStyle(st121 -> st121.withColor(s.style == LyricsSettings.Style.KARAOKE || second ? rest : first));
        Component line = Component.empty().append(sung).append(left);
        var pose = g.pose();
        pose.pushPose();
        float k = 1.8F, cx = left() + 56 + (W - 66) / 2.0F;
        pose.translate(cx, top() + 45, 0);
        pose.scale(k, k, 1);
        g.drawString(font, line, -font.width(line) / 2, -4, 0xFFFFFFFF, true);
        pose.popPose();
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
