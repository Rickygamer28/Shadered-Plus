package com.example.skyblocks.client;

import com.example.skyblocks.CoreMonitorBlockEntity;
import com.example.skyblocks.PowerCoreBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** A core monitor's screen: its core's status and its graph, big (10 minutes, an hour or a day) - from anywhere. */
public class CoreMonitorScreen extends Screen {
    private static final int W = 300, H = 200;
    private final BlockPos pos;
    private int left, top, span;
    private final Button[] spanButtons = new Button[3];

    public CoreMonitorScreen(BlockPos pos) {
        super(Component.translatable("block.skyblocks.core_monitor"));
        this.pos = pos;
    }

    public static void open(BlockPos pos) {
        Minecraft.getInstance().setScreen(new CoreMonitorScreen(pos));
    }

    private CoreMonitorBlockEntity be() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.getBlockEntity(pos) instanceof CoreMonitorBlockEntity m ? m : null;
    }

    private int accent() {
        CoreMonitorBlockEntity be = be();
        return CoreMonitorRenderer.ACCENT[be == null ? 0 : Math.floorMod(be.skin(), CoreMonitorRenderer.ACCENT.length)];
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        int sw = (W - 16 - 8) / 3;
        for (int i = 0; i < spanButtons.length; i++) {
            int k = i;
            spanButtons[i] = addRenderableWidget(MachineUi.button(left + 8 + i * (sw + 4), top + 50, sw, 14, EnergyGraph.spanName(i), b -> span = k, this::accent));
        }
    }

    @Override
    public void tick() {
        if (be() == null || minecraft.player == null || minecraft.player.distanceToSqr(pos.getCenter()) > 16 * 16) {
            onClose();
            return;
        }
        for (int i = 0; i < spanButtons.length; i++) {
            spanButtons[i].active = span != i;
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        MachineUi.panel(g, left, top, W, H, accent());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        CoreMonitorBlockEntity be = be();
        if (be == null) {
            return;
        }
        int accent = accent();
        Component status = be.status() == CoreMonitorBlockEntity.NONE ? Component.translatable("screen.skyblocks.core_monitor.none")
                : be.status() == CoreMonitorBlockEntity.NO_SIGNAL ? Component.translatable("screen.skyblocks.core_monitor.no_signal")
                : be.core() == null ? Component.empty() : com.example.skyblocks.CoreTunerItem.whereOf(be.core());
        MachineUi.header(g, font, title, status, left, top, W, be.status() == CoreMonitorBlockEntity.LIVE ? accent : MachineUi.DIM);
        if (be.status() != CoreMonitorBlockEntity.LIVE) {
            g.drawCenteredString(font, Component.translatable(be.status() == CoreMonitorBlockEntity.NONE ? "screen.skyblocks.core_monitor.how" : "screen.skyblocks.core_monitor.far"),
                    width / 2, top + H / 2, MachineUi.SOFT);
            return;
        }
        double full = Math.min(1.0, be.energy() / (double) Math.max(1, be.capacity()));
        MachineUi.bar(g, left + 8, top + 24, W - 16, 10, (float) full, accent);
        g.drawString(font, Component.translatable("screen.skyblocks.power_core.stored", PowerCoreBlockEntity.fe(be.energy()), PowerCoreBlockEntity.fe(be.capacity()))
                .append(String.format(java.util.Locale.ROOT, "  (%.1f%%)", full * 100)), left + 8, top + 38, MachineUi.TEXT, false);
        String rates = Component.translatable("screen.skyblocks.power_core.in", PowerCoreBlockEntity.fe(be.rateIn())).getString() + "   "
                + Component.translatable("screen.skyblocks.power_core.out", PowerCoreBlockEntity.fe(be.rateOut())).getString();
        g.drawString(font, rates, left + W - 8 - font.width(rates), top + H - 16, MachineUi.SOFT, false);
        EnergyGraph.draw(g, font, left + 8, top + 70, W - 16, H - 92, EnergyGraph.get(pos, span, true), span, accent, mouseX, mouseY);
        if (be.netSize() > 1) {
            g.drawString(font, Component.translatable("screen.skyblocks.power_core.network", be.netSize(),
                    String.format(java.util.Locale.ROOT, "%.1f%%", 100.0 * Math.min(1.0, be.netEnergy() / (double) Math.max(1, be.netCapacity())))),
                    left + 8, top + H - 16, MachineUi.DIM, false);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
