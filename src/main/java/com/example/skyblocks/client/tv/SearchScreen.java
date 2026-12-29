package com.example.skyblocks.client.tv;

import com.example.skyblocks.TelevisionPayload;
import com.example.skyblocks.client.ClientAccess;
import com.example.skyblocks.client.MachineUi;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * A Gaming Keyboard's search: type what you're after, and what YouTube (Videos) or YouTube Music (Songs) finds is
 * listed with its picture, who made it and how long it is - click one to play it on the monitor, shift-click to add it
 * to the monitor's queue.
 */
public class SearchScreen extends Screen {
    private static final int W = 360, ROW = 34, LIST_TOP = 62;
    /** How many results show at once, and so how tall it is: as many as fit the window (3 to 6). */
    private int ROWS = 5, H = 262;
    private static final int ACCENT = 0xFFE8457A;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
    private final BlockPos monitor;
    private boolean songs;
    private EditBox box;
    private List<YouTube.Found> found = List.of();
    private String status = "Type what you're looking for, then Enter";
    private int statusColour = MachineUi.DIM;
    private int scroll, searchGen;
    private final Map<String, ResourceLocation> thumbs = new HashMap<>();
    private final Map<String, int[]> thumbSizes = new HashMap<>();
    private final List<DynamicTexture> made = new ArrayList<>();
    private static String lastWords = "";

    /** For something held (a pocket player): what's chosen goes to pick, and its window is back. */
    private java.util.function.Consumer<String> pick;
    private Runnable back;

    public SearchScreen(BlockPos monitor, boolean songs) {
        super(Component.literal("Search"));
        this.monitor = monitor;
        this.songs = songs;
    }

