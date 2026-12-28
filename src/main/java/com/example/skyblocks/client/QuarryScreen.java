package com.example.skyblocks.client;

import com.example.skyblocks.QuarryBlockEntity;
import com.example.skyblocks.QuarryMenu;
import com.example.skyblocks.QuarryPayload;
import com.example.skyblocks.QuarryUpgradeItem;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The quarry's screen (QuarryMenu): its area (any size), its look, start and stop; how it's going; its upgrades and
 * fuel; what the ore radar has counted; what it's dug.
 */
public class QuarryScreen extends AbstractContainerScreen<QuarryMenu> {
    private static final int ACCENT = 0xFF6FE8B0;
    public static final String[] SKINS = {"Laser bore", "Singularity", "Nanobots", "Scanner", "Crystal", "Mini you"};
    private static final String[] STATUS = {"Stopped", "Digging", "Done", "Full - empty it, or put a chest beside it", "Waiting for its area to load", "Held by redstone"};
    private EditBox wBox, lBox, dBox;
    private Button run, skin, show, ores, pickButton, redstone;
    private static final String[] REDSTONE = {"Redstone: ignored", "Redstone: holds it", "Redstone: runs it"};

    public QuarryScreen(QuarryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = QuarryMenu.W;
        imageHeight = QuarryMenu.H;
        inventoryLabelX = QuarryMenu.INVENTORY_X;
        inventoryLabelY = QuarryMenu.INVENTORY_Y - 11;
        titleLabelX = 8;
        titleLabelY = 6;
    }

    @Override
    protected void init() {
        super.init();
        QuarryBlockEntity q = menu.quarry();
        int x = leftPos, y = topPos;
        wBox = box(x + 8, y + 30, q == null ? 16 : q.width());
        lBox = box(x + 52, y + 30, q == null ? 16 : q.length());
        dBox = box(x + 96, y + 30, q == null ? 0 : q.depth());
        addRenderableWidget(MachineUi.button(x + 138, y + 30, 32, 14, Component.literal("Set"), b -> apply(), () -> ACCENT));
        run = addRenderableWidget(MachineUi.button(x + 8, y + 50, 52, 16, Component.literal("Start"), b -> press(0), () -> MachineUi.GOOD));
        skin = addRenderableWidget(MachineUi.button(x + 64, y + 50, 64, 16, Component.literal(""), b -> press(1), () -> 0xFFB98CFF));
        show = addRenderableWidget(MachineUi.button(x + 132, y + 50, 38, 16, Component.literal(""), b -> press(2), () -> 0xFF34405A));
        // (the ore radar's list: on its own screen)
        ores = addRenderableWidget(MachineUi.button(x + QuarryMenu.UPGRADES_X, y + 82, 92, 16, Component.literal("Ores..."), b -> {
            QuarryBlockEntity qq = menu.quarry();
            if (qq != null && minecraft != null) minecraft.setScreen(new QuarryOresScreen(this, qq));
        }, () -> 0xFFFFC870));
        // (the little miner's look: its pickaxe, chosen from every pickaxe there is)
        pickButton = addRenderableWidget(MachineUi.button(x + 290, y + 30, 50, 16, Component.literal("Pickaxe"), b -> {
            QuarryBlockEntity qq = menu.quarry();
            if (qq != null && minecraft != null) minecraft.setScreen(new QuarryPickScreen(this, qq));
        }, () -> 0xFFE8B060));
        // (what a redstone signal does: nothing, holds it while on, or lets it dig only while on)
        redstone = addRenderableWidget(MachineUi.button(x + QuarryMenu.UPGRADES_X, y + 102, 150, 16, Component.literal(""), b -> press(3), () -> 0xFFE04848));
        labels();
    }

    private EditBox box(int x, int y, int value) {
        EditBox b = new EditBox(font, x, y, 40, 14, Component.empty());
        b.setMaxLength(4);
        b.setFilter(s -> s.matches("\\d{0,4}"));
        b.setValue(String.valueOf(value));
        return addRenderableWidget(b);
    }

