package com.example.skyblocks.client;

import com.example.skyblocks.SingularityMenu;
import com.example.skyblocks.SingularityPayloads;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The singularity's menu: what it holds (searchable, scrolling; biggest first), your inventory below. Click a kind to
 * take a stack (right-click: one, shift-click: a stack into your inventory); click with something held to put it in
 * (right-click: one); shift-click in your inventory to put a whole stack in. The destroy filter (its own page): items
 * put in its slots, and item tags typed in, are crushed to nothing when they fall in (right-click a filter item: its
 * tags, one after another, into the tag box). Vacuum: pull in dropped items from round it.
 */
public class SingularityScreen extends AbstractContainerScreen<SingularityMenu> {
    private static final int COLS = 9, ROWS = 5, GRID_X = 8, GRID_Y = 24, CELL = 18, ACCENT = 0xFF9A6BFF, RED = 0xFFFF6A7A, MAIN_W = 194;
    private EditBox search;
    private Button vacuumButton, destroyButton, addTagButton, skinButton;
    private EditBox tagBox;
    /** The destroy filter's page (instead of what it holds). */
    private boolean filterView;
    private int filterScroll, tagScroll, tagCycle;
    private static final int FILTER_Y = GRID_Y + 10, FILTER_ROWS = 2, TAG_Y = FILTER_Y + FILTER_ROWS * CELL + 11, TAG_LIST_Y = TAG_Y + 15;
    /** Where each tag's chip was drawn (x, y, w; relative to the panel), for clicking. */
    private final List<int[]> tagChips = new ArrayList<>();
    private int scroll;
    private final List<Integer> shown = new ArrayList<>(); // (indices into the menu's items; -1 - k: a destroyed kind not held)
    private final List<ItemStack> destroyedOnly = new ArrayList<>();
    private int builtVersion = -1;
    private String builtSearch = "";

    public SingularityScreen(SingularityMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = menu.crafting ? 292 : 194; // (from a crafting frame: a crafting grid beside it)
        imageHeight = SingularityMenu.INVENTORY_Y + 82;
        inventoryLabelY = SingularityMenu.INVENTORY_Y - 10;
    }

    @Override
    protected void init() {
        super.init();
        if (menu.crafting) {
            addRenderableWidget(MachineUi.button(leftPos + SingularityMenu.CRAFT_X, topPos + SingularityMenu.CRAFT_Y + 60, 92, 14,
                    Component.translatable("gui.skyblocks.singularity.clear_grid"), b -> send(SingularityMenu.CLEAR_GRID, ItemStack.EMPTY, 0), () -> ACCENT));
        }
        search = new EditBox(font, leftPos + 100, topPos + 5, 82, 10, Component.translatable("gui.skyblocks.singularity.search"));
        search.setHint(Component.translatable("gui.skyblocks.singularity.search").withStyle(st -> st.withColor(MachineUi.FAINT & 0xFFFFFF)));
        search.setBordered(false);
        search.setTextColor(MachineUi.TEXT);
        search.setMaxLength(50);
        addRenderableWidget(search);
        int by = topPos + GRID_Y + ROWS * CELL + 4;
        vacuumButton = addRenderableWidget(MachineUi.button(leftPos + 8, by, 50, 14, Component.empty(), b -> send(SingularityMenu.VACUUM, ItemStack.EMPTY, 0),
                () -> ACCENT));
        destroyButton = addRenderableWidget(MachineUi.button(leftPos + 62, by, 56, 14, Component.empty(), b -> setFilterView(!filterView), () -> RED));
        skinButton = addRenderableWidget(MachineUi.button(leftPos + 122, by, 64, 14, Component.empty(), b -> send(SingularityMenu.SKIN, ItemStack.EMPTY, 0),
                () -> ACCENT));
        tagBox = new EditBox(font, leftPos + GRID_X + 4, topPos + TAG_Y + 2, 118, 10, Component.translatable("gui.skyblocks.singularity.tag_hint"));
        tagBox.setBordered(false);
        tagBox.setTextColor(MachineUi.TEXT);
        tagBox.setHint(Component.translatable("gui.skyblocks.singularity.tag_hint").withStyle(st -> st.withColor(MachineUi.FAINT & 0xFFFFFF)));
        tagBox.setMaxLength(120);
        addRenderableWidget(tagBox);
        addTagButton = addRenderableWidget(MachineUi.button(leftPos + GRID_X + 128, topPos + TAG_Y, 34, 14,
                Component.translatable("gui.skyblocks.singularity.add_tag"), b -> addTag(), () -> RED));
        framesButton = addRenderableWidget(MachineUi.framesButton(leftPos, topPos, imageWidth, imageHeight, height,
                b -> send(SingularityMenu.FRAMES, ItemStack.EMPTY, 0), () -> ACCENT));
        framesButton.visible = false;
        setFilterView(filterView);
    }

