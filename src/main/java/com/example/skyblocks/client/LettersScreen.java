package com.example.skyblocks.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Every style of letters for the song's words, each shown in its own letters (and your colours) - click one to choose it. */
public class LettersScreen extends Screen {
    private static final int W = 372, COLS = 3, CARD_H = 34, GAP = 4, ACCENT = 0xFFFFB347;
    private static final String SAMPLE = "Sing it loud";
    private final Screen back;
    private final LyricsSettings s;
    private float scroll, shown;

    public LettersScreen(Screen back, LyricsSettings s) {
        super(Component.literal("Letters"));
        this.back = back;
        this.s = s;
    }

    private int h() {
        return Math.min(height - 8, 300);
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - h()) / 2;
    }

    private int cardW() {
        return (W - 20 - GAP * (COLS - 1)) / COLS;
    }

    /** The list's area (inside the window, under its header, above its buttons). */
    private int listTop() {
        return top() + 22;
    }

    private int listBottom() {
        return top() + h() - 26;
    }

    private float maxScroll() {
        int rows = (LyricsSettings.Letters.values().length + COLS - 1) / COLS;
        return Math.max(0, rows * (CARD_H + GAP) - GAP - (listBottom() - listTop()));
    }

    @Override
    protected void init() {
        addRenderableWidget(MachineUi.button(left() + W - 80, top() + h() - 22, 70, 16, Component.literal("Back"), b -> onClose(), () -> 0xFF34405A));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dy) {
        scroll = Mth.clamp(scroll - (float) dy * 24, 0, maxScroll());
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (my >= listTop() && my < listBottom()) {
            LyricsSettings.Letters[] all = LyricsSettings.Letters.values();
            for (int i = 0; i < all.length; i++) {
                int x = cardX(i), y = cardY(i);
                if (mx >= x && mx < x + cardW() && my >= y && my < y + CARD_H) {
                    s.letters = all[i];
                    minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                            net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    onClose();
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private int cardX(int i) {
        return left() + 10 + (i % COLS) * (cardW() + GAP);
    }

    private int cardY(int i) {
        return listTop() + (i / COLS) * (CARD_H + GAP) - Math.round(shown);
    }

    public void renderBackground121(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g);
        MachineUi.panel(g, left(), top(), W, h(), ACCENT);
        MachineUi.header(g, font, title, Component.literal(s.letters.label), left(), top(), W, ACCENT);
        g.drawString(font, "Scroll for more - click one to choose it", left() + 10, top() + h() - 18, MachineUi.FAINT, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        this.renderBackground121(g, mx, my, pt);
        super.render(g, mx, my, pt);
        shown += (scroll - shown) * Math.min(1, pt * 0.5F + 0.3F);
        long now = System.currentTimeMillis();
        LyricsSettings.Letters[] all = LyricsSettings.Letters.values();
        g.enableScissor(left() + 6, listTop(), left() + W - 6, listBottom());
        for (int i = 0; i < all.length; i++) {
            LyricsSettings.Letters l = all[i];
            int x = cardX(i), y = cardY(i), w = cardW();
            if (y + CARD_H < listTop() || y > listBottom()) continue;
            boolean on = l == s.letters, over = mx >= x && mx < x + w && my >= y && my < y + CARD_H && my >= listTop() && my < listBottom();
            g.fill(x, y, x + w, y + CARD_H, on ? 0xFF3A2E1A : over ? 0xFF262E40 : 0xFF1A2130);
            int edge = on ? ACCENT : over ? 0xFF5A6A8A : 0xFF2C3548;
            g.fill(x, y, x + w, y + 1, edge);
            g.fill(x, y + CARD_H - 1, x + w, y + CARD_H, edge);
            g.fill(x, y, x + 1, y + CARD_H, edge);
            g.fill(x + w - 1, y, x + w, y + CARD_H, edge);
            g.drawString(font, l.label, x + 4, y + 3, on ? ACCENT : MachineUi.DIM, false);
            // the sample, in its letters and your colours, as big as fits
            Component sample = Component.literal(SAMPLE).withStyle(l.style);
            float sw = font.width(sample), k = Math.min(1.5F, (w - 10) / Math.max(1, sw));
            int colour = LyricsDraw.colour(s, 0xB98CFF, 0, now) | 0xFF000000;
            var pose = g.pose();
            pose.pushPose();
            pose.translate(x + w / 2.0F, y + 22, 0);
            pose.scale(k, k, 1);
            g.drawString(font, sample, Math.round(-sw / 2), -4, colour, true);
            pose.popPose();
        }
        g.disableScissor();
        // (the scroll bar)
        float max = maxScroll();
        if (max > 0) {
            int track = listBottom() - listTop(), bar = Math.max(16, (int) (track * track / (track + max)));
            int by = listTop() + (int) ((track - bar) * (shown / max));
            g.fill(left() + W - 5, by, left() + W - 3, by + bar, 0x80FFFFFF);
        }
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
