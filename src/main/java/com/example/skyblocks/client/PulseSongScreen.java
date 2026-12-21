package com.example.skyblocks.client;

import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Pulse Rider's "new song": a link pasted in (YouTube, YouTube Music, Spotify, a playlist, a link to a sound file) or a
 * sound file on this computer picked - then back to the cabinet, which reads it and builds its track.
 */
public class PulseSongScreen extends Screen {
    private static final int W = 300, H = 132, ACCENT = 0xFFFF4FD8;
    private final Screen parent;
    private final Consumer<String> chosen;
    private EditBox box;
    private volatile String picked;
    private volatile boolean picking;

    public PulseSongScreen(Screen parent, Consumer<String> chosen) {
        super(Component.literal("Pulse Rider - new song"));
        this.parent = parent;
        this.chosen = chosen;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return Math.max(0, (height - H) / 2);
    }

    @Override
    protected void init() {
        int x = left(), y = top();
        String was = box == null ? "" : box.getValue();
        box = new EditBox(font, x + 10, y + 46, W - 20, 18, Component.literal("Link or file"));
        box.setMaxLength(2000);
        box.setValue(was);
        box.setHint(Component.literal("Paste a link, or a file's path").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        addRenderableWidget(box);
        setInitialFocus(box);
        int bw = (W - 28) / 3;
        addRenderableWidget(MachineUi.button(x + 10, y + H - 30, bw, 18, Component.literal("Ride it"), b -> go(), () -> ACCENT));
        addRenderableWidget(MachineUi.button(x + 14 + bw, y + H - 30, bw, 18, Component.literal("Pick a file..."), b -> browse(), () -> 0xFF7FD8E8));
        addRenderableWidget(MachineUi.button(x + 18 + 2 * bw, y + H - 30, bw, 18, Component.literal("Back"), b -> onClose(), () -> 0xFF34405A));
    }

    private void go() {
        String s = box.getValue().trim();
        if (s.isEmpty()) return;
        minecraft.setScreen(parent);
        chosen.accept(s);
    }

    /** The computer's own file picker (on a thread of its own: it waits for you). */
    private void browse() {
        if (picking) return;
        picking = true;
        Thread t = new Thread(() -> {
            try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
                var filters = stack.mallocPointer(8);
                for (String f : new String[] {"*.mp3", "*.ogg", "*.wav", "*.flac", "*.m4a", "*.opus", "*.aac", "*.webm"}) filters.put(stack.UTF8(f));
                filters.flip();
                String r = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog("Pick a song to ride", "", filters, "Music files", false);
                if (r != null) picked = r;
            } catch (Throwable e) {
                com.example.skyblocks.SkyBlocksMod.LOGGER.warn("Pulse Rider: no file picker ({})", e.toString());
            }
            picking = false;
        }, "Shadered+ Pulse Rider file picker");
        t.setDaemon(true);
        t.start();
    }

    @Override
    public void tick() {
        String p = picked;
        if (p != null) {
            picked = null;
            box.setValue(p);
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            go();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        int x = left(), y = top();
        MachineUi.panel(g, x, y, W, H, ACCENT);
        MachineUi.header(g, font, title, Component.literal(picking ? "Picking a file..." : ""), x, y, W, MachineUi.DIM);
        g.drawString(font, "A song from YouTube, YouTube Music, Spotify or a playlist,", x + 10, y + 24, MachineUi.SOFT, false);
        g.drawString(font, "a link to a sound file, or a file on this computer:", x + 10, y + 34, MachineUi.SOFT, false);
        g.drawString(font, MachineUi.fit(font, "Its track is built from the music itself.", W - 20), x + 10, y + 70, MachineUi.DIM, false);
        g.drawString(font, MachineUi.fit(font, "Songs up to ten minutes; the first time takes a moment.", W - 20), x + 10, y + 81, MachineUi.FAINT, false);
    }
}
