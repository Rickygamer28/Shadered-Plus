package com.example.skyblocks.client.tv;

import com.example.skyblocks.BurnPayload;
import com.example.skyblocks.ModComponents;
import com.example.skyblocks.client.MachineUi;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Burning a record at a Gaming PC: paste a link (a song, album or playlist - YouTube, YouTube Music or Spotify), or
 * type words and find songs, pick one - then Burn. A few seconds (the PC working hard: its fans spin up), and the blank
 * record in your hand is that record.
 */
public class BurnScreen extends Screen {
    private static final int W = 340, ROW = 26, ACCENT = 0xFFFF9F3A;
    /** PCs burning right now, until when (their fans spin up: GamingGearRenderer). */
    public static final Map<BlockPos, Long> BURNING = new ConcurrentHashMap<>();
    private final BlockPos pc;
    private final InteractionHand hand;
    private EditBox box;
    private List<YouTube.Found> found = List.of();
    private int picked = -1, rows = 4, h = 220;
    private String status = "Paste a link, or type words and Find";
    private int statusColour = MachineUi.DIM;
    private long burnStart;
    private ModComponents.Burned ready;
    private boolean burning, done;

    public BurnScreen(BlockPos pc, InteractionHand hand) {
        super(Component.literal("Burn a record"));
        this.pc = pc;
        this.hand = hand;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - h) / 2;
    }

    @Override
    protected void init() {
        rows = Math.max(3, Math.min(5, (height - 140) / ROW));
        h = 96 + rows * ROW + 28;
        int x = left(), y = top();
        box = new EditBox(font, x + 10, y + 26, W - 20, 18, Component.literal("link or words"));
        box.setMaxLength(1000);
        addRenderableWidget(box);
        setInitialFocus(box);
        addRenderableWidget(MachineUi.button(x + 10, y + 48, 100, 16, Component.literal("Find songs"), b -> find(), () -> 0xFFE8457A));
        addRenderableWidget(MachineUi.button(x + W - 110, y + h - 26, 100, 18, Component.literal("Burn"), b -> burn(), () -> ACCENT));
    }

    private void find() {
        String words = box.getValue().trim();
        if (words.isEmpty() || burning) return;
        if (Burner.looksLikeLink(words)) {
            status = "That's a link - press Burn";
            statusColour = MachineUi.WARN;
            return;
        }
        status = "Finding...";
        statusColour = MachineUi.WARN;
        picked = -1;
        CompletableFuture.supplyAsync(() -> {
            try {
                return YouTube.search(words, true);
            } catch (Exception e) {
                throw new RuntimeException(e.getMessage());
            }
        }).whenComplete((list, err) -> Minecraft.getInstance().execute(() -> {
            if (err != null) {
                status = "Couldn't search: " + (err.getCause() != null ? err.getCause().getMessage() : err.getMessage());
                statusColour = MachineUi.BAD;
                return;
            }
            found = list;
            picked = list.isEmpty() ? -1 : 0;
            status = list.isEmpty() ? "Nothing found" : "Pick one, then Burn";
            statusColour = MachineUi.DIM;
        }));
    }

    private void burn() {
        if (burning) return;
        String text = box.getValue().trim();
        YouTube.Found f = picked >= 0 && picked < found.size() ? found.get(picked) : null;
        if (f == null && !Burner.looksLikeLink(text)) {
            status = "Paste a link, or find a song and pick it";
            statusColour = MachineUi.WARN;
            return;
        }
        burning = true;
        burnStart = System.currentTimeMillis();
        BURNING.put(pc, burnStart + 60000);
        status = "Burning...";
        statusColour = ACCENT;
        boolean link = f == null;
        CompletableFuture.supplyAsync(() -> {
            try {
                return link ? Burner.of(text) : Burner.of(f, true);
            } catch (Exception e) {
                throw new RuntimeException(e.getMessage());
            }
        }).whenComplete((rec, err) -> Minecraft.getInstance().execute(() -> {
            if (err != null) {
                burning = false;
                BURNING.remove(pc);
                status = "Couldn't burn it: " + (err.getCause() != null ? err.getCause().getMessage() : err.getMessage());
                statusColour = MachineUi.BAD;
                return;
            }
            ready = rec;
        }));
    }

    @Override
    public void tick() {
        // (at least three seconds of burning, however fast the link was read)
        if (burning && ready != null && !done && System.currentTimeMillis() - burnStart > 3000) {
            done = true;
            PacketDistributor.sendToServer(new BurnPayload(pc, hand == InteractionHand.OFF_HAND, ready));
            BURNING.put(pc, System.currentTimeMillis() + 1200);
            status = "Burned: " + ready.title();
            statusColour = MachineUi.GOOD;
        }
        if (done && System.currentTimeMillis() - burnStart > 4500) {
            onClose();
        }
    }

    @Override
    public void removed() {
        if (!done) BURNING.remove(pc);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && box.isFocused()) {
            if (Burner.looksLikeLink(box.getValue().trim())) burn();
            else find();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = left() + 10, y = top() + 72;
        if (!burning && button == 0 && mx >= x && mx < x + W - 20 && my >= y && my < y + rows * ROW) {
            int i = (int) ((my - y) / ROW);
            if (i < found.size()) {
                picked = i;
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        int x = left(), y = top();
        MachineUi.panel(g, x, y, W, h, ACCENT);
        MachineUi.header(g, font, Component.literal("Burn a record"), Component.literal("Gaming PC"), x, y, W, ACCENT);
        int ly = y + 72;
        g.fill(x + 10, ly - 2, x + W - 10, ly + rows * ROW + 2, 0xFF0B0F17);
        for (int r = 0; r < rows && r < found.size(); r++) {
            YouTube.Found f = found.get(r);
            int ry = ly + r * ROW;
            boolean sel = r == picked, over = mx >= x + 10 && mx < x + W - 10 && my >= ry && my < ry + ROW;
            if (sel) g.fill(x + 10, ry, x + W - 10, ry + ROW, 0xFF2A2230);
            else if (over) g.fill(x + 10, ry, x + W - 10, ry + ROW, 0xFF1A2130);
            if (sel) g.fill(x + 10, ry, x + 12, ry + ROW, ACCENT);
            g.drawString(font, MachineUi.fit(font, f.title(), W - 80), x + 16, ry + 4, sel ? 0xFFFFFFFF : MachineUi.TEXT, false);
            g.drawString(font, MachineUi.fit(font, f.by(), W - 80), x + 16, ry + 14, MachineUi.DIM, false);
            g.drawString(font, f.length(), x + W - 14 - font.width(f.length()), ry + 4, MachineUi.SOFT, false);
        }
        if (burning) {
            // (its progress: a bar filling over three seconds, a record turning beside it)
            float t = Math.min(1, (System.currentTimeMillis() - burnStart) / 3000.0F);
            if (ready == null) t = Math.min(t, 0.9F);
            int bx = x + 10, by = y + h - 44, bw = W - 20;
            g.fill(bx, by, bx + bw, by + 8, 0xFF1A2130);
            g.fill(bx, by, bx + (int) (bw * t), by + 8, ACCENT);
        }
        g.drawString(font, MachineUi.fit(font, status, W - 130), x + 10, y + h - 21, statusColour, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
