package com.example.skyblocks.client;

import com.example.skyblocks.QuarryBlockEntity;
import com.example.skyblocks.QuarryUpgradeItem;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * The ore radar's list (from the quarry's screen): each ore in its area - how many are left, how many it's dug, and how
 * far through them it is. Live: one dug comes off at once, and the radar recounts the area over and over.
 */
public class QuarryOresScreen extends Screen {
    private static final int ACCENT = 0xFFFFC870, W = 236, ROW = 24, ROWS = 7, H = MachineUi.HEAD + 30 + ROWS * ROW + 30;
    private final Screen parent;
    private final QuarryBlockEntity q;
    private int scroll;

    private record Line(String id, ItemStack icon, String name, int left, int dug) {}

    public QuarryOresScreen(Screen parent, QuarryBlockEntity q) {
        super(Component.literal("Ore radar"));
        this.parent = parent;
        this.q = q;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - H) / 2;
    }

    @Override
    protected void init() {
        addRenderableWidget(MachineUi.button(left() + W - 62, top() + H - 24, 54, 16, Component.literal("Back"), b -> onClose(), () -> 0xFF34405A));
    }

    private List<Line> lines() {
        Map<String, Integer> left = q.radar(), dug = q.oresDug();
        Set<String> ids = new LinkedHashSet<>(left.keySet());
        ids.addAll(dug.keySet());
        List<Line> out = new ArrayList<>();
        for (String id : ids) {
            ItemStack icon = QuarryBlockEntity.icon(id);
            out.add(new Line(id, icon, icon.isEmpty() ? id : icon.getHoverName().getString(), left.getOrDefault(id, 0), dug.getOrDefault(id, 0)));
        }
        // (most left first; those all dug last)
        out.sort((a, b) -> a.left != b.left ? b.left - a.left : b.dug - a.dug);
        return out;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int x = left(), y = top();
        boolean radar = q.has(QuarryUpgradeItem.Kind.ORE_RADAR);
        List<Line> lines = lines();
        int totalLeft = 0, totalDug = 0;
        for (Line l : lines) {
            totalLeft += l.left;
            totalDug += l.dug;
        }
        String status = !radar ? "No radar upgrade" : q.radar().isEmpty() && q.radarDone() < 1 ? "Counting " + Math.round(q.radarDone() * 100) + "%" : totalLeft + " left";
        MachineUi.header(g, font, title, Component.literal(status), x, y, W, radar ? ACCENT : MachineUi.WARN);
        int cy = y + MachineUi.HEAD + 8;
        g.drawString(font, MachineUi.fit(font, "Area " + q.width() + " x " + q.length() + ", layers " + q.layer() + " to " + q.bottom(), W - 16), x + 8, cy,
                MachineUi.DIM, false);
        g.drawString(font, "Left", x + W - 92, cy + 12, MachineUi.FAINT, false);
        g.drawString(font, "Dug", x + W - 44, cy + 12, MachineUi.FAINT, false);
        int ly = cy + 24;
        scroll = Math.max(0, Math.min(scroll, lines.size() - ROWS));
        if (lines.isEmpty()) {
            g.drawString(font, radar ? (q.radarDone() < 1 && q.radar().isEmpty() ? "Looking through the area..." : "No ores in its area")
                    : "Put an ore radar upgrade in the quarry", x + 8, ly + 6, MachineUi.FAINT, false);
        }
        for (int i = 0; i < ROWS && scroll + i < lines.size(); i++) {
            Line l = lines.get(scroll + i);
            int ry = ly + i * ROW;
            if (i % 2 == 0) g.fill(x + 4, ry - 2, x + W - 4, ry + ROW - 2, 0x14FFFFFF);
            g.renderItem(l.icon, x + 8, ry + 1);
            int nameW = W - 30 - 100;
            g.drawString(font, MachineUi.fit(font, l.name, nameW), x + 28, ry + 2, l.left > 0 ? MachineUi.TEXT : MachineUi.DIM, false);
            // (how far through them: dug out of all there were)
            int all = l.left + l.dug;
            MachineUi.bar(g, x + 28, ry + 14, nameW, 3, all == 0 ? 0 : l.dug / (float) all, l.left > 0 ? ACCENT : MachineUi.GOOD);
            String left = l.left > 0 ? String.valueOf(l.left) : "none";
            g.drawString(font, left, x + W - 92, ry + 6, l.left > 0 ? ACCENT : MachineUi.GOOD, false);
            g.drawString(font, String.valueOf(l.dug), x + W - 44, ry + 6, MachineUi.SOFT, false);
        }
        if (lines.size() > ROWS) {
            // (a scroll bar)
            int trackY = ly - 2, trackH = ROWS * ROW;
            int knobH = Math.max(10, trackH * ROWS / lines.size());
            int knobY = trackY + (trackH - knobH) * scroll / Math.max(1, lines.size() - ROWS);
            g.fill(x + W - 6, trackY, x + W - 4, trackY + trackH, MachineUi.TRACK);
            g.fill(x + W - 6, knobY, x + W - 4, knobY + knobH, ACCENT);
        }
        g.drawString(font, totalDug + " dug in all", x + 8, y + H - 20, MachineUi.DIM, false);
        // (an ore's id, hovered)
        for (int i = 0; i < ROWS && scroll + i < lines.size(); i++) {
            int ry = ly + i * ROW;
            if (mouseX >= x + 6 && mouseX < x + 26 && mouseY >= ry && mouseY < ry + 18) {
                g.renderTooltip(font, lines.get(scroll + i).icon, mouseX, mouseY);
            }
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        MachineUi.panel(g, left(), top(), W, H, ACCENT);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        scroll -= (int) Math.signum(dy);
        return true;
    }

    @Override
    public void tick() {
        if (q.isRemoved() || minecraft == null || minecraft.player == null || minecraft.player.containerMenu == minecraft.player.inventoryMenu) {
            // (the quarry gone, or its menu shut from the server)
            if (minecraft != null && minecraft.player != null && minecraft.player.containerMenu != minecraft.player.inventoryMenu) {
                minecraft.player.closeContainer();
            } else if (minecraft != null) {
                minecraft.setScreen(null);
            }
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
