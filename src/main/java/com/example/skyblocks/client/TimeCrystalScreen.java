package com.example.skyblocks.client;

import com.example.skyblocks.TimeCrystalBlockEntity;
import com.example.skyblocks.TimeCrystalMenu;
import com.example.skyblocks.TimeCrystalPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The time crystal's screen: whether it's running, its speed (x4 .. x256) and radius (4, 8, 12 blocks - more with range
 * shards), on / off, its dome and its growth sparkles shown or not, its three upgrade shard slots (and, with a focus shard,
 * what it hurries), and your inventory. While it's open, the area it hurries is outlined in the world (TimeCrystalRenderer)
 * - the world behind it isn't blurred, to see it.
 */
public class TimeCrystalScreen extends AbstractContainerScreen<TimeCrystalMenu> {
    private static final int ACCENT = 0xFFB070FF, TEAL = 0xFF5CF0DC;
    private final Button[] speedButtons = new Button[TimeCrystalBlockEntity.SPEEDS.length];
    private final Button[] radiusButtons = new Button[TimeCrystalBlockEntity.RADII.length];
    private Button onButton, domeButton, sparkleButton, focusButton, slowButton;
    /** (For its renderer: the crystal whose screen is open - its area outlined.) */
    private static BlockPos openAt;

    public TimeCrystalScreen(TimeCrystalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 260;
        imageHeight = TimeCrystalMenu.INVENTORY_Y + 82;
        inventoryLabelY = -1000; // (no "Inventory" label: no room)
        titleLabelY = -1000;
    }

    /** Whether this crystal's screen is open (its area outlined). */
    public static boolean openFor(BlockPos pos) {
        return pos.equals(openAt) && net.minecraft.client.Minecraft.getInstance().screen instanceof TimeCrystalScreen;
    }

    private BlockPos pos() {
        return menu.pos;
    }

    private TimeCrystalBlockEntity be() {
        return menu.crystal();
    }

    private void send(int action, int value) {
        PacketDistributor.sendToServer(new TimeCrystalPayload(pos(), action, value));
    }

    @Override
    protected void init() {
        super.init();
        openAt = pos();
        int left = leftPos, top = topPos, w = imageWidth;
        int bw = (w - 16 - 3 * 4) / 4;
        for (int i = 0; i < speedButtons.length; i++) {
            final int k = i;
            speedButtons[i] = addRenderableWidget(Button.builder(Component.literal("x" + TimeCrystalBlockEntity.SPEEDS[i]), b -> send(TimeCrystalPayload.SPEED, k))
                    .bounds(left + 8 + i * (bw + 4), top + 40, bw, 16).build());
        }
        slowButton = addRenderableWidget(Button.builder(Component.empty(), b -> send(TimeCrystalPayload.SLOW, 0)).bounds(left + w - 8 - 96, top + 26, 96, 13).build());
        slowButton.setTooltip(Tooltip.create(Component.translatable("screen.skyblocks.time_crystal.slow.tip")));
        int rw = (w - 16 - 2 * 4) / 3;
        for (int i = 0; i < radiusButtons.length; i++) {
            final int k = i;
            radiusButtons[i] = addRenderableWidget(Button.builder(Component.empty(), b -> send(TimeCrystalPayload.RADIUS, k))
                    .bounds(left + 8 + i * (rw + 4), top + 72, rw, 16).build());
        }
        int tw = (w - 16 - 2 * 4) / 3;
        onButton = addRenderableWidget(Button.builder(Component.empty(), b -> send(TimeCrystalPayload.ON, 0)).bounds(left + 8, top + 94, tw, 16).build());
        onButton.setTooltip(Tooltip.create(Component.translatable("screen.skyblocks.time_crystal.hint")));
        domeButton = addRenderableWidget(Button.builder(Component.empty(), b -> send(TimeCrystalPayload.DOME, 0)).bounds(left + 12 + tw, top + 94, tw, 16).build());
        sparkleButton = addRenderableWidget(Button.builder(Component.empty(), b -> send(TimeCrystalPayload.SPARKLES, 0))
                .bounds(left + 16 + 2 * tw, top + 94, tw, 16).build());
        sparkleButton.setTooltip(Tooltip.create(Component.translatable("screen.skyblocks.time_crystal.sparkles.tip")));
        focusButton = addRenderableWidget(Button.builder(Component.empty(), b -> send(TimeCrystalPayload.FOCUS, 0))
                .bounds(left + TimeCrystalMenu.SHARDS_X + 64, top + TimeCrystalMenu.SHARDS_Y - 1, w - TimeCrystalMenu.SHARDS_X - 72, 18).build());
        focusButton.setTooltip(Tooltip.create(Component.translatable("screen.skyblocks.time_crystal.focus.tip")));
    }

    @Override
    public void removed() {
        openAt = null;
        super.removed();
    }

