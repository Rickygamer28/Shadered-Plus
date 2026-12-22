package com.example.skyblocks.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The aquariums' looks, each on or off (for every aquarium, on this computer): opened from the aquarium's menu. */
public class AquariumLooksScreen extends Screen {
    private static final int W = 420, COL = (W - 30) / 2;
    private final Screen parent;

    public AquariumLooksScreen(Screen parent) {
        super(Component.translatable("screen.skyblocks.aquarium_looks"));
        this.parent = parent;
    }

    private int panelH() {
        return 34 + rows() * row() + 34;
    }

    /** A row's height: smaller on a small screen (or a big GUI scale), so it all still fits. */
    private int row() {
        return Math.max(14, Math.min(22, (height - 72) / rows()));
    }

    private static int rows() {
        return (AquariumSettings.LOOKS.length + 1) / 2;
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
        for (int i = 0; i < AquariumSettings.LOOKS.length; i++) {
            final int k = i;
            addRenderableWidget(Button.builder(label(k), b -> {
                AquariumSettings.setLook(k, !AquariumSettings.look(k));
                b.setMessage(label(k));
            }).bounds(left() + 10 + (i / rows()) * (COL + 10), top() + 28 + (i % rows()) * row(), COL, row() - 2)
                    .tooltip(Tooltip.create(Component.translatable("screen.skyblocks.aquarium_look_tip." + AquariumSettings.LOOKS[k]))).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(left() + W / 2 - 40, top() + panelH() - 28, 80, 20).build());
    }

    private static Component label(int k) {
        boolean on = AquariumSettings.look(k);
        return Component.translatable("screen.skyblocks.aquarium_look." + AquariumSettings.LOOKS[k])
                .append(Component.literal(on ? ": On" : ": Off").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED));
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(left(), top(), left() + W, top() + panelH(), 0xC0101018);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, left() + W / 2, top() + 10, 0xFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
