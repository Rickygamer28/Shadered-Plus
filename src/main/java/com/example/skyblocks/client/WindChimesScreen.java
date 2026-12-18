package com.example.skyblocks.client;

import com.example.skyblocks.WindChimesBlockEntity;
import com.example.skyblocks.WindChimesPayload;
import com.example.skyblocks.client.tv.ChimeSource;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The wind chimes' screen: a link to any song (YouTube, YouTube Music, Spotify, a sound file, a MIDI file, or a file on
 * this computer) turned into notes here, then sent to the chimes to play for everyone near - and play, stop, repeat.
 */
public class WindChimesScreen extends Screen {
    private static final int W = 260, H = 150, ACCENT = 0xFF7FD8E8;
    private final BlockPos pos;
    private EditBox link;
    /** What's being turned into notes (kept across the screen being shut and opened again). */
    private static ChimeSource.Job job;
    private static BlockPos jobFor;
    private static String lastLink = "";
    private static String failed;

    public WindChimesScreen(BlockPos pos) {
        super(Component.translatable("block.skyblocks.wind_chimes"));
        this.pos = pos;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - H) / 2;
    }

    private WindChimesBlockEntity be() {
        return minecraft != null && minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof WindChimesBlockEntity b ? b : null;
    }

    private void send(int action) {
        PacketDistributor.sendToServer(new WindChimesPayload(pos, action, 0, 1, "", new byte[0]));
    }

    @Override
    protected void init() {
        clearWidgets();
        int x = left(), y = top();
        link = new EditBox(font, x + 10, y + 40, W - 20, 16, Component.literal("Link"));
        link.setMaxLength(2000);
        link.setHint(Component.literal("YouTube, Spotify, a sound or MIDI file...").withColor(MachineUi.FAINT));
        link.setValue(lastLink);
        addRenderableWidget(link);
        int bw = (W - 24) / 2;
        addRenderableWidget(MachineUi.button(x + 10, y + 60, bw, 18, Component.literal("Make it into chimes"), b -> convert(), () -> ACCENT));
        addRenderableWidget(MachineUi.button(x + 14 + bw, y + 60, bw, 18, Component.literal("Find songs"), b -> minecraft.setScreen(
                new com.example.skyblocks.client.tv.SearchScreen(url -> {
                    lastLink = url;
                    minecraft.setScreen(new WindChimesScreen(pos));
                }, () -> minecraft.setScreen(new WindChimesScreen(pos)), true)), () -> 0xFFB98CFF));
        int cw = (W - 32) / 4;
        WindChimesBlockEntity be = be();
        addRenderableWidget(MachineUi.button(x + 10, y + H - 26, cw, 16, Component.literal("Play"), b -> send(WindChimesPayload.PLAY), () -> MachineUi.GOOD));
        addRenderableWidget(MachineUi.button(x + 14 + cw, y + H - 26, cw, 16, Component.literal("Stop"), b -> send(WindChimesPayload.STOP), () -> 0xFFFF8A7A));
        addRenderableWidget(MachineUi.button(x + 18 + 2 * cw, y + H - 26, cw, 16, Component.literal(be != null && be.loop() ? "Repeat: on" : "Repeat: off"), b -> {
            WindChimesBlockEntity e = be();
            send(e != null && e.loop() ? WindChimesPayload.LOOP_OFF : WindChimesPayload.LOOP_ON);
            b.setMessage(Component.literal(e != null && e.loop() ? "Repeat: off" : "Repeat: on"));
        }, () -> 0xFFFFB347));
        addRenderableWidget(MachineUi.button(x + 22 + 3 * cw, y + H - 26, cw, 16, Component.literal("Wind only"), b -> send(WindChimesPayload.CLEAR), () -> 0xFF34405A));
    }

    private void convert() {
        String l = link.getValue().trim();
        if (l.isEmpty()) {
            failed = "Paste a link first";
            return;
        }
        lastLink = l;
        failed = null;
        if (job != null && !job.done) job.cancelled = true;
        BlockPos at = pos;
        jobFor = at;
        job = ChimeSource.start(l, j -> net.minecraft.client.Minecraft.getInstance().execute(() -> upload(at, j)));
    }

    /** A link turned into notes and sent to the chimes there, with no screen (the render test). */
    public static void convertFor(BlockPos at, String link) {
        ChimeSource.start(link, j -> net.minecraft.client.Minecraft.getInstance().execute(() -> upload(at, j)));
    }

    /** Turned into notes: sent to the chimes, in pieces. */
    private static void upload(BlockPos at, ChimeSource.Job j) {
        if (j.error != null || j.song == null) {
            failed = j.error == null ? "it couldn't be turned into notes" : j.error;
            com.example.skyblocks.SkyBlocksMod.LOGGER.info("Shadered+ wind chimes at {}: couldn't - {}", at.toShortString(), failed);
            return;
        }
        com.example.skyblocks.SkyBlocksMod.LOGGER.info("Shadered+ wind chimes at {}: sending \"{}\" ({} notes, {} s)", at.toShortString(), j.title, j.song.size(),
                j.song.length() / 1000);
        byte[] all = j.song.encode();
        if (all.length > WindChimesBlockEntity.MAX_BYTES) {
            failed = "that song has too many notes";
            return;
        }
        int parts = Math.max(1, (all.length + WindChimesPayload.PIECE - 1) / WindChimesPayload.PIECE);
        String title = j.title == null || j.title.isEmpty() ? "a song" : j.title;
        for (int i = 0; i < parts; i++) {
            byte[] piece = java.util.Arrays.copyOfRange(all, i * WindChimesPayload.PIECE, Math.min(all.length, (i + 1) * WindChimesPayload.PIECE));
            PacketDistributor.sendToServer(new WindChimesPayload(at, WindChimesPayload.SONG, i, parts, title, piece));
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        int x = left(), y = top();
        WindChimesBlockEntity be = be();
        String status = be == null ? "" : be.playing() ? "Playing" : be.hasSong() ? "Stopped" : "The wind";
        MachineUi.panel(g, x, y, W, H, ACCENT);
        MachineUi.header(g, font, title, Component.literal(status), x, y, W, be != null && be.playing() ? MachineUi.GOOD : MachineUi.DIM);
        g.drawString(font, "Any song, played on the chimes for everyone near:", x + 10, y + 26, MachineUi.SOFT, false);
        int ly = y + 86;
        if (job != null && pos.equals(jobFor) && !job.done) {
            g.drawString(font, MachineUi.fit(font, job.doing, W - 20), x + 10, ly, MachineUi.TEXT, false);
            MachineUi.bar(g, x + 10, ly + 12, W - 20, 5, (float) job.progress, ACCENT);
        } else if (failed != null) {
            g.drawString(font, MachineUi.fit(font, "Couldn't: " + failed, W - 20), x + 10, ly, 0xFFFF8A7A, false);
        } else if (be != null && be.hasSong()) {
            g.drawString(font, MachineUi.fit(font, "\u266B " + be.title(), W - 20), x + 10, ly, MachineUi.TEXT, false);
            com.example.skyblocks.chimes.ChimeSong s = be.song();
            if (s != null) {
                int secs = s.length() / 1000;
                g.drawString(font, s.size() + " notes, " + secs / 60 + ":" + String.format("%02d", secs % 60) + (be.by().isEmpty() ? "" : " - from " + be.by()), x + 10, ly + 12,
                        MachineUi.DIM, false);
            }
        } else {
            g.drawString(font, "No song: the wind plays them", x + 10, ly, MachineUi.FAINT, false);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
