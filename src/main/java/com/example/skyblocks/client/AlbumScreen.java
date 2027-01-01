package com.example.skyblocks.client;

import com.example.skyblocks.AlbumItem;
import com.example.skyblocks.AlbumPayloads;
import com.example.skyblocks.ModComponents;
import com.example.skyblocks.PhotoItem;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.PageButton;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * A photo album, open (AlbumItem): a two-page spread of four photos at a time, with their captions; hover one for who took
 * it, when and where; click it to see it big - and, your own album, to caption it or take it out. On a lectern: to look
 * through (and take the album, if you may).
 */
public class AlbumScreen extends Screen {
    private static final int W = 300, H = 198, PER_PAGE = 2, PER_SPREAD = PER_PAGE * 2;
    private static final int LEATHER = 0xFF5B2F20, LEATHER_DARK = 0xFF3C1D13, STITCH = 0xFF9C7A45, PAGE = 0xFFF4ECDA, INK = 0xFF4A3B2C;

    @Nullable
    private final InteractionHand hand;
    @Nullable
    private final BlockPos lectern;
    @Nullable
    private final ModComponents.Album onLectern;
    private int spread;
    @Nullable
    private PageButton prev, next;
    /** The photo seen big (-1: the spread). */
    private int big = -1;
    @Nullable
    private EditBox caption;
    private String captionWas = "";

    public AlbumScreen(@Nullable InteractionHand hand, @Nullable BlockPos lectern, @Nullable ModComponents.Album onLectern) {
        super(Component.translatable("item.skyblocks.photo_album"));
        this.hand = hand;
        this.lectern = lectern;
        this.onLectern = onLectern;
    }

    private boolean own() {
        return hand != null;
    }

    private List<ItemStack> photos() {
        if (hand != null) {
            ItemStack album = minecraft == null || minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getItemInHand(hand);
            return AlbumItem.album(album).photos();
        }
        return onLectern == null ? List.of() : onLectern.photos();
    }

    private int spreads() {
        return Math.max(1, (photos().size() + PER_SPREAD - 1) / PER_SPREAD);
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return Math.max(10, (height - H) / 2 - 12);
    }

