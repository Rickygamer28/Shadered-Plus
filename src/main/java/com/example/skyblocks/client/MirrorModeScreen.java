package com.example.skyblocks.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Crouch and right-click a mirror with an empty hand: this mirror's performance mode (High: as sharp as it gets; Medium:
 * its picture drawn at three quarters and sharpened back up; Low: at half, sharpened, the mirrors seen in it redrawn
 * every other frame), and the looks and savings for all mirrors (MirrorSettings, kept on this computer).
 */
public class MirrorModeScreen extends Screen {
    private static final int W = 380, COL = (W - 30) / 2, ROW = 22;
    private static final String[] MODES = {"high", "medium", "low"};
    private final String key;

    public MirrorModeScreen(String key) {
        super(Component.translatable("screen.skyblocks.mirror"));
        this.key = key;
    }

    private static int rows() {
        return (MirrorSettings.OPTIONS.length + 1) / 2;
    }

    private int panelH() {
        return 28 + 14 + ROW + 18 + rows() * ROW + 34;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return Math.max(2, (height - panelH()) / 2);
    }

    @Override
    protected void init() {
        clearWidgets();
        int mode = MirrorSettings.mode(key);
        int bw = (W - 40) / 3;
        for (int i = 0; i < MODES.length; i++) {
            final int m = i;
            boolean chosen = m == mode;
            Component label = Component.translatable("screen.skyblocks.mirror_mode." + MODES[m]);
            Button b = Button.builder(chosen ? label.copy().withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD) : label, x -> {
                MirrorSettings.setMode(key, m);
                init();
            }).bounds(left() + 10 + i * (bw + 10), top() + 42, bw, 20)
                    .tooltip(Tooltip.create(Component.translatable("screen.skyblocks.mirror_mode_tip." + MODES[m]))).build();
            b.active = !chosen;
            addRenderableWidget(b);
        }
        int y0 = top() + 42 + ROW + 18;
        for (int i = 0; i < MirrorSettings.OPTIONS.length; i++) {
            final int k = i;
            addRenderableWidget(Button.builder(label(k), b -> {
                MirrorSettings.set(k, !MirrorSettings.on(k));
                b.setMessage(label(k));
            }).bounds(left() + 10 + (i / rows()) * (COL + 10), y0 + (i % rows()) * ROW, COL, 20)
                    .tooltip(Tooltip.create(Component.translatable("screen.skyblocks.mirror_option_tip." + MirrorSettings.OPTIONS[k]))).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(left() + W / 2 - 40, top() + panelH() - 28, 80, 20).build());
    }

    private static Component label(int k) {
        boolean on = MirrorSettings.on(k);
        return Component.translatable("screen.skyblocks.mirror_option." + MirrorSettings.OPTIONS[k])
                .append(Component.literal(on ? ": On" : ": Off").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(left(), top(), left() + W, top() + panelH(), 0xC0101018);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, left() + W / 2, top() + 10, 0xFFFFFF);
        g.drawString(font, Component.translatable("screen.skyblocks.mirror_this"), left() + 10, top() + 30, 0xC8C8D0);
        g.drawString(font, Component.translatable("screen.skyblocks.mirror_all"), left() + 10, top() + 42 + ROW + 6, 0xC8C8D0);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
