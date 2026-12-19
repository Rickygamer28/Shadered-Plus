package com.example.skyblocks.client;

import com.example.skyblocks.QuarryBlockEntity;
import com.example.skyblocks.QuarryPickPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The pickaxe the quarry's little miner swings: every pickaxe there is - Minecraft's and every other mod's (found by
 * themselves: tagged as pickaxes, made as one, or able to dig as one) - to pick from, with a search.
 */
public class QuarryPickScreen extends Screen {
    private static final int ACCENT = 0xFFE8B060, COLS = 9, ROWS = 5, CELL = 20, W = 8 + COLS * CELL + 16, H = MachineUi.HEAD + 26 + ROWS * CELL + 30;
    private static List<Item> all;
    private final Screen parent;
    private final QuarryBlockEntity q;
    private final List<Item> shown = new ArrayList<>();
    private EditBox search;
    private int scroll;

    public QuarryPickScreen(Screen parent, QuarryBlockEntity q) {
        super(Component.literal("Its pickaxe"));
        this.parent = parent;
        this.q = q;
    }

    /** Every pickaxe there is, by mod then name (looked for once). */
    private static List<Item> all() {
        if (all == null) {
            all = new ArrayList<>();
            for (Item i : BuiltInRegistries.ITEM) {
                try {
                    if (QuarryBlockEntity.isPickaxe(i)) all.add(i);
                } catch (RuntimeException ignored) {
                    // (an item that can't be asked: left out)
                }
            }
            all.sort((a, b) -> {
                var ka = BuiltInRegistries.ITEM.getKey(a);
                var kb = BuiltInRegistries.ITEM.getKey(b);
                int c = Boolean.compare(!"minecraft".equals(ka.getNamespace()), !"minecraft".equals(kb.getNamespace()));
                return c != 0 ? c : ka.toString().compareTo(kb.toString());
            });
        }
        return all;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - H) / 2;
    }

    @Override
    protected void init() {
        search = new EditBox(font, left() + 9, top() + MachineUi.HEAD + 6, W - 18, 12, Component.literal("Search"));
        search.setHint(Component.literal("Search pickaxes or mods..."));
        search.setResponder(s -> filter());
        addRenderableWidget(search);
        addRenderableWidget(MachineUi.button(left() + W - 62, top() + H - 22, 54, 16, Component.literal("Back"), b -> onClose(), () -> 0xFF34405A));
        filter();
    }

    private void filter() {
        String f = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (Item i : all()) {
            if (f.isEmpty() || BuiltInRegistries.ITEM.getKey(i).toString().contains(f)
                    || new ItemStack(i).getHoverName().getString().toLowerCase(Locale.ROOT).contains(f)) {
                shown.add(i);
            }
        }
        scroll = 0;
    }

    private int gridY() {
        return top() + MachineUi.HEAD + 24;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int x = left(), y = top();
        MachineUi.header(g, font, title, Component.literal(shown.size() + " found"), x, y, W, ACCENT);
        int maxScroll = Math.max(0, (shown.size() + COLS - 1) / COLS - ROWS);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        Item now = q.pick().getItem();
        Item hover = null;
        int gy = gridY();
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int i = (scroll + r) * COLS + c;
                int cx = x + 8 + c * CELL, cy = gy + r * CELL;
                g.fill(cx, cy, cx + CELL - 2, cy + CELL - 2, MachineUi.TRACK);
                if (i >= shown.size()) continue;
                Item it = shown.get(i);
                boolean over = mouseX >= cx && mouseX < cx + CELL - 2 && mouseY >= cy && mouseY < cy + CELL - 2;
                if (it == now) {
                    g.fill(cx - 1, cy - 1, cx + CELL - 1, cy + CELL - 1, ACCENT);
                    g.fill(cx, cy, cx + CELL - 2, cy + CELL - 2, 0xFF3A3020);
                } else if (over) {
                    g.fill(cx, cy, cx + CELL - 2, cy + CELL - 2, 0xFF34405A);
                }
                g.renderItem(new ItemStack(it), cx + 1, cy + 1);
                if (over) hover = it;
            }
        }
        if (maxScroll > 0) {
            int trackY = gy, trackH = ROWS * CELL - 2;
            int knobH = Math.max(10, trackH * ROWS / ((shown.size() + COLS - 1) / COLS));
            int knobY = trackY + (trackH - knobH) * scroll / maxScroll;
            g.fill(x + W - 7, trackY, x + W - 5, trackY + trackH, MachineUi.TRACK);
            g.fill(x + W - 7, knobY, x + W - 5, knobY + knobH, ACCENT);
        }
        if (shown.isEmpty()) {
            g.drawString(font, "No pickaxe like that", x + 10, gy + 6, MachineUi.FAINT, false);
        }
        g.drawString(font, MachineUi.fit(font, "Swinging: " + q.pick().getHoverName().getString(), W - 80), x + 8, y + H - 18, MachineUi.DIM, false);
        if (hover != null) {
            g.renderTooltip(font, new ItemStack(hover), mouseX, mouseY);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        MachineUi.panel(g, left(), top(), W, H, ACCENT);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int gy = gridY();
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int i = (scroll + r) * COLS + c;
                int cx = left() + 8 + c * CELL, cy = gy + r * CELL;
                if (i < shown.size() && mouseX >= cx && mouseX < cx + CELL - 2 && mouseY >= cy && mouseY < cy + CELL - 2) {
                    PacketDistributor.sendToServer(new QuarryPickPayload(q.getBlockPos(), BuiltInRegistries.ITEM.getKey(shown.get(i)).toString()));
                    if (minecraft != null) {
                        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        scroll -= (int) Math.signum(dy);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (search.isFocused() && key != 256) {
            return search.keyPressed(key, scan, mods) || search.canConsumeInput() || super.keyPressed(key, scan, mods);
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void tick() {
        if (q.isRemoved() || minecraft == null || minecraft.player == null || minecraft.player.containerMenu == minecraft.player.inventoryMenu) {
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