    @Override
    protected void init() {
        saveCaption();
        caption = null;
        prev = next = null;
        int x = left(), y = top();
        if (big < 0) {
            prev = addRenderableWidget(new PageButton(x + 12, y + H - 18, false, b -> turn(-1), true));
            next = addRenderableWidget(new PageButton(x + W - 35, y + H - 18, true, b -> turn(1), true));
            pageButtons();
            if (!own()) {
                addRenderableWidget(Button.builder(Component.translatable("screen.skyblocks.album.take_album"), b -> {
                    PacketDistributor.sendToServer(new AlbumPayloads.TakeFromLectern(lectern));
                    onClose();
                }).bounds(width / 2 - 102, y + H + 12, 100, 20).build()).active = minecraft.player != null && minecraft.player.mayBuild();
                addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(width / 2 + 2, y + H + 12, 100, 20).build());
            } else {
                addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(width / 2 - 50, y + H + 12, 100, 20).build());
            }
            return;
        }
        // one photo, big
        int[] r = bigRect();
        int by = r[1] + r[3] + 10;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> step(-1)).bounds(r[0] - 28, r[1] + r[3] / 2 - 10, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> step(1)).bounds(r[0] + r[2] + 8, r[1] + r[3] / 2 - 10, 20, 20).build());
        if (own()) {
            caption = new EditBox(font, width / 2 - 100, by, 200, 18, Component.translatable("screen.skyblocks.album.caption"));
            caption.setMaxLength(PhotoItem.MAX_CAPTION);
            captionWas = big < photos().size() ? PhotoItem.caption(photos().get(big)) : "";
            caption.setValue(captionWas);
            caption.setHint(Component.translatable("screen.skyblocks.album.caption").withStyle(ChatFormatting.DARK_GRAY));
            addRenderableWidget(caption);
            addRenderableWidget(Button.builder(Component.translatable("screen.skyblocks.album.take_out"), b -> {
                caption = null; // (it goes as it is)
                PacketDistributor.sendToServer(new AlbumPayloads.Edit(hand == InteractionHand.OFF_HAND ? 1 : 0, AlbumPayloads.TAKE_OUT, big, ""));
                big = -1;
                rebuildWidgets();
            }).bounds(width / 2 - 102, by + 24, 100, 20).build());
            addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> back()).bounds(width / 2 + 2, by + 24, 100, 20).build());
        } else {
            addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> back()).bounds(width / 2 - 50, by + 16, 100, 20).build());
        }
    }

    /** The big photo's place: x, y, w, h. */
    private int[] bigRect() {
        int maxW = Math.min(width - 90, 480), maxH = height - (own() ? 110 : 80);
        int w = Math.min(maxW, maxH * 4 / 3), h = w * 3 / 4;
        return new int[] {(width - w) / 2, Math.max(22, (height - h - (own() ? 60 : 50)) / 2), w, h};
    }

    private void turn(int by) {
        int to = Math.max(0, Math.min(spreads() - 1, spread + by));
        if (to != spread) {
            spread = to;
            pageButtons();
            if (minecraft != null && minecraft.player != null) {
                minecraft.player.playSound(SoundEvents.BOOK_PAGE_TURN, 1.0F, 1.0F);
            }
        }
    }

    private void step(int by) {
        int n = photos().size();
        if (n == 0) {
            back();
            return;
        }
        saveCaption();
        big = Math.floorMod(big + by, n);
        spread = big / PER_SPREAD;
        rebuildWidgets();
    }

    private void back() {
        saveCaption();
        caption = null;
        big = -1;
        rebuildWidgets();
    }

    /** The caption typed, sent if it's changed. */
    private void saveCaption() {
        if (caption != null && own() && big >= 0 && big < photos().size() && !caption.getValue().strip().equals(captionWas.strip())) {
            PacketDistributor.sendToServer(new AlbumPayloads.Edit(hand == InteractionHand.OFF_HAND ? 1 : 0, AlbumPayloads.CAPTION, big, caption.getValue()));
            captionWas = caption.getValue();
        }
    }

    @Override
    public void tick() {
        if (own() && (minecraft.player == null || !(minecraft.player.getItemInHand(hand).getItem() instanceof AlbumItem))) {
            onClose();
            return;
        }
        if (big >= photos().size()) {
            back();
        }
        spread = Math.min(spread, spreads() - 1);
        pageButtons();
    }

    private void pageButtons() {
        if (prev != null && next != null) {
            prev.visible = big < 0 && spread > 0;
            next.visible = big < 0 && spread < spreads() - 1;
        }
    }

    @Override
    public void onClose() {
        saveCaption();
        super.onClose();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (caption != null && caption.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                saveCaption();
                caption.setFocused(false);
                return true;
            }
            return caption.keyPressed(key, scan, mods) || caption.canConsumeInput() || super.keyPressed(key, scan, mods);
        }
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_PAGE_UP) {
            if (big >= 0) {
                step(-1);
            } else {
                turn(-1);
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_PAGE_DOWN) {
            if (big >= 0) {
                step(1);
            } else {
                turn(1);
            }
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) {
            if (big >= 0) {
                step(scrollY > 0 ? -1 : 1);
            } else {
                turn(scrollY > 0 ? -1 : 1);
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (big < 0 && button == 0) {
            int i = photoAt(mouseX, mouseY);
            if (i >= 0) {
                big = i;
                rebuildWidgets();
                if (minecraft.player != null) {
                    minecraft.player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.6F, 1.4F);
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Photo slot {@code k} of the spread (0-3): x, y, w, h of the picture (its caption under it). */
    private int[] slot(int k) {
        int page = k / PER_PAGE, row = k % PER_PAGE;
        int pageX = left() + (page == 0 ? 0 : W / 2 + 2), pageW = W / 2 - 2;
        int w = 88, h = 66;
        int x = pageX + (pageW - w) / 2 + (page == 0 ? 2 : -2), y = top() + 11 + row * 88;
        return new int[] {x, y, w, h};
    }

    private int photoAt(double mx, double my) {
        List<ItemStack> photos = photos();
        for (int k = 0; k < PER_SPREAD; k++) {
            int i = spread * PER_SPREAD + k;
            if (i >= photos.size()) {
                break;
            }
            int[] r = slot(k);
            if (mx >= r[0] - 3 && mx < r[0] + r[2] + 3 && my >= r[1] - 3 && my < r[1] + r[3] + 3) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        List<ItemStack> photos = photos();
        if (big >= 0 && big < photos.size()) {
            int[] r = bigRect();
            photo(g, photos.get(big), r[0], r[1], r[2], r[3], 5);
            Component counter = Component.literal((big + 1) + " / " + photos.size());
            g.drawCenteredString(font, counter, width / 2, r[1] - 18, 0xFFD8D0C0);
            if (!own()) {
                String cap = PhotoItem.caption(photos.get(big));
                if (!cap.isEmpty()) {
                    g.drawCenteredString(font, cap, width / 2, r[1] + r[3] + 10, 0xFFFFFFFF);
                }
            }
            if (mouseX >= r[0] && mouseX < r[0] + r[2] && mouseY >= r[1] && mouseY < r[1] + r[3]) {
                g.renderComponentTooltip(font, details(photos.get(big)), mouseX, mouseY);
            }
            return;
        }
        int x = left(), y = top();
        for (int k = 0; k < PER_SPREAD; k++) {
            int i = spread * PER_SPREAD + k;
            if (i >= photos.size()) {
                break;
            }
            int[] r = slot(k);
            photo(g, photos.get(i), r[0], r[1], r[2], r[3], 3); // (with its paper corners, round it as it fits)
            String cap = PhotoItem.caption(photos.get(i));
            Component line = cap.isEmpty() ? dayLine(photos.get(i)) : Component.literal(cap);
            int room = W / 2 - 18;
            String text = font.width(line) <= room ? line.getString() : font.plainSubstrByWidth(line.getString(), room - font.width("...")) + "...";
            g.drawString(font, text, r[0] + r[2] / 2 - font.width(text) / 2, r[1] + r[3] + 5, cap.isEmpty() ? 0xFF9A8A74 : INK, false);
        }
        if (photos.isEmpty()) {
            Component empty = Component.translatable(own() ? "screen.skyblocks.album.empty" : "screen.skyblocks.album.empty_lectern");
            int pageW = W / 2 - 2;
            List<net.minecraft.util.FormattedCharSequence> lines = font.split(empty, pageW - 24);
            for (int i = 0; i < lines.size(); i++) {
                g.drawString(font, lines.get(i), x + 12, y + 30 + i * 10, 0xFF8A7A64, false);
            }
        }
        // page numbers
        g.drawString(font, String.valueOf(spread * 2 + 1), x + W / 4 - font.width(String.valueOf(spread * 2 + 1)) / 2, y + H - 11, 0xFFA89880, false);
        g.drawString(font, String.valueOf(spread * 2 + 2), x + W * 3 / 4 - font.width(String.valueOf(spread * 2 + 2)) / 2, y + H - 11, 0xFFA89880, false);
        int i = photoAt(mouseX, mouseY);
        if (i >= 0) {
            g.renderComponentTooltip(font, details(photos.get(i)), mouseX, mouseY);
        }
    }

    private static Component dayLine(ItemStack photo) {
        ModComponents.Photo p = photo.get(ModComponents.PHOTO.get());
        return p == null ? Component.empty() : Component.translatable("screen.skyblocks.album.day", p.day());
    }

    private List<Component> details(ItemStack photo) {
        List<Component> lines = new ArrayList<>();
        String cap = PhotoItem.caption(photo);
        lines.add(cap.isEmpty() ? Component.translatable("screen.skyblocks.album.untitled").withStyle(ChatFormatting.ITALIC)
                : Component.literal(cap).withStyle(ChatFormatting.WHITE));
        ModComponents.Photo p = photo.get(ModComponents.PHOTO.get());
        if (p != null) {
            PhotoItem.details(p, lines);
        }
        if (big < 0) {
            lines.add(Component.translatable(own() ? "screen.skyblocks.album.click" : "screen.skyblocks.album.click_view").withStyle(ChatFormatting.DARK_GRAY));
        }
        return lines;
    }

    /** A photo with its white border (a soft shadow under it); grey while its picture's still coming. */
    private static void photo(GuiGraphics g, ItemStack photo, int x, int y, int w, int h, int border) {
        ModComponents.Photo p = photo.get(ModComponents.PHOTO.get());
        ResourceLocation tex = p == null ? null : PhotoCache.get(p.id());
        // (in its shape, in the middle of its place on the page; still developing, if it's only just printed)
        float[] r = PhotoLook.fit(x, y, x + w, y + h, PhotoLook.aspect(p), false);
        int fx0 = Math.round(r[0]), fy0 = Math.round(r[1]), fx1 = Math.round(r[2]), fy1 = Math.round(r[3]);
        g.fill(fx0 - border + 2, fy0 - border + 2, fx1 + border + 2, fy1 + border + 2, 0x40000000);
        g.fill(fx0 - border, fy0 - border, fx1 + border, fy1 + border, 0xFFFBF8F0);
        if (tex == null) {
            g.fill(fx0, fy0, fx1, fy1, 0xFF8C9AAE);
        } else {
            g.blit(tex, fx0, fy0, fx1 - fx0, fy1 - fy0, 0.0F, 0.0F, 1, 1, 1, 1);
            int veil = PhotoLook.veil(PhotoLook.developed(p, 0.0F));
            if (veil != 0) g.fill(fx0, fy0, fx1, fy1, veil);
        }
        if (border == 3) {
            corners(g, fx0 - 3, fy0 - 3, fx1 - fx0 + 6, fy1 - fy0 + 6);
        }
    }

    /** Little dark paper corners holding the photo on the page. */
    private static void corners(GuiGraphics g, int x, int y, int w, int h) {
        int c = 0xFF2E2A26, s = 7;
        for (int i = 0; i < s; i++) {
            g.fill(x, y + i, x + s - i, y + i + 1, c);
            g.fill(x + w - s + i, y + i, x + w, y + i + 1, c);
            g.fill(x, y + h - 1 - i, x + s - i, y + h - i, c);
            g.fill(x + w - s + i, y + h - 1 - i, x + w, y + h - i, c);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        if (big >= 0) {
            g.fill(0, 0, width, height, 0xA0000000);
            return;
        }
        int x = left(), y = top();
        // the cover, its stitching, the pages and the spine between them
        g.fill(x - 8, y - 7, x + W + 8, y + H + 7, LEATHER_DARK);
        g.fill(x - 7, y - 6, x + W + 7, y + H + 6, LEATHER);
        for (int i = x - 4; i < x + W + 4; i += 6) {
            g.fill(i, y - 4, i + 3, y - 3, STITCH);
            g.fill(i, y + H + 3, i + 3, y + H + 4, STITCH);
        }
        for (int j = y - 1; j < y + H + 1; j += 6) {
            g.fill(x - 5, j, x - 4, j + 3, STITCH);
            g.fill(x + W + 4, j, x + W + 5, j + 3, STITCH);
        }
        g.fill(x, y, x + W / 2 - 1, y + H, PAGE);
        g.fill(x + W / 2 + 1, y, x + W, y + H, PAGE);
        // (the pages' edges stacked under them)
        g.fill(x + 1, y + H, x + W / 2 - 1, y + H + 2, 0xFFDCD2BC);
        g.fill(x + W / 2 + 1, y + H, x + W - 1, y + H + 2, 0xFFDCD2BC);
        for (int i = 0; i < 10; i++) {
            int a = (0x38 * (10 - i) / 10) << 24;
            g.fill(x + W / 2 - 2 - i, y, x + W / 2 - 1 - i, y + H, a);
            g.fill(x + W / 2 + 1 + i, y, x + W / 2 + 2 + i, y + H, a);
        }
        g.fill(x + W / 2 - 1, y - 2, x + W / 2 + 1, y + H + 2, LEATHER_DARK);
    }

    /** (The render test: photo i seen big.) */
    void testBig(int i) {
        if (i < photos().size()) {
            big = i;
            spread = i / PER_SPREAD;
            rebuildWidgets();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