    private static int num(EditBox b, int fallback) {
        try {
            return Integer.parseInt(b.getValue());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void apply() {
        QuarryBlockEntity q = menu.quarry();
        if (q == null) return;
        PacketDistributor.sendToServer(new QuarryPayload(menu.pos, Math.max(1, num(wBox, q.width())), Math.max(1, num(lBox, q.length())), num(dBox, q.depth())));
    }

    private void press(int id) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private void labels() {
        QuarryBlockEntity q = menu.quarry();
        if (q == null || run == null) return;
        run.setMessage(Component.literal(q.running() ? "Stop" : "Start"));
        skin.setMessage(Component.literal(SKINS[q.skin()]));
        show.setMessage(Component.literal(q.showArea() ? "Area" : "Area off"));
        ores.visible = q.has(QuarryUpgradeItem.Kind.ORE_RADAR);
        pickButton.visible = q.skin() == QuarryBlockEntity.MINI;
        redstone.setMessage(Component.literal(REDSTONE[Math.floorMod(q.redstone(), REDSTONE.length)]));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        labels();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        // (typing in a box: the inventory key doesn't shut the screen)
        if ((wBox.isFocused() || lBox.isFocused() || dBox.isFocused()) && key != 256) {
            if (key == 257 || key == 335) apply();
            return wBox.keyPressed(key, scan, mods) || lBox.keyPressed(key, scan, mods) || dBox.keyPressed(key, scan, mods) || true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        MachineUi.panel(g, x, y, imageWidth, imageHeight, ACCENT);
        MachineUi.slots(g, menu, x, y);
        QuarryBlockEntity q = menu.quarry();
        g.drawString(font, "Wide", x + 8, y + 20, MachineUi.DIM, false);
        g.drawString(font, "Long", x + 52, y + 20, MachineUi.DIM, false);
        g.drawString(font, "Deep (0: all)", x + 96, y + 20, MachineUi.DIM, false);
        g.drawString(font, "Upgrades", QuarryMenu.UPGRADES_X + x - 1, y + 20, MachineUi.DIM, false);
        g.drawString(font, "Fuel", QuarryMenu.FUEL_X + x - 1, y + 20, MachineUi.DIM, false);
        if (q == null) return;
        if (q.skin() == QuarryBlockEntity.MINI) {
            // (its pickaxe, under its button)
            g.renderItem(q.pick(), x + 307, y + 50);
        }
        int sy = y + 68;
        int st = Math.max(0, Math.min(STATUS.length - 1, q.status()));
        g.drawString(font, MachineUi.fit(font, STATUS[st], 176), x + 8, sy, st == QuarryBlockEntity.RUNNING ? MachineUi.GOOD : st == QuarryBlockEntity.DONE ? ACCENT
                : st == QuarryBlockEntity.IDLE ? MachineUi.DIM : MachineUi.WARN, false);
        double perSecond = 20.0 / q.ticksPerBlock();
        g.drawString(font, q.mined() + " dug - layer " + q.layer() + " (to " + q.bottom() + ")", x + 8, sy + 11, MachineUi.SOFT, false);
        g.drawString(font, MachineUi.fit(font, String.format("%.1f blocks a second", perSecond), 176), x + 8, sy + 22, MachineUi.DIM, false);
        if (q.has(QuarryUpgradeItem.Kind.ENERGY)) {
            // its battery: how full, and whether it's powered (four times as fast)
            int fe = q.energy();
            String b = "Battery " + compactFe(fe) + " / 1M FE" + (q.powered() ? "  x4" : "  (empty: normal speed)");
            g.drawString(font, MachineUi.fit(font, b, 168), x + 8, sy + 33, q.powered() ? 0xFFFFD060 : MachineUi.FAINT, false);
            MachineUi.bar(g, x + 8, sy + 43, 168, 2, fe / (float) QuarryBlockEntity.BATTERY, 0xFFFFD060);
        }
        // the ore radar: how many left, in all (each ore's own count: its screen, from the button below)
        if (q.has(QuarryUpgradeItem.Kind.ORE_RADAR)) {
            int rx = x + QuarryMenu.UPGRADES_X, ry = y + 70;
            Map<String, Integer> r = q.radar();
            int left = 0;
            for (int n : r.values()) left += n;
            String line = r.isEmpty() && q.radarDone() < 1 ? "Counting " + Math.round(q.radarDone() * 100) + "%" : compact(left) + " ores left";
            g.drawString(font, MachineUi.fit(font, line, 140), rx, ry, r.isEmpty() ? MachineUi.FAINT : 0xFFFFC870, false);
        }
    }

    private static String compactFe(int n) {
        return n >= 1_000_000 ? "1M" : n >= 1000 ? n / 1000 + "k" : String.valueOf(n);
    }

    private static String compact(int n) {
        return n >= 10000 ? n / 1000 + "k" : String.valueOf(n);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, MachineUi.TEXT, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, MachineUi.DIM, false);
        g.drawString(font, "Dug", QuarryMenu.BUFFER_X, QuarryMenu.BUFFER_Y - 10, MachineUi.DIM, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