    private net.minecraft.client.gui.components.Button framesButton;

    private void setFilterView(boolean on) {
        filterView = on;
        search.visible = !on;
        tagBox.visible = on;
        addTagButton.visible = on;
        if (on) {
            search.setFocused(false);
        } else {
            tagBox.setFocused(false);
        }
    }

    private void addTag() {
        String t = tagBox.getValue().trim();
        if (!t.isEmpty()) {
            send(SingularityMenu.DESTROY_TAG, ItemStack.EMPTY, 0, t.startsWith("#") ? t.substring(1) : t);
            tagBox.setValue("");
        }
    }

    private void send(int action, ItemStack item, int button) {
        send(action, item, button, "");
    }

    private void send(int action, ItemStack item, int button, String text) {
        PacketDistributor.sendToServer(new SingularityPayloads.Action(menu.containerId, action, item.copyWithCount(Math.max(1, item.getCount())), button, text));
    }

    /** The marked kinds, in a steady order (by name). */
    private List<ItemStack> filterItems() {
        List<ItemStack> list = new ArrayList<>();
        for (net.minecraft.world.item.Item item : menu.destroyed) {
            list.add(new ItemStack(item));
        }
        list.sort(java.util.Comparator.comparing(st -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).toString()));
        return list;
    }

    /** The filter slot under the mouse (index into filterItems, may be past its end: an empty slot), -1 none. */
    private int filterSlotAt(double mx, double my) {
        int x = (int) Math.floor((mx - leftPos - GRID_X) / CELL), y = (int) Math.floor((my - topPos - FILTER_Y) / CELL);
        if (x < 0 || x >= COLS || y < 0 || y >= FILTER_ROWS) {
            return -1;
        }
        return (y + filterScroll) * COLS + x;
    }

    /** The kinds shown, filtered by the search, most held first; then kinds marked to destroy that it doesn't hold. */
    private void rebuild() {
        String q = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        if (builtVersion == menu.contentsVersion && q.equals(builtSearch)) {
            return;
        }
        builtVersion = menu.contentsVersion;
        builtSearch = q;
        shown.clear();
        for (int i = 0; i < menu.items.size(); i++) {
            if (q.isEmpty() || menu.items.get(i).getHoverName().getString().toLowerCase(Locale.ROOT).contains(q)) {
                shown.add(i);
            }
        }
        shown.sort((a, b) -> Long.compare(menu.counts.get(b), menu.counts.get(a)));
        destroyedOnly.clear();
        for (net.minecraft.world.item.Item item : menu.destroyed) {
            boolean held = false;
            for (ItemStack s : menu.items) {
                if (s.is(item)) {
                    held = true;
                    break;
                }
            }
            ItemStack s = new ItemStack(item);
            if (!held && (q.isEmpty() || s.getHoverName().getString().toLowerCase(Locale.ROOT).contains(q))) {
                shown.add(-1 - destroyedOnly.size());
                destroyedOnly.add(s);
            }
        }
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
    }

    private int maxScroll() {
        return Math.max(0, (shown.size() + COLS - 1) / COLS - ROWS);
    }

    private ItemStack itemAt(int k) {
        return k >= 0 ? menu.items.get(k) : destroyedOnly.get(-1 - k);
    }

    private long countAt(int k) {
        return k >= 0 ? menu.counts.get(k) : 0L;
    }

    /** The entry under the mouse (index into shown), -1 none; -2: an empty cell of the grid. */
    private int cellAt(double mx, double my) {
        int x = (int) Math.floor((mx - leftPos - GRID_X) / CELL), y = (int) Math.floor((my - topPos - GRID_Y) / CELL);
        if (x < 0 || x >= COLS || y < 0 || y >= ROWS) {
            return -1;
        }
        int i = (y + scroll) * COLS + x;
        return i < shown.size() ? i : -2;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        vacuumButton.setMessage(menu.vacuum ? Component.translatable("gui.skyblocks.singularity.vacuum_reach", menu.vacuumReach)
                : Component.translatable("gui.skyblocks.singularity.vacuum"));
        ((MachineUi.Flat) vacuumButton).lit = menu.vacuum;
        vacuumButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(menu.vacuum ? Component.translatable("gui.skyblocks.singularity.vacuum_on", menu.vacuumReach)
                : Component.translatable("gui.skyblocks.singularity.vacuum_off")));
        if (minecraft != null && minecraft.level != null && minecraft.level.getBlockEntity(menu.pos) instanceof com.example.skyblocks.SingularityBlockEntity be) {
            String skin = com.example.skyblocks.SingularityBlockEntity.SKINS[Math.floorMod(be.skin(), com.example.skyblocks.SingularityBlockEntity.SKINS.length)];
            skinButton.setMessage(Component.translatable("gui.skyblocks.singularity.skin." + skin));
            MachineUi.frames(framesButton, be.chamber() > 0, be.plainFrames());
            skinButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("gui.skyblocks.singularity.skin",
                    Component.translatable("gui.skyblocks.singularity.skin." + skin))));
        }
        destroyButton.setMessage(Component.translatable(filterView ? "gui.skyblocks.singularity.back" : "gui.skyblocks.singularity.filter"));
        ((MachineUi.Flat) destroyButton).lit = filterView;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        rebuild();
        int x0 = leftPos, y0 = topPos;
        MachineUi.panel(g, x0, y0, imageWidth, imageHeight, ACCENT);
        // (the search field's bed, on the header band)
        g.fill(x0 + 96, y0 + 3, x0 + MAIN_W - 8, y0 + 15, MachineUi.SLOT_EDGE);
        g.fill(x0 + 97, y0 + 4, x0 + MAIN_W - 9, y0 + 14, MachineUi.TRACK);
        MachineUi.slots(g, menu, x0, y0);
        MachineUi.divider(g, x0 + 8, y0 + SingularityMenu.INVENTORY_Y - 13, MAIN_W - 16);
        if (menu.crafting) { // the crafting side: a line down between, the arrow to what it makes
            g.fill(x0 + MAIN_W, y0 + 24, x0 + MAIN_W + 1, y0 + imageHeight - 8, MachineUi.RULE);
            int ax = x0 + SingularityMenu.CRAFT_X + 56, ay = y0 + SingularityMenu.CRAFT_Y + 24;
            g.fill(ax, ay, ax + 12, ay + 4, MachineUi.SLOT_EDGE);
            for (int k = 0; k < 4; k++) {
                g.fill(ax + 12 + k, ay - 2 + k, ax + 13 + k, ay + 6 - k, MachineUi.SLOT_EDGE);
            }
            int rx = x0 + SingularityMenu.CRAFT_X + 76, ry = y0 + SingularityMenu.CRAFT_Y + 18;
            g.fill(rx - 4, ry - 4, rx + 20, ry + 20, ACCENT);
            g.fill(rx - 3, ry - 3, rx + 19, ry + 19, MachineUi.BG);
            MachineUi.slot(g, rx, ry);
        }
        if (filterView) {
            renderFilter(g, mouseX, mouseY);
            return;
        }
        // the grid
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                MachineUi.slot(g, x0 + GRID_X + c * CELL + 1, y0 + GRID_Y + r * CELL + 1);
            }
        }
        // the scroll bar
        int bx = x0 + GRID_X + COLS * CELL + 4, by = y0 + GRID_Y, bh = ROWS * CELL - 1;
        g.fill(bx, by, bx + 4, by + bh, MachineUi.TRACK);
        int max = maxScroll();
        int knob = Math.max(10, bh / Math.max(1, max + 1));
        int ky = by + (max == 0 ? 0 : (bh - knob) * scroll / max);
        g.fill(bx, ky, bx + 4, ky + knob, max == 0 ? MachineUi.SLOT_EDGE : ACCENT);
        // the kinds it holds, with how many
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int i = (r + scroll) * COLS + c;
                if (i >= shown.size()) {
                    continue;
                }
                int k = shown.get(i);
                ItemStack stack = itemAt(k);
                int cx = leftPos + GRID_X + c * CELL + 1, cy = topPos + GRID_Y + r * CELL + 1;
                g.renderItem(stack, cx, cy);
                g.pose().pushPose();
                g.pose().translate(0.0F, 0.0F, 200.0F);
                if (menu.destroyed.contains(stack.getItem())) {
                    g.fill(cx, cy, cx + 16, cy + 16, 0x88C02020);
                    g.drawString(font, "x", cx + 1, cy, 0xFFFF6060, true);
                }
                long n = countAt(k);
                if (n > 0) {
                    String s = SingularityMenu.amount(n);
                    float k2 = font.width(s) * 0.75F <= 12.0F ? 0.75F : 0.5F; // (smaller when it wouldn't fit in the slot)
                    g.pose().translate(cx + 17.0F, cy + 17.0F, 0.0F);
                    g.pose().scale(k2, k2, 1.0F);
                    g.drawString(font, s, -font.width(s), -font.lineHeight + 1, 0xFFFFFFFF, true);
                }
                g.pose().popPose();
            }
        }
    }

    /** The destroy filter's page: the marked kinds' slots, the tag box, the tags marked (click one to take it out). */
    private void renderFilter(GuiGraphics g, int mouseX, int mouseY) {
        int x0 = leftPos, y0 = topPos;
        g.drawString(font, Component.translatable("gui.skyblocks.singularity.filter_items"), x0 + GRID_X, y0 + GRID_Y, 0xFFFF9AA6, false);
        List<ItemStack> items = filterItems();
        filterScroll = Math.max(0, Math.min(filterScroll, Math.max(0, (items.size() + COLS) / COLS - FILTER_ROWS)));
        for (int r = 0; r < FILTER_ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int cx = x0 + GRID_X + c * CELL, cy = y0 + FILTER_Y + r * CELL;
                MachineUi.slot(g, cx + 1, cy + 1);
                int i = (r + filterScroll) * COLS + c;
                if (i < items.size()) {
                    g.renderItem(items.get(i), cx + 1, cy + 1);
                }
            }
        }
        g.drawString(font, Component.translatable("gui.skyblocks.singularity.filter_tags"), x0 + GRID_X, y0 + TAG_Y - 10, 0xFFFF9AA6, false);
        g.fill(x0 + GRID_X, y0 + TAG_Y, x0 + GRID_X + 124, y0 + TAG_Y + 14, MachineUi.SLOT_EDGE);
        g.fill(x0 + GRID_X + 1, y0 + TAG_Y + 1, x0 + GRID_X + 123, y0 + TAG_Y + 13, MachineUi.TRACK);
        // the tags: chips, wrapping, two lines (the mouse wheel scrolls them)
        tagChips.clear();
        int x = GRID_X, line = 0;
        int maxX = MAIN_W - 8;
        List<String> tags = menu.tags;
        for (int i = 0; i < tags.size(); i++) {
            String label = "#" + tags.get(i) + " x";
            int w = Math.min(font.width(label) + 6, maxX - GRID_X);
            if (x + w > maxX && x > GRID_X) {
                x = GRID_X;
                line++;
            }
            int shownLine = line - tagScroll;
            if (shownLine >= 0 && shownLine < 2) {
                int cy = TAG_LIST_Y + shownLine * 11;
                boolean hover = mouseX >= x0 + x && mouseX < x0 + x + w && mouseY >= y0 + cy && mouseY < y0 + cy + 10;
                g.fill(x0 + x, y0 + cy, x0 + x + w, y0 + cy + 10, hover ? 0xFF552433 : 0xFF3A1A24);
                g.fill(x0 + x, y0 + cy + 9, x0 + x + w, y0 + cy + 10, RED);
                g.drawString(font, font.plainSubstrByWidth(label, w - 6), x0 + x + 3, y0 + cy + 1, 0xFFFFC0CC, false);
                tagChips.add(new int[] {x, cy, w, i});
            }
            x += w + 3;
        }
        if (tags.isEmpty()) {
            g.drawString(font, Component.translatable("gui.skyblocks.singularity.no_tags"), x0 + GRID_X, y0 + TAG_LIST_Y + 2, MachineUi.FAINT, false);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        MachineUi.header(g, font, title, null, 0, 0, MAIN_W, ACCENT);
        MachineUi.label(g, font, playerInventoryTitle, 8, inventoryLabelY);
        long total = 0;
        for (long c : menu.counts) {
            total += c;
        }
        Component info = Component.translatable("gui.skyblocks.singularity.info", SingularityMenu.amount(total), menu.items.size());
        g.drawString(font, info, MAIN_W - 8 - font.width(info), inventoryLabelY, ACCENT, false);
        if (menu.crafting) {
            MachineUi.label(g, font, Component.translatable("gui.skyblocks.singularity.crafting"), SingularityMenu.CRAFT_X, 26);
            int y = SingularityMenu.CRAFT_Y + 82;
            for (net.minecraft.util.FormattedCharSequence line : font.split(Component.translatable("gui.skyblocks.singularity.crafting_hint"), imageWidth - MAIN_W - 14)) {
                g.drawString(font, line, SingularityMenu.CRAFT_X, y, MachineUi.FAINT, false);
                y += 10;
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (filterView) {
            int f = filterSlotAt(mouseX, mouseY);
            List<ItemStack> items = filterItems();
            if (f >= 0) {
                int c = f % COLS, r = f / COLS - filterScroll;
                int cx = leftPos + GRID_X + c * CELL + 1, cy = topPos + FILTER_Y + r * CELL + 1;
                g.fill(cx, cy, cx + 16, cy + 16, 0x60FFFFFF);
                if (f < items.size() && menu.getCarried().isEmpty()) {
                    List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(minecraft, items.get(f)));
                    lines.add(Component.translatable("gui.skyblocks.singularity.filter_remove").withStyle(ChatFormatting.GRAY));
                    g.renderComponentTooltip(font, lines, mouseX, mouseY);
                }
            } else {
                for (int[] chip : tagChips) {
                    if (mouseX >= leftPos + chip[0] && mouseX < leftPos + chip[0] + chip[2] && mouseY >= topPos + chip[1] && mouseY < topPos + chip[1] + 11) {
                        g.renderTooltip(font, Component.literal("#" + menu.tags.get(chip[3])), mouseX, mouseY);
                    }
                }
            }
            renderTooltip(g, mouseX, mouseY);
            return;
        }
        int hover = cellAt(mouseX, mouseY);
        if (hover >= 0) {
            int c = hover % COLS, r = hover / COLS - scroll;
            int cx = leftPos + GRID_X + c * CELL + 1, cy = topPos + GRID_Y + r * CELL + 1;
            g.fill(cx, cy, cx + 16, cy + 16, 0x60FFFFFF);
            if (menu.getCarried().isEmpty()) {
                int k = shown.get(hover);
                ItemStack stack = itemAt(k);
                List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(minecraft, stack));
                lines.add(Component.translatable("gui.skyblocks.singularity.stored", String.format(Locale.ROOT, "%,d", countAt(k)))
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                if (menu.destroyed.contains(stack.getItem())) {
                    lines.add(Component.translatable("gui.skyblocks.singularity.destroyed").withStyle(ChatFormatting.RED));
                }
                g.renderComponentTooltip(font, lines, mouseX, mouseY);
            }
        }
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (filterView) {
            int f = filterSlotAt(mx, my);
            if (f >= 0 && (button == 0 || button == 1)) {
                List<ItemStack> items = filterItems();
                ItemStack carried = menu.getCarried();
                if (!carried.isEmpty()) {
                    if (!menu.destroyed.contains(carried.getItem())) {
                        send(SingularityMenu.DESTROY, carried, 0); // (marked: what you hold, a ghost of it - you keep it)
                    }
                } else if (f < items.size()) {
                    if (button == 1) {
                        // its tags, one after another, into the tag box
                        List<net.minecraft.tags.TagKey<net.minecraft.world.item.Item>> itemTags =
                                items.get(f).getItem().builtInRegistryHolder().tags().toList();
                        if (!itemTags.isEmpty()) {
                            tagBox.setValue(itemTags.get(Math.floorMod(tagCycle++, itemTags.size())).location().toString());
                        }
                    } else {
                        send(SingularityMenu.DESTROY, items.get(f), 0); // (unmarked)
                    }
                }
                return true;
            }
            for (int[] chip : tagChips) {
                if (mx >= leftPos + chip[0] && mx < leftPos + chip[0] + chip[2] && my >= topPos + chip[1] && my < topPos + chip[1] + 11) {
                    send(SingularityMenu.DESTROY_TAG, ItemStack.EMPTY, 0, menu.tags.get(chip[3]));
                    return true;
                }
            }
            return super.mouseClicked(mx, my, button);
        }
        int cell = cellAt(mx, my);
        if (cell != -1 && (button == 0 || button == 1)) {
            boolean shift = hasShiftDown();
            ItemStack item = cell >= 0 ? itemAt(shown.get(cell)) : ItemStack.EMPTY;
            if (!menu.getCarried().isEmpty()) {
                send(cell >= 0 && countAt(shown.get(cell)) > 0 ? SingularityMenu.TAKE : SingularityMenu.PUT, item, button);
            } else if (cell >= 0 && countAt(shown.get(cell)) > 0) {
                send(SingularityMenu.TAKE, item, shift ? 2 : button);
            }
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (filterView) {
            if (my < topPos + TAG_Y) {
                filterScroll = Math.max(0, filterScroll - (int) Math.signum(dy));
            } else {
                tagScroll = Math.max(0, Math.min(Math.max(0, menu.tags.size() - 1), tagScroll - (int) Math.signum(dy)));
            }
            return true;
        }
        int max = maxScroll();
        if (max > 0) {
            scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(dy)));
            return true;
        }
        return super.mouseScrolled(mx, my, dx, dy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (filterView && tagBox.isFocused() && key != GLFW.GLFW_KEY_ESCAPE) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                addTag();
            } else {
                tagBox.keyPressed(key, scan, modifiers);
            }
            return true;
        }
        if (!filterView && search.isFocused() && key != GLFW.GLFW_KEY_ESCAPE) {
            search.keyPressed(key, scan, modifiers);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