    public SearchScreen(java.util.function.Consumer<String> pick, Runnable back, boolean songs) {
        this(null, songs);
        this.pick = pick;
        this.back = back;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - H) / 2;
    }

    @Override
    protected void init() {
        ROWS = Math.max(3, Math.min(6, (height - 110) / ROW));
        H = LIST_TOP + 4 + ROWS * ROW + 22;
        int x = left(), y = top();
        box = new EditBox(font, x + 10, y + 26, W - 86, 18, Component.literal("search"));
        box.setMaxLength(200);
        box.setValue(lastWords);
        addRenderableWidget(box);
        setInitialFocus(box);
        addRenderableWidget(MachineUi.button(x + W - 70, y + 26, 60, 18, Component.literal("Search"), b -> search(), () -> ACCENT));
        addRenderableWidget(MachineUi.button(x + 10, y + 46, 70, 13, Component.literal("Videos"), b -> tab(false), () -> songs ? 0xFF34405A : ACCENT));
        addRenderableWidget(MachineUi.button(x + 84, y + 46, 70, 13, Component.literal("Songs"), b -> tab(true), () -> songs ? ACCENT : 0xFF34405A));
        addRenderableWidget(MachineUi.button(x + W - 90, y + 46, 80, 13, Component.literal("Player window"), b -> {
            if (monitor == null) back.run();
            else ClientAccess.openTelevision(monitor);
        }, () -> 0xFF4FB3FF));
    }

    private void tab(boolean toSongs) {
        if (songs == toSongs) return;
        songs = toSongs;
        rebuildWidgets();
        if (!box.getValue().isBlank()) search();
    }

    private void search() {
        String words = box.getValue().trim();
        if (words.isEmpty()) return;
        lastWords = words;
        int gen = ++searchGen;
        boolean s = songs;
        status = "Searching " + (s ? "YouTube Music" : "YouTube") + "...";
        statusColour = MachineUi.WARN;
        found = List.of();
        scroll = 0;
        CompletableFuture.supplyAsync(() -> {
            try {
                return YouTube.search(words, s);
            } catch (Exception e) {
                throw new RuntimeException(e.getMessage() == null ? e.toString() : e.getMessage());
            }
        }).whenComplete((list, err) -> Minecraft.getInstance().execute(() -> {
            if (gen != searchGen) return;
            if (err != null) {
                status = "Couldn't search: " + (err.getCause() != null ? err.getCause().getMessage() : err.getMessage());
                statusColour = MachineUi.BAD;
                return;
            }
            found = list;
            status = list.isEmpty() ? "Nothing found" : list.size() + " found - click to play, shift-click to add to the queue";
            statusColour = list.isEmpty() ? MachineUi.WARN : MachineUi.DIM;
            for (YouTube.Found f : list) thumb(f);
        }));
    }

    /** Its picture, fetched and made a texture (small). */
    private void thumb(YouTube.Found f) {
        if (f.thumb().isEmpty() || thumbs.containsKey(f.id())) return;
        thumbs.put(f.id(), null);
        CompletableFuture.runAsync(() -> {
            try {
                HttpResponse<byte[]> res = HTTP.send(HttpRequest.newBuilder(URI.create(f.thumb())).timeout(Duration.ofSeconds(10)).GET().build(),
                        HttpResponse.BodyHandlers.ofByteArray());
                BufferedImage img = javax.imageio.ImageIO.read(new ByteArrayInputStream(res.body()));
                if (img == null) return;
                int w = Math.min(160, img.getWidth()), h = Math.max(1, img.getHeight() * w / img.getWidth());
                NativeImage out = new NativeImage(w, h, false);
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        int argb = img.getRGB(x * img.getWidth() / w, y * img.getHeight() / h);
                        out.setPixelRGBA(x, y, 0xFF000000 | (argb & 255) << 16 | (argb >> 8 & 255) << 8 | (argb >> 16 & 255));
                    }
                }
                Minecraft.getInstance().execute(() -> {
                    if (minecraft == null || minecraft.screen != this) {
                        out.close();
                        return;
                    }
                    DynamicTexture tex = new DynamicTexture(out);
                    made.add(tex);
                    thumbs.put(f.id(), Minecraft.getInstance().getTextureManager().register("skyblocks_search", tex));
                    thumbSizes.put(f.id(), new int[] {w, h});
                });
            } catch (Exception ignored) {
                // (no picture)
            }
        });
    }

    @Override
    public void removed() {
        for (DynamicTexture t : made) t.close();
        made.clear();
    }

    /** (Opened from a Gaming Keyboard: where it is - each key pressed lights up on it for everyone near. Null otherwise.) */
    public BlockPos keyboard;
    private long lastKeyNs;

    /** The keyboard's key (row * 14 + column; row 0 the spacebar's, column 0 at the left) for a key on yours, or -1. */
    private static int keyOnBoard(int key) {
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9) return 4 * 14 + 1 + (key - GLFW.GLFW_KEY_1);
        if (key >= GLFW.GLFW_KEY_A && key <= GLFW.GLFW_KEY_Z) {
            String r3 = "QWERTYUIOP", r2 = "ASDFGHJKL", r1 = "ZXCVBNM";
            char c = (char) key;
            if (r3.indexOf(c) >= 0) return 3 * 14 + 1 + r3.indexOf(c);
            if (r2.indexOf(c) >= 0) return 2 * 14 + 1 + r2.indexOf(c);
            return 1 * 14 + 1 + r1.indexOf(c);
        }
        return switch (key) {
            case GLFW.GLFW_KEY_GRAVE_ACCENT -> 4 * 14;
            case GLFW.GLFW_KEY_0 -> 4 * 14 + 10;
            case GLFW.GLFW_KEY_MINUS -> 4 * 14 + 11;
            case GLFW.GLFW_KEY_EQUAL -> 4 * 14 + 12;
            case GLFW.GLFW_KEY_BACKSPACE -> 4 * 14 + 13;
            case GLFW.GLFW_KEY_TAB -> 3 * 14;
            case GLFW.GLFW_KEY_LEFT_BRACKET -> 3 * 14 + 11;
            case GLFW.GLFW_KEY_RIGHT_BRACKET -> 3 * 14 + 12;
            case GLFW.GLFW_KEY_BACKSLASH -> 3 * 14 + 13;
            case GLFW.GLFW_KEY_CAPS_LOCK -> 2 * 14;
            case GLFW.GLFW_KEY_SEMICOLON -> 2 * 14 + 10;
            case GLFW.GLFW_KEY_APOSTROPHE -> 2 * 14 + 11;
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> 2 * 14 + 13;
            case GLFW.GLFW_KEY_LEFT_SHIFT -> 14;
            case GLFW.GLFW_KEY_COMMA -> 14 + 8;
            case GLFW.GLFW_KEY_PERIOD -> 14 + 9;
            case GLFW.GLFW_KEY_SLASH -> 14 + 10;
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> 14 + 12;
            case GLFW.GLFW_KEY_LEFT_CONTROL -> 0;
            case GLFW.GLFW_KEY_LEFT_SUPER -> 1;
            case GLFW.GLFW_KEY_LEFT_ALT -> 2;
            case GLFW.GLFW_KEY_SPACE -> 4;
            case GLFW.GLFW_KEY_RIGHT_ALT -> 10;
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> 13;
            default -> -1;
        };
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        int k = keyboard == null ? -1 : keyOnBoard(key);
        long now = System.nanoTime();
        if (k >= 0 && now - lastKeyNs > 30_000_000L) { // (at most one a frame or two: the server's not flooded)
            lastKeyNs = now;
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.example.skyblocks.KeyPressPayload(keyboard, k));
        }
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && box.isFocused()) {
            search();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll = Math.max(0, Math.min(Math.max(0, found.size() - ROWS), scroll - (int) Math.signum(dy)));
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = left() + 10, y = top() + LIST_TOP + 4;
        if (button == 0 && mx >= x && mx < x + W - 20 && my >= y && my < y + ROWS * ROW) {
            int i = scroll + (int) ((my - y) / ROW);
            if (i < found.size()) {
                YouTube.Found f = found.get(i);
                String url = (songs ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=") + f.id();
                boolean queue = hasShiftDown() && monitor != null;
                if (monitor == null) {
                    pick.accept(url);
                    back.run();
                    return true;
                }
                PacketDistributor.sendToServer(new TelevisionPayload(monitor, queue ? TelevisionPayload.QUEUE_ADD : TelevisionPayload.CHOOSE, url, 0));
                if (queue) {
                    status = "Added to the queue: " + f.title();
                    statusColour = MachineUi.GOOD;
                } else {
                    onClose();
                }
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        int x = left(), y = top();
        MachineUi.panel(g, x, y, W, H, ACCENT);
        MachineUi.header(g, font, Component.literal("Search"), Component.literal(songs ? "Songs" : "Videos"), x, y, W, ACCENT);
        int ly = y + LIST_TOP + 4;
        g.fill(x + 10, ly - 2, x + W - 10, ly + ROWS * ROW + 2, 0xFF0B0F17);
        for (int r = 0; r < ROWS; r++) {
            int i = scroll + r;
            if (i >= found.size()) break;
            YouTube.Found f = found.get(i);
            int ry = ly + r * ROW;
            boolean over = mx >= x + 10 && mx < x + W - 10 && my >= ry && my < ry + ROW;
            if (over) g.fill(x + 10, ry, x + W - 10, ry + ROW, 0xFF1A2130);
            // its picture: 16:9 for a video, square for a song
            int tw = songs ? 30 : 52, th = 30, tx = x + 14, ty = ry + 2;
            g.fill(tx, ty, tx + tw, ty + th, 0xFF1A2130);
            ResourceLocation t = thumbs.get(f.id());
            int[] size = thumbSizes.get(f.id());
            if (t != null && size != null) {
                // (fill its box: cropped to it, keeping its shape)
                float sa = size[0] / (float) size[1], ba = tw / (float) th;
                float u0 = 0, v0 = 0, u1 = size[0], v1 = size[1];
                if (sa > ba) { float cw = size[1] * ba; u0 = (size[0] - cw) / 2; u1 = u0 + cw; } else { float ch = size[0] / ba; v0 = (size[1] - ch) / 2; v1 = v0 + ch; }
                g.blit(t, tx, ty, tw, th, u0, v0, (int) (u1 - u0), (int) (v1 - v0), size[0], size[1]);
            }
            int tx2 = tx + tw + 8, room = x + W - 14 - tx2 - 40;
            g.drawString(font, MachineUi.fit(font, f.title(), room), tx2, ry + 6, over ? 0xFFFFFFFF : MachineUi.TEXT, false);
            g.drawString(font, MachineUi.fit(font, f.by(), room), tx2, ry + 18, MachineUi.DIM, false);
            g.drawString(font, f.length(), x + W - 16 - font.width(f.length()), ry + 6, MachineUi.SOFT, false);
        }
        if (found.size() > ROWS) { // (its scroll bar)
            int bh = ROWS * ROW, kh = Math.max(12, bh * ROWS / found.size()), ky = ly + (bh - kh) * scroll / Math.max(1, found.size() - ROWS);
            g.fill(x + W - 13, ly, x + W - 11, ly + bh, 0xFF1A2130);
            g.fill(x + W - 13, ky, x + W - 11, ky + kh, ACCENT);
        }
        g.drawString(font, MachineUi.fit(font, status, W - 20), x + 10, y + H - 14, statusColour, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
