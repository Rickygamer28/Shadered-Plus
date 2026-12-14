package com.example.skyblocks.client;

import com.example.skyblocks.NowPlayingPayload;
import com.example.skyblocks.PartyPayload;
import com.example.skyblocks.client.tv.Pockets;
import com.example.skyblocks.client.tv.TvPlayers;
import com.example.skyblocks.client.tv.VideoPlayer;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import com.example.skyblocks.compat.PacketDistributor;

/**
 * Pocket player parties: who near you is playing what - join one and your pocket player plays what theirs does, in
 * step, for as long as you're in it (till you leave, or choose something yourself). Others can join yours the same way.
 */
public class PartyScreen extends Screen {
    private static final int W = 300, ROW = 24, ACCENT = 0xFFFFB347;
    private final Screen back;
    private int H = 200;
    private List<NowPlayingPayload.Entry> shown = List.of();

    public PartyScreen(Screen back) {
        super(Component.literal("Party"));
        this.back = back;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - H) / 2;
    }

    private UUID me() {
        return minecraft.player.getUUID();
    }

    @Override
    protected void init() {
        clearWidgets();
        List<NowPlayingPayload.Entry> list = new ArrayList<>();
        for (NowPlayingPayload.Entry e : Pockets.near()) {
            if (!e.player().equals(me()) && !e.state().source().isEmpty()) list.add(e);
        }
        list.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        shown = list.subList(0, Math.min(6, list.size()));
        H = 92 + Math.max(1, shown.size()) * ROW;
        int x = left(), y = top();
        UUID host = Pockets.hostOf(me());
        for (int i = 0; i < shown.size(); i++) {
            NowPlayingPayload.Entry e = shown.get(i);
            UUID theirs = Pockets.hostOf(e.player());
            UUID join = theirs != null ? theirs : e.player();
            boolean in = join.equals(host);
            addRenderableWidget(MachineUi.button(x + W - 70, y + 44 + i * ROW, 60, 18, Component.literal(in ? "Joined" : "Join"), b -> {
                PacketDistributor.sendToServer(new PartyPayload(join));
                b.setMessage(Component.literal("Joined"));
            }, () -> in ? MachineUi.GOOD : ACCENT));
        }
        if (host != null) {
            addRenderableWidget(MachineUi.button(x + 10, y + H - 26, 100, 16, Component.literal("Leave the party"), b -> {
                PacketDistributor.sendToServer(new PartyPayload(new UUID(0, 0)));
                b.setMessage(Component.literal("Left"));
            }, () -> 0xFFFF8A7A));
        }
        addRenderableWidget(MachineUi.button(x + W - 70, y + H - 26, 60, 16, Component.literal("Back"), b -> onClose(), () -> 0xFF34405A));
    }

    private long refreshed = System.currentTimeMillis();

    @Override
    public void tick() {
        if (System.currentTimeMillis() - refreshed > 1500) {
            refreshed = System.currentTimeMillis();
            init(); // (who's near, and the parties, as they change)
        }
    }

    public void renderBackground121(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g);
        int x = left(), y = top();
        UUID host = Pockets.hostOf(me());
        int members = 0;
        for (NowPlayingPayload.Entry e : Pockets.near()) if (me().equals(Pockets.hostOf(e.player()))) members++;
        String status = host != null ? "In a party" : members > 0 ? members + " listening with you" : "Solo";
        MachineUi.panel(g, x, y, W, H, ACCENT);
        MachineUi.header(g, font, title, Component.literal(status), x, y, W, host != null || members > 0 ? MachineUi.GOOD : MachineUi.DIM);
        g.drawString(font, "Play the same song as someone near, in step:", x + 10, y + 26, MachineUi.SOFT, false);
        if (shown.isEmpty()) {
            g.drawString(font, "Nobody near is playing a pocket player", x + 10, y + 50, MachineUi.FAINT, false);
        }
        for (int i = 0; i < shown.size(); i++) {
            NowPlayingPayload.Entry e = shown.get(i);
            int ry = y + 42 + i * ROW;
            g.fill(x + 8, ry, x + W - 8, ry + ROW - 2, 0xFF1A2130);
            UUID theirs = Pockets.hostOf(e.player());
            String who = e.name() + (theirs != null ? "  (in a party)" : "");
            g.drawString(font, MachineUi.fit(font, who, W - 100), x + 14, ry + 3, MachineUi.TEXT, false);
            g.drawString(font, MachineUi.fit(font, what(e), W - 100), x + 14, ry + 12, MachineUi.DIM, false);
        }
        if (members > 0 || host != null) {
            g.drawString(font, host != null ? "Choose something yourself to leave too" : "Others hear and see the words of what you play", x + 10,
                    y + H - 40, MachineUi.FAINT, false);
        }
    }

    /** What someone's playing: the song's name if it's playing here, else its link. */
    private static String what(NowPlayingPayload.Entry e) {
        VideoPlayer p = TvPlayers.tablet(e.state().id());
        if (p == null) p = Pockets.player(e.player());
        if (p != null && p.music() != null) return "♪ " + p.music().title + " - " + p.music().artist;
        if (p != null && !p.title().isEmpty()) return "♪ " + p.title();
        String s = e.state().source();
        return s.startsWith("file") ? "a file" : s;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** 1.20.1: the background first, as 1.21's Screen.render does. */
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground121(g, mouseX, mouseY, partialTick);
        super.render(g, mouseX, mouseY, partialTick);
    }
}