    @Override
    protected void containerTick() {
        TimeCrystalBlockEntity be = be();
        if (be == null) {
            return;
        }
        slowButton.setMessage(Component.translatable(be.slow() ? "screen.skyblocks.time_crystal.slowing" : "screen.skyblocks.time_crystal.hurrying"));
        for (int i = 0; i < speedButtons.length; i++) {
            speedButtons[i].setMessage(Component.literal(be.slow() ? "\u00F7" + TimeCrystalBlockEntity.SLOWS[i] : "x" + TimeCrystalBlockEntity.SPEEDS[i]));
            speedButtons[i].active = be.speedIndex() != i;
        }
        for (int i = 0; i < radiusButtons.length; i++) {
            radiusButtons[i].active = be.radiusIndex() != i;
            radiusButtons[i].setMessage(Component.translatable("screen.skyblocks.time_crystal.blocks", TimeCrystalBlockEntity.RADII[i] + 4 * be.rangeShards()));
        }
        onButton.setMessage(Component.translatable(be.on() ? "screen.skyblocks.time_crystal.on" : "screen.skyblocks.time_crystal.off"));
        domeButton.setMessage(Component.translatable(be.quiet() ? "screen.skyblocks.time_crystal.dome_quiet"
                : be.dome() ? "screen.skyblocks.time_crystal.dome_on" : "screen.skyblocks.time_crystal.dome_off"));
        domeButton.active = !be.quiet();
        sparkleButton.setMessage(Component.translatable(be.sparkles() ? "screen.skyblocks.time_crystal.sparkles_on" : "screen.skyblocks.time_crystal.sparkles_off"));
        focusButton.visible = be.focused();
        focusButton.setMessage(Component.translatable(be.focus() == 0 ? "screen.skyblocks.time_crystal.focus_plants" : "screen.skyblocks.time_crystal.focus_machines"));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // (no blur: its area, outlined in the world, is seen round the panel)
        g.fill(0, 0, width, height, 0x38000000);
        renderBg(g, partialTick, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int left = leftPos, top = topPos, w = imageWidth, h = imageHeight;
        g.fill(left - 1, top - 1, left + w + 1, top + h + 1, ACCENT);
        g.fill(left, top, left + w, top + h, 0xF0100C18);
        // its shard slots and your inventory's
        for (int i = 0; i < 3; i++) {
            slot(g, left + TimeCrystalMenu.SHARDS_X + i * 20 - 1, top + TimeCrystalMenu.SHARDS_Y - 1);
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                slot(g, left + TimeCrystalMenu.INVENTORY_X + col * 18 - 1, top + TimeCrystalMenu.INVENTORY_Y + row * 18 - 1);
            }
        }
        for (int col = 0; col < 9; col++) {
            slot(g, left + TimeCrystalMenu.INVENTORY_X + col * 18 - 1, top + TimeCrystalMenu.INVENTORY_Y + 58 - 1);
        }
    }

    private static void slot(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFF3A3150);
        g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF17121F);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        TimeCrystalBlockEntity be = be();
        if (be == null) {
            return;
        }
        int w = imageWidth;
        g.drawString(font, title, 8, 6, 0xFFF2E8FF, false);
        // a little clock in the corner, its hand going round as fast as it's set
        int cx = w - 18, cy = 12;
        long ms = System.currentTimeMillis();
        double a = be.running() ? (ms / 1000.0) * (be.slow() ? -0.3 : (1 + be.speedIndex()) * 1.5) : 0.0; // (slowing time: backwards, slowly)
        for (int i = 0; i < 12; i++) {
            double t = i / 12.0 * Math.PI * 2;
            int px = cx + (int) Math.round(Math.sin(t) * 8), py = cy - (int) Math.round(Math.cos(t) * 8);
            g.fill(px, py, px + 1, py + 1, TEAL);
        }
        for (int s = 0; s <= 6; s++) {
            int px = cx + (int) Math.round(Math.sin(a) * s), py = cy - (int) Math.round(Math.cos(a) * s);
            g.fill(px, py, px + 1, py + 1, 0xFFFFC060);
        }
        Component status = be.on() ? be.slow() ? Component.translatable("screen.skyblocks.time_crystal.status_slowing", be.slowBy(), be.radius())
                : Component.translatable("screen.skyblocks.time_crystal.status_running", be.speed(), be.radius())
                : Component.translatable("screen.skyblocks.time_crystal.status_off");
        g.drawString(font, status, 8, 17, be.on() ? TEAL : 0xFF8F8A99, false);
        g.drawString(font, Component.translatable("screen.skyblocks.time_crystal.speed"), 8, 30, 0xFFB8B0C8, false);
        g.drawString(font, Component.translatable("screen.skyblocks.time_crystal.radius"), 8, 62, 0xFFB8B0C8, false);
        g.drawString(font, Component.translatable("screen.skyblocks.time_crystal.upgrades"), 8, TimeCrystalMenu.SHARDS_Y - 11, 0xFFB8B0C8, false);
        if (!be.focused()) {
            g.drawString(font, Component.translatable("screen.skyblocks.time_crystal.area"), TimeCrystalMenu.SHARDS_X + 66, TimeCrystalMenu.SHARDS_Y + 4,
                    0xFF6F687A, false);
        }
    }
}
