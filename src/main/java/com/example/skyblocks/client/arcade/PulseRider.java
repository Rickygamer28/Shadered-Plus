package com.example.skyblocks.client.arcade;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.glfw.GLFW;

/**
 * PULSE RIDER: ride a song. Its track is built from the music (PulseTrack) - downhill and fast where it's intense,
 * climbing where it's calm, a block wherever a beat or a note hits - and you steer a little hover-sled across its lanes
 * while the song plays. Mono: catch the coloured blocks, dodge the grey. Classic: what you catch stacks in a grid, one
 * column a lane - three or more of a colour touching clear for points; a column that overfills costs you.
 *
 * Songs: any music disc, or any song by link (YouTube, YouTube Music, Spotify, a playlist, a sound file) or from a file
 * on this computer (PulseSongScreen) - read once, then kept in the list.
 */
public class PulseRider extends ArcadeGame {
    private enum State { MENU, LOADING, RIDE, RESULTS }

    private static final String[] MODES = {"MONO", "CLASSIC"}, LEVELS = {"EASY", "NORMAL", "PRO"};
    private static final int[] BLOCK = {0xFFB04BFF, 0xFF3C8CFF, 0xFF2BE06E, 0xFFFFD62A, 0xFFFF4040, 0xFF6E6E78, 0xFFFFFFFF};
    private static final int GRID_ROWS = 7;

    /** Songs read lately (the last two): a ride again doesn't read it again. */
    private static final Map<String, Loaded> CACHE = new LinkedHashMap<>(4, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Loaded> e) {
            return size() > 2;
        }
    };

    private record Loaded(String title, short[] pcm, int rate, PulseTrack.Listening listening) {}

    private record Item(String title, String source, boolean disc) {}

    /** (the render test: a song ridden straight away, from some way in) */
    public static String testSource;
    public static float testSeek;
    public static int testMode, testLevel;

    private static boolean riding;

    public static boolean testRiding() {
        return riding;
    }

    private State state = State.MENU;
    private static int mode = PulseTrack.MONO, level = PulseTrack.NORMAL, lastSel = 2;
    private int sel = 2, scroll;
    private final List<Item> items = new ArrayList<>();

    // loading
    private volatile String doing = "", error;
    private volatile double progress;
    private volatile Loaded ready;
    private volatile PulseTrack readyTrack;
    private com.example.skyblocks.client.tv.SongAudio.Job job;
    private String source = "", title = "";

    // riding
    private PulseTrack track;
    private final PulseAudio audio = new PulseAudio();
    private float t, shipX, shipVel;
    private int shipLane, nextBlock;
    private float mult = 1.0F;
    private int streak, caught, greysHit, missed, bestStreak;
    private float shake, flash;
    private int flashColour;
    private final List<float[]> particles = new ArrayList<>(); // x y z vx vy vz life colour
    private final List<Object[]> popups = new ArrayList<>(); // text, age, colour
    private int[][] grid;
    private float gridSettle = -1;
    private final List<int[]> clearing = new ArrayList<>();
    private float clearAt = -1;
    // results
    private String grade = "";
    private boolean newBest;
    private int bestBefore;

    @Override
    public String name() {
        return "PULSE RIDER";
    }

    @Override
    public String[] help() {
        return new String[] {"RIDE A SONG: ITS TRACK IS ITS MUSIC", "LEFT/RIGHT: LANES  MONO: DODGE GREY"};
    }

    @Override
    public int rate() {
        return 60;
    }

    @Override
    public void start() {
        audio.stop();
        riding = false;
        over = false;
        won = false;
        score = 0;
        state = State.MENU;
        sel = lastSel;
        refreshItems();
        if (testSource != null) {
            mode = testMode;
            level = testLevel;
            load(testSource, "");
        }
    }

    /** The screen's gone (or another game's on): the music stops. */
    @Override
    public void stopped() {
        audio.stop();
        riding = false;
        if (job != null) job.cancelled = true;
        if (state == State.RIDE || state == State.LOADING) state = State.MENU;
    }

    private void refreshItems() {
        items.clear();
        items.add(new Item("+ NEW SONG (LINK OR FILE)", "", false));
        for (PulseLibrary.Song s : PulseLibrary.songs()) items.add(new Item(s.title(), s.source(), false));
        var world = Minecraft.getInstance().level;
        if (world != null) {
            var reg = world.registryAccess().registry(Registries.JUKEBOX_SONG).orElse(null);
            if (reg != null) {
                List<Item> discs = new ArrayList<>();
                for (var e : reg.entrySet()) {
                    discs.add(new Item("DISC: " + e.getValue().description().getString(), "disc:" + e.getKey().location(), true));
                }
                discs.sort((a, b) -> a.title().compareToIgnoreCase(b.title()));
                items.addAll(discs);
            }
        }
        sel = Math.max(0, Math.min(sel, items.size() + 1));
    }

    // ================================================================ input

    @Override
    public void keyPressed(int key) {
        switch (state) {
            case MENU -> menuKey(key);
            case LOADING -> {
                if (key == GLFW.GLFW_KEY_BACKSPACE) {
                    if (job != null) job.cancelled = true;
                    state = State.MENU;
                    sfx(Sfx.BLIP, 0.7F);
                }
            }
            case RIDE -> {
                if (left(key)) steer(-1);
                if (right(key)) steer(1);
                if (key == GLFW.GLFW_KEY_BACKSPACE) { // (off the track: back to the songs, no score)
                    audio.stop();
                    state = State.MENU;
                    score = 0;
                    sfx(Sfx.BLIP, 0.7F);
                }
            }
            case RESULTS -> {
            }
        }
    }

    private void steer(int d) {
        if (track == null) return;
        int to = Math.max(0, Math.min(track.lanes - 1, shipLane + d));
        if (to != shipLane) {
            shipLane = to;
            sfx(Sfx.MOVE, 1.3F, 0.5F);
        }
    }

    /** Rows: 0 the mode, 1 the level, then the songs. */
    private void menuKey(int key) {
        int rows = items.size() + 2;
        if (up(key)) {
            sel = (sel + rows - 1) % rows;
            sfx(Sfx.BLIP);
        } else if (down(key)) {
            sel = (sel + 1) % rows;
            sfx(Sfx.BLIP);
        } else if ((left(key) || right(key)) && sel < 2) {
            int d = left(key) ? -1 : 1;
            if (sel == 0) mode = (mode + 2 + d) % 2;
            else level = (level + 3 + d) % 3;
            sfx(Sfx.SELECT);
        } else if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) {
            if (sel < 2) {
                if (sel == 0) mode = (mode + 1) % 2;
                else level = (level + 1) % 3;
                sfx(Sfx.SELECT);
            } else {
                choose(items.get(sel - 2));
            }
        }
        lastSel = sel;
    }

    @Override
    public void mouseClicked(double x, double y, int button) {
        if (state == State.MENU) {
            int row = menuRowAt(y);
            if (row < 0) return;
            if (row == sel) menuKey(GLFW.GLFW_KEY_ENTER);
            else {
                sel = row;
                lastSel = sel;
                sfx(Sfx.BLIP);
            }
        } else if (state == State.RIDE && track != null) {
            steer(x < W / 2.0 ? -1 : 1);
        }
    }

    private void choose(Item it) {
        if (it.source().isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            var parent = mc.screen;
            mc.setScreen(new com.example.skyblocks.client.PulseSongScreen(parent, this::load));
            return;
        }
        load(it.source(), it.title());
    }

    private void load(String src) {
        load(src, "");
    }

    // ================================================================ loading

    private void load(String src, String knownTitle) {
        sfx(Sfx.SELECT);
        source = src;
        title = knownTitle.startsWith("DISC: ") ? knownTitle.substring(6) : knownTitle;
        error = null;
        progress = 0;
        ready = null;
        readyTrack = null;
        state = State.LOADING;
        final int m = mode, lv = level;
        Loaded cached = CACHE.get(src);
        if (cached != null) {
            title = cached.title();
            doing = "Building the track...";
            buildLater(cached, m, lv);
            return;
        }
        if (src.startsWith("disc:")) {
            doing = "Reading the disc...";
            readDisc(src, m, lv);
            return;
        }
        doing = "Finding the song...";
        job = com.example.skyblocks.client.tv.SongAudio.start(src, j -> {
            if (j.error != null || j.pcm == null) {
                error = j.error == null ? "it couldn't be read" : j.error;
                return;
            }
            listenLater(j.title == null || j.title.isBlank() ? src : j.title, j.pcm, com.example.skyblocks.client.tv.SongAudio.RATE, m, lv);
        });
    }

    private void readDisc(String src, int m, int lv) {
        Minecraft mc = Minecraft.getInstance();
        try {
            ResourceLocation id = ResourceLocation.parse(src.substring(5));
            var reg = mc.level.registryAccess().registryOrThrow(Registries.JUKEBOX_SONG);
            var song = reg.get(id);
            if (song == null) throw new IllegalStateException("no such disc");
            String name = song.description().getString();
            title = name;
            var events = mc.getSoundManager().getSoundEvent(song.soundEvent().value().getLocation());
            if (events == null) throw new IllegalStateException("its sound is missing");
            var sound = events.getSound(net.minecraft.util.RandomSource.create());
            new net.minecraft.client.sounds.SoundBufferLibrary(mc.getResourceManager()).getStream(sound.getPath(), false).thenAcceptAsync(stream -> {
                try (stream) {
                    var fmt = stream.getFormat();
                    int ch = Math.max(1, fmt.getChannels()), bytes = Math.max(1, fmt.getSampleSizeInBits() / 8);
                    java.nio.ByteOrder order = fmt.isBigEndian() ? java.nio.ByteOrder.BIG_ENDIAN : java.nio.ByteOrder.LITTLE_ENDIAN;
                    short[] pcm = new short[(int) fmt.getSampleRate() * 60];
                    int n = 0;
                    while (state == State.LOADING && source.equals(src)) {
                        java.nio.ByteBuffer data = stream.read(65536);
                        if (data == null || !data.hasRemaining()) break;
                        data.order(order);
                        while (data.remaining() >= ch * bytes) {
                            float sum = 0;
                            for (int c = 0; c < ch; c++) sum += bytes == 2 ? data.getShort() : bytes == 1 ? ((data.get() & 0xFF) - 128) * 256 : data.getFloat() * 32767;
                            if (n == pcm.length) pcm = java.util.Arrays.copyOf(pcm, pcm.length * 2);
                            pcm[n++] = (short) Math.max(-32768, Math.min(32767, sum / ch));
                        }
                    }
                    listenLater(name, java.util.Arrays.copyOf(pcm, n), (int) fmt.getSampleRate(), m, lv);
                } catch (Exception e) {
                    error = "the disc couldn't be read";
                }
            }, net.minecraft.Util.backgroundExecutor()).exceptionally(e -> {
                error = "the disc couldn't be read";
                return null;
            });
        } catch (Exception e) {
            error = e.getMessage() == null ? "the disc couldn't be read" : e.getMessage();
        }
    }

    private void listenLater(String name, short[] pcm, int rate, int m, int lv) {
        final String src = source;
        doing = "Listening to it...";
        progress = 0;
        net.minecraft.Util.backgroundExecutor().execute(() -> {
            try {
                PulseTrack.Listening L = PulseTrack.listen(pcm, rate, p -> progress = p);
                Loaded l = new Loaded(name, pcm, rate, L);
                Minecraft.getInstance().execute(() -> CACHE.put(src, l));
                buildLater(l, m, lv);
            } catch (Throwable e) {
                com.example.skyblocks.SkyBlocksMod.LOGGER.warn("Pulse Rider: couldn't listen to {}", name, e);
                error = "its music couldn't be followed";
            }
        });
    }

    private void buildLater(Loaded l, int m, int lv) {
        net.minecraft.Util.backgroundExecutor().execute(() -> {
            try {
                PulseTrack tr = PulseTrack.build(l.listening(), m, lv, l.title().hashCode() * 977L + source.hashCode());
                readyTrack = tr;
                ready = l;
            } catch (Throwable e) {
                com.example.skyblocks.SkyBlocksMod.LOGGER.warn("Pulse Rider: couldn't build a track", e);
                error = "its track couldn't be built";
            }
        });
    }

    private void startRide(Loaded l, PulseTrack tr) {
        track = tr;
        title = l.title();
        PulseLibrary.ridden(title, source);
        bestBefore = PulseLibrary.best(source, tr.mode, tr.level);
        t = 0;
        shipLane = tr.lanes / 2;
        shipX = shipLane;
        shipVel = 0;
        nextBlock = 0;
        mult = 1.0F;
        streak = caught = greysHit = missed = bestStreak = 0;
        score = 0;
        particles.clear();
        popups.clear();
        clearing.clear();
        clearAt = -1;
        gridSettle = -1;
        grid = new int[tr.lanes][GRID_ROWS];
        for (int[] col : grid) java.util.Arrays.fill(col, -1);
        for (PulseTrack.Block b : tr.blocks) b.state = 0;
        state = State.RIDE;
        float seek = testSource == null ? 0 : testSeek < 0 ? tr.duration - 0.5F : Math.min(testSeek, tr.duration - 5);
        if (seek > 0) {
            for (PulseTrack.Block b : tr.blocks) {
                if (b.time >= seek) break;
                nextBlock++;
            }
        }
        audio.start(l.pcm(), l.rate(), seek);
        sfx(Sfx.START);
    }

    // ================================================================ the ride

    private float gain() {
        Minecraft mc = Minecraft.getInstance();
        if (com.example.skyblocks.client.ArcadeSounds.muted()) return 0;
        return mc.options.getSoundSourceVolume(SoundSource.MASTER) * mc.options.getSoundSourceVolume(SoundSource.RECORDS);
    }

    @Override
    public void tick() {
        ticks++;
        if (state == State.LOADING) {
            if (error != null) {
                if (testSource != null) com.example.skyblocks.SkyBlocksMod.LOGGER.warn("Pulse Rider test: {}", error);
                return;
            }
            Loaded l = ready;
            PulseTrack tr = readyTrack;
            if (l != null && tr != null) startRide(l, tr);
            return;
        }
        if (state == State.RESULTS) {
            t += 1 / 60.0F * 0.25F; // (a slow drift on past the end)
            return;
        }
        riding = state == State.RIDE;
        if (state != State.RIDE || track == null) return;
        if (ticks % 20 == 0) Minecraft.getInstance().getMusicManager().stopPlaying(); // (the game's own music: quiet while the song plays)
        audio.update(gain());
        float dt = 1 / 60.0F;
        float now = (float) audio.time();
        t = now;
        // the sled slides to its lane
        float target = shipLane;
        float acc = (target - shipX) * 420.0F - shipVel * 34.0F;
        shipVel += acc * dt;
        shipX += shipVel * dt;
        // the blocks it reaches
        List<PulseTrack.Block> bl = track.blocks;
        while (nextBlock < bl.size() && bl.get(nextBlock).time <= t) {
            PulseTrack.Block b = bl.get(nextBlock++);
            boolean here = Math.abs(shipX - b.lane) < 0.55F || (shipLane == b.lane && Math.abs(shipX - b.lane) < 0.9F);
            if (here) hit(b);
            else if (b.colour < PulseTrack.GREY) {
                b.state = 2;
                missed++;
                if (track.mode == PulseTrack.MONO) {
                    streak = 0;
                    mult = Math.max(1.0F, mult - 0.5F);
                }
            } else b.state = 2;
        }
        // the grid (Classic): what's touching clears after a moment
        if (track.mode == PulseTrack.CLASSIC) tickGrid();
        // particles, pop-ups, shake
        for (int i = particles.size() - 1; i >= 0; i--) {
            float[] p = particles.get(i);
            p[0] += p[3] * dt;
            p[1] += p[4] * dt;
            p[2] += p[5] * dt;
            p[4] -= 9.0F * dt;
            p[6] -= dt;
            if (p[6] <= 0) particles.remove(i);
        }
        for (int i = popups.size() - 1; i >= 0; i--) {
            Object[] p = popups.get(i);
            p[1] = (Float) p[1] + dt;
            if ((Float) p[1] > 1.1F) popups.remove(i);
        }
        shake = Math.max(0, shake - dt * 3);
        flash = Math.max(0, flash - dt * 4);
        if (audio.finished() || t > track.duration + 0.6F) finish();
    }

    private void hit(PulseTrack.Block b) {
        b.state = 1;
        float[] p = new float[7];
        track.at(b.time, p);
        burst(b, p);
        if (b.colour == PulseTrack.GREY) {
            greysHit++;
            streak = 0;
            mult = 1.0F;
            score = Math.max(0, score - 150);
            shake = 1.0F;
            flash = 1.0F;
            flashColour = 0xFF6E6E78;
            popup("OUCH -150", 0xFFAAAAAA);
            sfx(Sfx.HIT_HEAVY, 0.8F, 0.8F);
            return;
        }
        caught++;
        if (track.mode == PulseTrack.MONO) {
            streak++;
            bestStreak = Math.max(bestStreak, streak);
            mult = Math.min(4.0F, 1.0F + streak * 0.04F);
            int pts = Math.round((b.colour + 1) * 12 * mult);
            score += pts;
            if (streak % 25 == 0) {
                popup(streak + " IN A ROW!", 0xFFFFE74A);
                sfx(Sfx.BONUS, 1.0F, 0.6F);
            }
            sfx(Sfx.BLIP, 0.9F + b.colour * 0.18F, 0.55F);
            flashColour = BLOCK[b.colour];
            flash = Math.max(flash, 0.35F);
            return;
        }
        // Classic: into the grid
        if (b.colour == PulseTrack.PRISM) {
            prism();
            return;
        }
        int[] col = grid[b.lane];
        int h = 0;
        while (h < GRID_ROWS && col[h] >= 0) h++;
        if (h >= GRID_ROWS) {
            java.util.Arrays.fill(col, -1); // (overfilled: the column's lost)
            score = Math.max(0, score - 300);
            shake = 0.8F;
            streak = 0;
            popup("OVERFILL -300", 0xFFFF4D5E);
            sfx(Sfx.LOSE, 1.0F, 0.7F);
            col[0] = b.colour;
        } else col[h] = b.colour;
        score += (b.colour + 1) * 2;
        gridSettle = 0.55F; // (a moment for more to join before it clears)
        sfx(Sfx.BLIP, 0.9F + b.colour * 0.18F, 0.5F);
        flashColour = BLOCK[b.colour];
        flash = Math.max(flash, 0.3F);
    }

    private void prism() {
        int[] count = new int[5];
        for (int[] c : grid) for (int v : c) if (v >= 0 && v < 5) count[v]++;
        int best = 0;
        for (int i = 1; i < 5; i++) if (count[i] > count[best]) best = i;
        int n = 0;
        for (int[] c : grid) {
            for (int r = 0; r < GRID_ROWS; r++) {
                if (c[r] == best) {
                    c[r] = -1;
                    n++;
                }
            }
        }
        fall();
        int pts = 50 + n * (best + 1) * 25;
        score += pts;
        popup("PRISM! +" + pts, 0xFFFFFFFF);
        flashColour = 0xFFFFFFFF;
        flash = 1.0F;
        sfx(Sfx.BONUS);
    }

    private void tickGrid() {
        float dt = 1 / 60.0F;
        if (clearAt >= 0) {
            clearAt -= dt;
            if (clearAt < 0) {
                int pts = 0, n = clearing.size();
                int colour = n > 0 ? grid[clearing.get(0)[0]][clearing.get(0)[1]] : 0;
                for (int[] c : clearing) {
                    pts += (grid[c[0]][c[1]] + 1) * 10;
                    grid[c[0]][c[1]] = -1;
                }
                streak++;
                bestStreak = Math.max(bestStreak, streak);
                float bonus = 1.0F + (n - 3) * 0.5F + Math.min(streak - 1, 6) * 0.15F;
                pts = Math.round(pts * n * bonus);
                score += pts;
                popup((n >= 6 ? "HUGE " : n >= 4 ? "BIG " : "") + "MATCH +" + pts, BLOCK[Math.max(0, Math.min(4, colour))]);
                sfx(n >= 5 ? Sfx.FOUR : Sfx.LINE, 1.0F, 0.75F);
                clearing.clear();
                fall();
                gridSettle = 0.2F;
            }
            return;
        }
        if (gridSettle >= 0) {
            gridSettle -= dt;
            if (gridSettle < 0) findMatches();
        }
    }

    private void findMatches() {
        int lanes = grid.length;
        boolean[][] seen = new boolean[lanes][GRID_ROWS];
        List<int[]> all = new ArrayList<>();
        for (int x = 0; x < lanes; x++) {
            for (int y = 0; y < GRID_ROWS; y++) {
                if (seen[x][y] || grid[x][y] < 0) continue;
                List<int[]> group = new ArrayList<>();
                java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
                q.add(new int[] {x, y});
                seen[x][y] = true;
                while (!q.isEmpty()) {
                    int[] c = q.poll();
                    group.add(c);
                    int[][] nb = {{c[0] + 1, c[1]}, {c[0] - 1, c[1]}, {c[0], c[1] + 1}, {c[0], c[1] - 1}};
                    for (int[] d : nb) {
                        if (d[0] < 0 || d[1] < 0 || d[0] >= lanes || d[1] >= GRID_ROWS || seen[d[0]][d[1]]) continue;
                        if (grid[d[0]][d[1]] == grid[x][y]) {
                            seen[d[0]][d[1]] = true;
                            q.add(d);
                        }
                    }
                }
                if (group.size() >= 3) all.addAll(group);
            }
        }
        if (!all.isEmpty()) {
            clearing.addAll(all);
            clearAt = 0.35F;
        }
    }

    private void fall() {
        for (int[] c : grid) {
            int w = 0;
            for (int r = 0; r < GRID_ROWS; r++) if (c[r] >= 0) c[w++] = c[r];
            while (w < GRID_ROWS) c[w++] = -1;
        }
    }

    private void popup(String s, int colour) {
        popups.add(new Object[] {s, 0.0F, colour});
        if (popups.size() > 4) popups.remove(0);
    }

    private void burst(PulseTrack.Block b, float[] p) {
        float off = (b.lane - (track.lanes - 1) / 2.0F) * LANE_W;
        float yaw = p[3];
        float x = p[0] + (float) Math.cos(yaw) * off, z = p[2] - (float) Math.sin(yaw) * off, y = p[1] + 0.5F;
        int colour = BLOCK[b.colour];
        java.util.Random r = new java.util.Random(Float.floatToIntBits(b.time));
        // (they fly on with you, a little faster, spreading: never back into your face)
        float[] q = new float[7];
        track.at(b.time + 0.05F, q);
        float vx = (q[0] - p[0]) / 0.05F, vy = (q[1] - p[1]) / 0.05F, vz = (q[2] - p[2]) / 0.05F;
        for (int i = 0; i < 12; i++) {
            float a = r.nextFloat() * 6.283F, s = 2.0F + r.nextFloat() * 4.0F;
            float k = 1.05F + r.nextFloat() * 0.25F;
            particles.add(new float[] {x, y, z, vx * k + (float) Math.cos(a) * s, vy * k + 2.0F + r.nextFloat() * 4, vz * k + (float) Math.sin(a) * s,
                    0.35F + r.nextFloat() * 0.25F, colour});
        }
    }

    private void finish() {
        audio.stop();
        state = State.RESULTS;
        int total = Math.max(1, track.colouredCount);
        float pct = caught / (float) total;
        if (track.mode == PulseTrack.MONO) {
            if (pct >= 0.97F && greysHit == 0) {
                score += 2000;
                popup("CLEAN RIDE +2000", 0xFF5BFF6A);
            }
            grade = pct >= 0.95F && greysHit <= 2 ? "S" : pct >= 0.85F ? "A" : pct >= 0.7F ? "B" : pct >= 0.5F ? "C" : "D";
        } else {
            grade = score >= total * 90 ? "S" : score >= total * 60 ? "A" : score >= total * 38 ? "B" : score >= total * 20 ? "C" : "D";
        }
        newBest = PulseLibrary.score(source, track.mode, track.level, score);
        won = !grade.equals("D"); // (the song ridden to its end; a D's no win)
        over = true;
    }

    @Override
    public String status() {
        if (state == State.RIDE && track != null) {
            return track.mode == PulseTrack.MONO ? String.format("x%.1f", mult) : "CHAIN " + streak;
        }
        return "";
    }

    // ================================================================ drawing

    private static final float LANE_W = 1.75F, NEAR = 0.12F;
    private final float[] cam = new float[12]; // position, right, up, forward
    private float focal;
    private final List<Poly> polys = new ArrayList<>();

    private record Poly(float[] xs, float[] ys, int[] cs, int n, float depth) {}

    @Override
    public void draw(GuiGraphics g, Font font, int x0, int y0, float partialTick) {
        if (state == State.RIDE && track != null) {
            audio.update(gain());
            t = (float) audio.time(); // (smooth: straight from the music's clock, every frame)
        }
        switch (state) {
            case MENU -> drawMenu(g, font, x0, y0);
            case LOADING -> drawLoading(g, font, x0, y0);
            case RIDE, RESULTS -> drawRide(g, font, x0, y0);
        }
    }

    // ---- the menu

    private static final int MENU_TOP = 37, MENU_ROWS = 9;

    private int menuRowAt(double y) {
        if (y >= 13 && y < 23) return 0;
        if (y >= 23 && y < 33) return 1;
        int row = (int) ((y - MENU_TOP) / 10) + scroll;
        return y >= MENU_TOP && row < items.size() ? row + 2 : -1;
    }

    private void drawMenu(GuiGraphics g, Font font, int x0, int y0) {
        // a slow neon backdrop, a dark glass over it for the list
        backdrop(g, x0, y0, 0.25F, ticks / 60.0F);
        g.fill(x0 + 2, y0 + 12, x0 + W - 2, y0 + H - 12, 0xC0080614);
        g.drawString(font, (sel == 0 ? "> " : "  ") + "MODE   < " + MODES[mode] + " >", x0 + 5, y0 + 14, sel == 0 ? 0xFFFFE74A : 0xFFB8C2D2, false);
        g.drawString(font, (sel == 1 ? "> " : "  ") + "LEVEL  < " + LEVELS[level] + " >", x0 + 5, y0 + 24, sel == 1 ? 0xFFFFE74A : 0xFFB8C2D2, false);
        g.fill(x0 + 4, y0 + 34, x0 + W - 4, y0 + 35, 0x55FF4FD8);
        int top = MENU_TOP, rows = MENU_ROWS;
        int s = sel - 2;
        if (s >= 0) {
            if (s < scroll) scroll = s;
            if (s >= scroll + rows) scroll = s - rows + 1;
        }
        scroll = Math.max(0, Math.min(scroll, Math.max(0, items.size() - rows)));
        for (int i = 0; i < rows && i + scroll < items.size(); i++) {
            Item it = items.get(i + scroll);
            boolean on = i + scroll == s;
            int y = y0 + top + i * 10;
            if (on) g.fill(x0 + 3, y - 1, x0 + W - 3, y + 9, 0x88FF4FD8);
            String label = it.title().toUpperCase(java.util.Locale.ROOT);
            int best = it.source().isEmpty() ? 0 : PulseLibrary.best(it.source(), mode, level);
            String right = best > 0 ? Integer.toString(best) : "";
            int maxW = W - 16 - (right.isEmpty() ? 0 : font.width(right) + 6);
            while (font.width(label) > maxW && label.length() > 3) label = label.substring(0, label.length() - 2);
            g.drawString(font, label, x0 + 6, y, it.source().isEmpty() ? 0xFF7FFFD4 : it.disc() ? 0xFFC9B3FF : 0xFFFFFFFF, false);
            if (!right.isEmpty()) g.drawString(font, right, x0 + W - 7 - font.width(right), y, 0xFFFFD62A, false);
        }
        if (items.size() > rows) {
            int barH = Math.max(6, rows * rows * 10 / items.size());
            int barY = y0 + top + (int) ((rows * 10 - barH) * (scroll / (float) Math.max(1, items.size() - rows)));
            g.fill(x0 + W - 4, barY, x0 + W - 3, barY + barH, 0x88FFFFFF);
        }
        String hint = mode == PulseTrack.MONO ? "MONO: CATCH COLOURS, DODGE GREY" : "CLASSIC: MATCH 3+ IN YOUR GRID";
        g.drawString(font, hint, x0 + W / 2 - font.width(hint) / 2, y0 + H - 10, 0xFF8A96AA, false);
    }

    private void drawLoading(GuiGraphics g, Font font, int x0, int y0) {
        backdrop(g, x0, y0, 0.15F + (float) progress * 0.5F, ticks / 60.0F);
        String name = title.isBlank() ? source : title;
        while (font.width(name) > W - 12 && name.length() > 4) name = name.substring(0, name.length() - 2);
        centred(g, font, name.toUpperCase(java.util.Locale.ROOT), x0 + W / 2, y0 + 40, 0xFFFFFFFF);
        if (error != null) {
            centred(g, font, "COULDN'T RIDE IT:", x0 + W / 2, y0 + 62, 0xFFFF4D5E);
            String e = error.toUpperCase(java.util.Locale.ROOT);
            while (font.width(e) > W - 12 && e.length() > 4) e = e.substring(0, e.length() - 2);
            centred(g, font, e, x0 + W / 2, y0 + 74, 0xFFFFAAAA);
            centred(g, font, "BACKSPACE: BACK TO THE SONGS", x0 + W / 2, y0 + 100, 0xFF8A96AA);
            return;
        }
        String d = doing.toUpperCase(java.util.Locale.ROOT);
        centred(g, font, d, x0 + W / 2, y0 + 62, 0xFFB8C2D2);
        int bw = 120, bx = x0 + W / 2 - bw / 2, by = y0 + 76;
        g.fill(bx, by, bx + bw, by + 4, 0xFF1A2130);
        g.fill(bx, by, bx + Math.round(bw * (float) Math.min(1, progress)), by + 4, 0xFFFF4FD8);
        centred(g, font, "BACKSPACE: CANCEL", x0 + W / 2, y0 + 100, 0xFF5A6578);
    }

    /** The sky and its sun (the menu's, still), the lower half a scrolling grid. */
    private void backdrop(GuiGraphics g, int x0, int y0, float heat, float time) {
        int top = heatColour(heat * 0.6F, 0.12F), mid = heatColour(heat, 0.55F);
        int horizon = H / 2 + 8;
        g.fillGradient(x0, y0, x0 + W, y0 + horizon, top, mid);
        g.fill(x0, y0 + horizon, x0 + W, y0 + H, 0xFF06040E);
        // sun
        int sr = 22, sx = x0 + W / 2, sy = y0 + horizon - 2;
        for (int y = -sr; y <= 0; y++) {
            int half = (int) Math.sqrt(sr * sr - y * y);
            boolean gap = y > -sr * 0.6F && ((y + (int) (time * 6)) & 3) == 0;
            if (!gap) g.fill(sx - half, sy + y, sx + half, sy + y + 1, mix(0xFFFF4FD8, 0xFFFFD62A, (y + sr) / (float) sr * -1 + 1));
        }
        for (int i = 0; i < 8; i++) {
            float z = ((i + (time * 1.5F) % 1.0F) / 8.0F);
            int y = y0 + horizon + Math.round(z * z * (H - horizon));
            g.fill(x0, y, x0 + W, y + 1, 0x66FF4FD8);
        }
        for (int i = -6; i <= 6; i++) {
            int xb = x0 + W / 2 + i * 34;
            for (int y = horizon; y < H; y += 2) {
                float k = (y - horizon) / (float) (H - horizon);
                int x = Math.round(x0 + W / 2 + (xb - x0 - W / 2) * k);
                g.fill(x, y0 + y, x + 1, y0 + y + 1, 0x55FF4FD8);
            }
        }
    }

    // ---- the ride

    private void drawRide(GuiGraphics g, Font font, int x0, int y0) {
        PulseTrack tr = track;
        float now = t;
        float[] p = new float[7], q = new float[7];
        float heat = tr.heatAt(now), bass = tr.bassAt(now);
        // the camera: behind and over the sled, looking down the road ahead
        tr.at(now - 0.26F, p);
        tr.at(now + 0.6F, q);
        float[] upP = frameUp(p);
        float sh = shake > 0 ? (float) (Math.sin(ticks * 1.7) * shake * 0.25F) : 0;
        float cx = p[0] + upP[0] * 2.5F + sh, cy = p[1] + upP[1] * 2.5F, cz = p[2] + upP[2] * 2.5F;
        float[] upQ = frameUp(q);
        float lx = q[0] + upQ[0] * 0.2F, ly = q[1] + upQ[1] * 0.2F, lz = q[2] + upQ[2] * 0.2F;
        setCamera(cx, cy, cz, lx, ly, lz, upP);
        focal = (H / 2.0F) / (float) Math.tan(Math.toRadians(36));
        sky(g, x0, y0, heat, bass, now);
        polys.clear();
        // the road from just behind to some seconds ahead
        int i0 = Math.max(0, (int) ((now - 0.45F) * PulseTrack.HZ)), i1 = Math.min(tr.x.length - 2, (int) ((now + 3.9F) * PulseTrack.HZ));
        float half = tr.lanes * LANE_W / 2.0F;
        float[] a = new float[7], b = new float[7];
        float beatPulse = beatPulse(now);
        for (int i = i0; i < i1; i++) {
            tr.at(i / (float) PulseTrack.HZ, a);
            tr.at((i + 1) / (float) PulseTrack.HZ, b);
            float[] ra = right(a), rb = right(b), ua = frameUp(a), ub = frameUp(b);
            float h = a[6];
            int base = heatColour(h, 0.16F + beatPulse * 0.12F);
            // a light band crossing it now and then (on the beat's grid: it streams toward you)
            boolean band = ((i + 1000) % 8) == 0;
            for (int l = 0; l < tr.lanes; l++) {
                float o0 = -half + l * LANE_W, o1 = o0 + LANE_W;
                int c = l % 2 == 0 ? base : shade(base, 0.85F);
                if (band) c = mix(c, heatColour(h, 0.6F), 0.5F);
                quad(a, ra, o0, 0, b, rb, o1, 0, c);
                // the divider
                if (l > 0) quad(a, ra, o0 - 0.04F, 0.01F, b, rb, o0 + 0.04F, 0.01F, mix(heatColour(h, 0.7F), 0xFFFFFFFF, 0.2F));
            }
            // the rails: low glowing walls
            int rail = mix(heatColour(h, 0.95F), 0xFFFFFFFF, 0.15F + beatPulse * 0.4F);
            wall(a, ra, ua, b, rb, ub, -half - 0.08F, 0.45F, rail);
            wall(a, ra, ua, b, rb, ub, half + 0.08F, 0.45F, rail);
            // its underside, glowing faintly (seen on a crest)
            quad(a, ra, -half - 0.08F, -0.12F, b, rb, half + 0.08F, -0.12F, shade(heatColour(h, 0.4F), 0.35F));
        }
        // arches over the road, one on each bar of the music, lit by how hot it is there (and brighter as you pass)
        for (int k = 0; k < tr.beats.length; k += 4) {
            float bt = tr.beats[k];
            if (bt < now - 0.3F) continue;
            if (bt > now + 3.6F) break;
            arch(bt, half, now);
        }
        // the blocks ahead
        List<PulseTrack.Block> bl = tr.blocks;
        int from = Math.max(0, nextBlock - 8);
        for (int k = from; k < bl.size(); k++) {
            PulseTrack.Block blk = bl.get(k);
            if (blk.time > now + 3.9F) break;
            if (blk.time < now - 0.35F) continue;
            if (blk.state == 1) continue; // (caught: gone in a burst)
            if (blk.state == 2 && blk.time < now - 0.04F) continue; // (missed: gone once it's behind you)
            block(blk, now);
        }
        trail(now);
        ship(now);
        for (float[] pt : particles) particle(pt);
        speedLines(heat, x0, y0);
        flush(g, x0, y0);
        // the flash of a catch
        if (flash > 0) g.fill(x0, y0, x0 + W, y0 + H, (Math.round(flash * 70) << 24) | (flashColour & 0xFFFFFF));
        hud(g, font, x0, y0, now);
    }

    private float beatPulse(float now) {
        float best = 9;
        for (float bt : track.beats) {
            if (bt > now) break;
            best = now - bt;
        }
        return best < 0.25F ? 1.0F - best / 0.25F : 0;
    }

    private void hud(GuiGraphics g, Font font, int x0, int y0, float now) {
        PulseTrack tr = track;
        // progress along the song
        float prog = Math.min(1, now / tr.duration);
        g.fill(x0, y0 + H - 2, x0 + W, y0 + H - 1, 0x33FFFFFF);
        g.fill(x0, y0 + H - 2, x0 + Math.round(W * prog), y0 + H - 1, heatColour(tr.heatAt(now), 0.95F));
        // Classic: the grid, bottom left
        if (tr.mode == PulseTrack.CLASSIC && grid != null) {
            int cell = tr.lanes == 5 ? 5 : 6, gw = tr.lanes * cell, gx = x0 + 4, gy = y0 + H - 6 - GRID_ROWS * cell;
            g.fill(gx - 2, gy - 2, gx + gw + 2, gy + GRID_ROWS * cell + 2, 0xAA05050C);
            g.fill(gx - 2, gy - 3, gx + gw + 2, gy - 2, 0xFFFF4D5E); // (the top: overfill)
            for (int c = 0; c < tr.lanes; c++) {
                for (int r = 0; r < GRID_ROWS; r++) {
                    int v = grid[c][r];
                    int x = gx + c * cell, y = gy + (GRID_ROWS - 1 - r) * cell;
                    if (v < 0) {
                        g.fill(x, y, x + cell - 1, y + cell - 1, 0x22FFFFFF);
                        continue;
                    }
                    boolean going = false;
                    for (int[] cl : clearing) if (cl[0] == c && cl[1] == r) going = true;
                    int col = BLOCK[v];
                    if (going && (ticks / 4) % 2 == 0) col = 0xFFFFFFFF;
                    g.fill(x, y, x + cell - 1, y + cell - 1, col);
                    g.fill(x, y, x + cell - 1, y + 1, 0x66FFFFFF);
                }
            }
            // where the sled is
            int sx = gx + Math.round(shipX * cell) + cell / 2;
            g.fill(sx - 1, gy + GRID_ROWS * cell + 1, sx + 1, gy + GRID_ROWS * cell + 3, 0xFFFFFFFF);
        }
        // pop-ups
        for (int i = 0; i < popups.size(); i++) {
            Object[] p = popups.get(i);
            float age = (Float) p[1];
            int a = Math.round(255 * Math.max(0, Math.min(1, 1.6F - age * 1.6F)));
            if (a <= 4) continue;
            int y = y0 + 40 - Math.round(age * 14) + i * 9;
            centred(g, font, (String) p[0], x0 + W / 2, y, (a << 24) | ((Integer) p[2] & 0xFFFFFF));
        }
        // the start: ready, go
        if (state == State.RIDE && now < 2.0F) {
            String s = now < 1.3F ? "GET READY" : "GO!";
            centred(g, font, s, x0 + W / 2, y0 + 30, now < 1.3F ? 0xFFFFFFFF : 0xFF5BFF6A);
            String n = title.toUpperCase(java.util.Locale.ROOT);
            while (font.width(n) > W - 12 && n.length() > 4) n = n.substring(0, n.length() - 2);
            centred(g, font, n, x0 + W / 2, y0 + 18, 0xFFB8C2D2);
        }
        // the end: how it went (above and below the cabinet's own "you win" box)
        if (state == State.RESULTS) {
            int total = Math.max(1, tr.colouredCount);
            centred(g, font, "GRADE " + grade + (newBest ? "  - NEW BEST!" : ""), x0 + W / 2, y0 + 16, newBest ? 0xFFFFE74A : 0xFFFFFFFF);
            centred(g, font, caught + "/" + total + " CAUGHT" + (tr.mode == PulseTrack.MONO ? "  " + greysHit + " GREY" : ""), x0 + W / 2, y0 + 28,
                    0xFFB8C2D2);
            centred(g, font, (newBest ? "WAS " + bestBefore : "BEST " + Math.max(bestBefore, score)) + "   CHAIN " + bestStreak, x0 + W / 2, y0 + 104,
                    0xFF8A96AA);
        }
    }

    // ---- the frame of the road

    private static float[] right(float[] p) {
        float yaw = p[3], roll = p[5];
        float rx = (float) Math.cos(yaw), rz = (float) -Math.sin(yaw);
        float[] u = upNoRoll(p);
        float cr = (float) Math.cos(roll), sr = (float) Math.sin(roll);
        return new float[] {rx * cr + u[0] * sr, u[1] * sr, rz * cr + u[2] * sr};
    }

    private static float[] upNoRoll(float[] p) {
        float yaw = p[3], pitch = p[4];
        float fx = (float) (Math.sin(yaw) * Math.cos(pitch)), fy = (float) Math.sin(pitch), fz = (float) (Math.cos(yaw) * Math.cos(pitch));
        float rx = (float) Math.cos(yaw), rz = (float) -Math.sin(yaw);
        // up = forward x right
        return new float[] {fy * rz - 0, fz * rx - fx * rz, 0 - fy * rx};
    }

    private static float[] frameUp(float[] p) {
        float roll = p[5];
        float rx = (float) Math.cos(p[3]), rz = (float) -Math.sin(p[3]);
        float[] u = upNoRoll(p);
        float cr = (float) Math.cos(roll), sr = (float) Math.sin(roll);
        return new float[] {u[0] * cr - rx * sr, u[1] * cr, u[2] * cr - rz * sr};
    }

    private void setCamera(float x, float y, float z, float tx, float ty, float tz, float[] up) {
        float fx = tx - x, fy = ty - y, fz = tz - z;
        float l = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
        fx /= l;
        fy /= l;
        fz /= l;
        // right = up x forward
        float rx = up[1] * fz - up[2] * fy, ry = up[2] * fx - up[0] * fz, rz = up[0] * fy - up[1] * fx;
        l = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        rx /= l;
        ry /= l;
        rz /= l;
        // up = forward x right
        float ux = fy * rz - fz * ry, uy = fz * rx - fx * rz, uz = fx * ry - fy * rx;
        float[] c = {x, y, z, rx, ry, rz, ux, uy, uz, fx, fy, fz};
        System.arraycopy(c, 0, cam, 0, 12);
    }

    // ---- 3D, painted far to near

    /** A world point into the camera's own frame (x right, y up, z ahead). */
    private float[] view(float x, float y, float z) {
        float dx = x - cam[0], dy = y - cam[1], dz = z - cam[2];
        return new float[] {dx * cam[3] + dy * cam[4] + dz * cam[5], dx * cam[6] + dy * cam[7] + dz * cam[8], dx * cam[9] + dy * cam[10] + dz * cam[11]};
    }

    /** A polygon (world points, a colour each): clipped to what's in front, its depth, kept to be painted. */
    private void poly(float[][] pts, int[] cols) {
        int n = pts.length;
        List<float[]> in = new ArrayList<>(n);
        List<Integer> ic = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            in.add(view(pts[i][0], pts[i][1], pts[i][2]));
            ic.add(cols[i]);
        }
        List<float[]> out = new ArrayList<>(n + 2);
        List<Integer> oc = new ArrayList<>(n + 2);
        for (int i = 0; i < in.size(); i++) {
            float[] a = in.get(i), b = in.get((i + 1) % in.size());
            int ca = ic.get(i), cb = ic.get((i + 1) % in.size());
            boolean ai = a[2] >= NEAR, bi = b[2] >= NEAR;
            if (ai) {
                out.add(a);
                oc.add(ca);
            }
            if (ai != bi) {
                float k = (NEAR - a[2]) / (b[2] - a[2]);
                out.add(new float[] {a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, NEAR});
                oc.add(mix(ca, cb, k));
            }
        }
        if (out.size() < 3) return;
        int m = out.size();
        float[] xs = new float[m], ys = new float[m];
        int[] cs = new int[m];
        float depth = 0;
        for (int i = 0; i < m; i++) {
            float[] v = out.get(i);
            xs[i] = W / 2.0F + v[0] / v[2] * focal;
            ys[i] = H / 2.0F - v[1] / v[2] * focal;
            depth = Math.max(depth, v[2]);
            float fog = smooth((v[2] - 45) / 55.0F);
            cs[i] = fog > 0 ? mix(oc.get(i), skyHorizon, fog) : oc.get(i);
        }
        float avg = 0;
        for (float[] v : out) avg += v[2];
        polys.add(new Poly(xs, ys, cs, m, avg / m * 0.7F + depth * 0.3F));
    }

    private void flush(GuiGraphics g, int x0, int y0) {
        polys.sort((a, b) -> Float.compare(b.depth(), a.depth()));
        com.mojang.blaze3d.vertex.VertexConsumer vc = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        org.joml.Matrix4f m = g.pose().last().pose();
        for (Poly p : polys) {
            float area = 0;
            for (int i = 0; i < p.n(); i++) {
                int j = (i + 1) % p.n();
                area += p.xs()[i] * p.ys()[j] - p.xs()[j] * p.ys()[i];
            }
            // (a fan of quads: 0 i i+1 i+2, the last one doubled up where it runs out)
            for (int s = 1; s < p.n() - 1; s += 2) {
                int[] idx = {0, s, s + 1, Math.min(s + 2, p.n() - 1)};
                for (int k = 0; k < 4; k++) {
                    int i = idx[area > 0 ? 3 - k : k];
                    vc.addVertex(m, x0 + p.xs()[i], y0 + p.ys()[i], 0).setColor(p.cs()[i]);
                }
            }
        }
        g.flush();
        polys.clear();
    }

    /** A flat strip of road between two samples: from offset o0 to o1 across it, lifted by up. */
    private void quad(float[] a, float[] ra, float o0, float lift0, float[] b, float[] rb, float o1, float lift1, int c) {
        float[] ua = frameUp(a), ub = frameUp(b);
        float[][] pts = {
                {a[0] + ra[0] * o0 + ua[0] * lift0, a[1] + ra[1] * o0 + ua[1] * lift0, a[2] + ra[2] * o0 + ua[2] * lift0},
                {a[0] + ra[0] * o1 + ua[0] * lift1, a[1] + ra[1] * o1 + ua[1] * lift1, a[2] + ra[2] * o1 + ua[2] * lift1},
                {b[0] + rb[0] * o1 + ub[0] * lift1, b[1] + rb[1] * o1 + ub[1] * lift1, b[2] + rb[2] * o1 + ub[2] * lift1},
                {b[0] + rb[0] * o0 + ub[0] * lift0, b[1] + rb[1] * o0 + ub[1] * lift0, b[2] + rb[2] * o0 + ub[2] * lift0}};
        poly(pts, new int[] {c, c, c, c});
    }

    private void wall(float[] a, float[] ra, float[] ua, float[] b, float[] rb, float[] ub, float off, float hgt, int c) {
        float[][] pts = {
                {a[0] + ra[0] * off, a[1] + ra[1] * off, a[2] + ra[2] * off},
                {b[0] + rb[0] * off, b[1] + rb[1] * off, b[2] + rb[2] * off},
                {b[0] + rb[0] * off + ub[0] * hgt, b[1] + rb[1] * off + ub[1] * hgt, b[2] + rb[2] * off + ub[2] * hgt},
                {a[0] + ra[0] * off + ua[0] * hgt, a[1] + ra[1] * off + ua[1] * hgt, a[2] + ra[2] * off + ua[2] * hgt}};
        int top = mix(c, 0xFFFFFFFF, 0.35F);
        poly(pts, new int[] {shade(c, 0.6F), shade(c, 0.6F), top, top});
    }

    private void block(PulseTrack.Block blk, float now) {
        float[] p = new float[7];
        track.at(blk.time, p);
        float[] r = right(p), u = frameUp(p);
        float fx = (float) (Math.sin(p[3]) * Math.cos(p[4])), fy = (float) Math.sin(p[4]), fz = (float) (Math.cos(p[3]) * Math.cos(p[4]));
        float off = (blk.lane - (track.lanes - 1) / 2.0F) * LANE_W;
        float ahead = blk.time - now;
        // (blocks pulse to the beat, and drop into place as they come into view)
        float bob = 0.38F + Math.max(0, ahead - 3.2F) * 2.0F + beatPulse(now) * 0.05F;
        float cx = p[0] + r[0] * off + u[0] * bob, cy = p[1] + r[1] * off + u[1] * bob, cz = p[2] + r[2] * off + u[2] * bob;
        float hs = blk.colour == PulseTrack.GREY ? 0.48F : 0.36F, hh = blk.colour == PulseTrack.GREY ? 0.42F : 0.3F;
        if (blk.state == 2) hs *= 0.7F;
        int c = BLOCK[blk.colour];
        if (blk.state == 2) c = shade(c, 0.45F);
        // its six faces: only those facing the camera
        float[][] corners = new float[8][3];
        for (int i = 0; i < 8; i++) {
            float sx = (i & 1) == 0 ? -hs : hs, sy = (i & 2) == 0 ? -hh : hh, sz = (i & 4) == 0 ? -hs : hs;
            corners[i] = new float[] {cx + r[0] * sx + u[0] * sy + fx * sz, cy + r[1] * sx + u[1] * sy + fy * sz, cz + r[2] * sx + u[2] * sy + fz * sz};
        }
        int[][] faces = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 2, 6, 4}, {1, 5, 7, 3}, {2, 3, 7, 6}, {0, 4, 5, 1}};
        float[][] normals = {{-fx, -fy, -fz}, {fx, fy, fz}, {-r[0], -r[1], -r[2]}, {r[0], r[1], r[2]}, {u[0], u[1], u[2]}, {-u[0], -u[1], -u[2]}};
        float[] light = {0.78F, 0.95F, 0.62F, 0.62F, 1.15F, 0.4F};
        // a glow behind it first
        glow(cx, cy, cz, hs * 2.4F, (0x55 << 24) | (c & 0xFFFFFF));
        for (int f = 0; f < 6; f++) {
            float[] nrm = normals[f];
            float vx = cam[0] - cx, vy = cam[1] - cy, vz = cam[2] - cz;
            if (nrm[0] * vx + nrm[1] * vy + nrm[2] * vz <= 0) continue;
            int fc = shade(c, light[f]);
            if (f == 4) fc = mix(fc, 0xFFFFFFFF, 0.25F);
            float[][] pts = new float[4][];
            for (int k = 0; k < 4; k++) pts[k] = corners[faces[f][k]];
            poly(pts, new int[] {fc, fc, fc, fc});
        }
    }

    /** A soft glow facing the camera at a point: bright in the middle, fading to nothing at its edge. */
    private void glow(float x, float y, float z, float size, int c) {
        float[][] ring = new float[6][];
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3;
            float sx = (float) Math.cos(a) * size, sy = (float) Math.sin(a) * size;
            ring[k] = new float[] {x + cam[3] * sx + cam[6] * sy, y + cam[4] * sx + cam[7] * sy, z + cam[5] * sx + cam[8] * sy};
        }
        float[] mid = {x, y, z};
        int edge = c & 0x00FFFFFF;
        for (int k = 0; k < 6; k++) poly(new float[][] {mid, ring[k], ring[(k + 1) % 6]}, new int[] {c, edge, edge});
    }

    private void arch(float bt, float half, float now) {
        float[] p = new float[7];
        track.at(bt, p);
        float[] r = right(p), u = frameUp(p);
        float h = p[6];
        float near = Math.max(0, 1 - Math.abs(bt - now) / 0.4F);
        int col = mix(heatColour(h, 0.85F), 0xFFFFFFFF, 0.15F + near * 0.5F);
        int dim = (0x50 << 24) | (col & 0xFFFFFF);
        float w = half + 0.35F, top = 3.4F, th = 0.22F;
        // two pillars, a beam across their tops - and a softer, wider glow behind each
        for (int side = -1; side <= 1; side += 2) {
            float o0 = side * w - th, o1 = side * w + th;
            strip(p, r, u, o0 - 0.15F, o1 + 0.15F, 0, top + 0.15F, dim);
            strip(p, r, u, o0, o1, 0, top, col);
        }
        strip(p, r, u, -w - 0.4F, w + 0.4F, top - 0.15F, top + th + 0.2F, dim);
        strip(p, r, u, -w - th, w + th, top, top + th, col);
    }

    /** A flat piece standing up across the road at a point: from o0 to o1 across, from h0 to h1 up. */
    private void strip(float[] p, float[] r, float[] u, float o0, float o1, float h0, float h1, int c) {
        float[][] pts = new float[4][];
        float[][] corners = {{o0, h0}, {o1, h0}, {o1, h1}, {o0, h1}};
        for (int k = 0; k < 4; k++) {
            float o = corners[k][0], hh = corners[k][1];
            pts[k] = new float[] {p[0] + r[0] * o + u[0] * hh, p[1] + r[1] * o + u[1] * hh, p[2] + r[2] * o + u[2] * hh};
        }
        poly(pts, new int[] {c, c, c, c});
    }

    /** The sled's light trail: two ribbons behind it, fading. */
    private void trail(float now) {
        float[] a = new float[7], b = new float[7];
        int accent = heatColour(track.heatAt(now), 0.95F);
        float off = (shipX - (track.lanes - 1) / 2.0F) * LANE_W;
        int steps = 8;
        for (int k = 0; k < steps; k++) {
            float t0 = now - 0.03F - k * 0.035F, t1 = t0 - 0.035F;
            if (t1 < 0) break;
            track.at(t0, a);
            track.at(t1, b);
            float[] ra = right(a), rb = right(b), ua = frameUp(a), ub = frameUp(b);
            int c0 = (Math.round(150 * (1 - k / (float) steps)) << 24) | (accent & 0xFFFFFF);
            int c1 = (Math.round(150 * (1 - (k + 1) / (float) steps)) << 24) | (accent & 0xFFFFFF);
            for (int side = -1; side <= 1; side += 2) {
                float o = off + side * 0.42F, lift = 0.36F;
                float[][] pts = {
                        {a[0] + ra[0] * (o - 0.06F) + ua[0] * lift, a[1] + ra[1] * (o - 0.06F) + ua[1] * lift, a[2] + ra[2] * (o - 0.06F) + ua[2] * lift},
                        {a[0] + ra[0] * (o + 0.06F) + ua[0] * lift, a[1] + ra[1] * (o + 0.06F) + ua[1] * lift, a[2] + ra[2] * (o + 0.06F) + ua[2] * lift},
                        {b[0] + rb[0] * (o + 0.06F) + ub[0] * lift, b[1] + rb[1] * (o + 0.06F) + ub[1] * lift, b[2] + rb[2] * (o + 0.06F) + ub[2] * lift},
                        {b[0] + rb[0] * (o - 0.06F) + ub[0] * lift, b[1] + rb[1] * (o - 0.06F) + ub[1] * lift, b[2] + rb[2] * (o - 0.06F) + ub[2] * lift}};
                poly(pts, new int[] {c0, c0, c1, c1});
            }
        }
    }

    private void ship(float now) {
        float[] p = new float[7];
        track.at(now, p);
        float[] r = right(p), u = frameUp(p);
        float fx = (float) (Math.sin(p[3]) * Math.cos(p[4])), fy = (float) Math.sin(p[4]), fz = (float) (Math.cos(p[3]) * Math.cos(p[4]));
        float off = (shipX - (track.lanes - 1) / 2.0F) * LANE_W;
        float hover = 0.32F + (float) Math.sin(ticks * 0.15) * 0.03F;
        float lean = Math.max(-0.6F, Math.min(0.6F, -shipVel * 0.06F));
        // its own frame: leaning into the slide
        float cl = (float) Math.cos(lean), sl = (float) Math.sin(lean);
        float[] rr = {r[0] * cl + u[0] * sl, r[1] * cl + u[1] * sl, r[2] * cl + u[2] * sl};
        float[] uu = {u[0] * cl - r[0] * sl, u[1] * cl - r[1] * sl, u[2] * cl - r[2] * sl};
        float bx = p[0] + r[0] * off + u[0] * hover, by = p[1] + r[1] * off + u[1] * hover, bz = p[2] + r[2] * off + u[2] * hover;
        java.util.function.BiFunction<float[], Float, float[]> at = (v, unused) -> new float[] {
                bx + rr[0] * v[0] + uu[0] * v[1] + fx * v[2], by + rr[1] * v[0] + uu[1] * v[1] + fy * v[2], bz + rr[2] * v[0] + uu[2] * v[1] + fz * v[2]};
        float[] nose = at.apply(new float[] {0, 0.05F, 0.95F}, 0F), tailL = at.apply(new float[] {-0.62F, 0, -0.45F}, 0F),
                tailR = at.apply(new float[] {0.62F, 0, -0.45F}, 0F), top = at.apply(new float[] {0, 0.28F, -0.2F}, 0F),
                under = at.apply(new float[] {0, -0.08F, -0.1F}, 0F), finTop = at.apply(new float[] {0, 0.42F, -0.5F}, 0F),
                finBack = at.apply(new float[] {0, 0.26F, -0.48F}, 0F);
        int body = 0xFFE8ECF5, dark = 0xFF2A3040, accent = heatColour(track.heatAt(now), 0.95F);
        // thruster glow behind it
        float[] back = at.apply(new float[] {0, 0.08F, -0.55F}, 0F);
        glow(back[0], back[1], back[2], 0.45F + track.bassAt(now) * 0.25F, (0xAA << 24) | (accent & 0xFFFFFF));
        poly(new float[][] {nose, tailR, under}, new int[] {dark, dark, dark});
        poly(new float[][] {nose, under, tailL}, new int[] {dark, dark, dark});
        poly(new float[][] {nose, top, tailR}, new int[] {body, shade(body, 0.8F), shade(body, 0.7F)});
        poly(new float[][] {nose, tailL, top}, new int[] {body, shade(body, 0.6F), shade(body, 0.8F)});
        poly(new float[][] {tailL, tailR, top}, new int[] {accent, accent, mix(accent, 0xFFFFFFFF, 0.4F)});
        poly(new float[][] {top, finTop, finBack}, new int[] {accent, mix(accent, 0xFFFFFFFF, 0.5F), accent});
    }

    private void particle(float[] pt) {
        float s = 0.09F * Math.max(0.2F, pt[6] * 2);
        int c = (int) pt[7];
        int a = Math.round(255 * Math.min(1, pt[6] * 2.2F));
        glow(pt[0], pt[1], pt[2], s, (a << 24) | (c & 0xFFFFFF));
    }

    /** At full heat: streaks flying past at the screen's edges. */
    private void speedLines(float heat, int x0, int y0) {
        if (heat < 0.62F) return;
        float k = (heat - 0.62F) / 0.38F;
        java.util.Random r = new java.util.Random(ticks / 2);
        for (int i = 0; i < Math.round(10 * k); i++) {
            float ang = r.nextFloat() * 6.283F;
            float d0 = 60 + r.nextFloat() * 40, d1 = d0 + 12 + r.nextFloat() * 20;
            float cxs = W / 2.0F, cys = H / 2.0F;
            float ax = cxs + (float) Math.cos(ang) * d0, ay = cys + (float) Math.sin(ang) * d0 * 0.75F;
            float bx = cxs + (float) Math.cos(ang) * d1, by = cys + (float) Math.sin(ang) * d1 * 0.75F;
            float nx = -(by - ay), ny = bx - ax, nl = (float) Math.sqrt(nx * nx + ny * ny) * 1.6F;
            nx /= nl;
            ny /= nl;
            int c = (Math.round(110 * k) << 24) | 0xFFFFFF;
            polys.add(new Poly(new float[] {ax - nx, bx - nx, bx + nx, ax + nx}, new float[] {ay - ny, by - ny, by + ny, ay + ny},
                    new int[] {c & 0x00FFFFFF, c, c, c & 0x00FFFFFF}, 4, 0.01F));
        }
    }

    // ---- the sky (drawn flat, before the road)

    private int skyHorizon = 0xFF201040;

    private void sky(GuiGraphics g, int x0, int y0, float heat, float bass, float now) {
        int top = heatColour(heat * 0.7F, 0.1F), hor = heatColour(heat, 0.5F);
        skyHorizon = hor;
        // where the horizon is: a far point straight ahead, level
        float fl = (float) Math.sqrt(cam[9] * cam[9] + cam[11] * cam[11]);
        float hx = cam[0] + cam[9] / fl * 1000, hz = cam[2] + cam[11] / fl * 1000;
        float[] v = view(hx, cam[1], hz);
        int horizon = Math.round(H / 2.0F - v[1] / Math.max(1, v[2]) * focal);
        horizon = Math.max(-20, Math.min(H + 20, horizon));
        if (horizon > 0) g.fillGradient(x0, y0, x0 + W, y0 + Math.min(H, horizon), top, hor);
        if (horizon < H) g.fillGradient(x0, y0 + Math.max(0, horizon), x0 + W, y0 + H, shade(hor, 0.35F), 0xFF05030A);
        float camYaw = (float) Math.atan2(cam[9], cam[11]);
        // stars
        for (int i = 0; i < 40; i++) {
            float az = (float) (PulseTrack.smoothNoise(i * 7.31) * Math.PI), el = 0.05F + (float) ((PulseTrack.smoothNoise(i * 3.17 + 5) + 1) * 0.35);
            float da = wrap(az - camYaw);
            if (Math.abs(da) > 1.2F) continue;
            int sx = Math.round(W / 2.0F + (float) Math.tan(da) * focal), sy = horizon - Math.round(el * focal);
            if (sy < 0 || sy >= horizon - 4) continue;
            boolean tw = ((i + ticks / 6) % 9) == 0;
            g.fill(x0 + sx, y0 + sy, x0 + sx + 1, y0 + sy + 1, tw ? 0xFFFFFFFF : 0x88FFFFFF);
        }
        // the sun: in one direction always, striped, swelling with the bass
        float sunAz = 0.4F, da = wrap(sunAz - camYaw);
        if (Math.abs(da) < 1.1F) {
            int sx = Math.round(W / 2.0F + (float) Math.tan(da) * focal), sr = Math.round(16 + bass * 5 + heat * 6);
            for (int y = -sr; y <= sr / 3; y++) {
                int halfW = (int) Math.sqrt(Math.max(0, sr * sr - y * y));
                int yy = horizon - sr / 3 + y;
                if (yy < 0 || yy >= H) continue;
                boolean gap = y > -sr / 2 && ((y + Math.round(now * 8)) & 3) == 0;
                if (gap) continue;
                g.fill(x0 + sx - halfW, y0 + yy, x0 + sx + halfW, y0 + yy + 1, mix(0xFFFFE07A, 0xFFFF3FA8, (y + sr) / (2.0F * sr)));
            }
        }
        // a skyline of hills round the horizon
        for (int x = 0; x < W; x += 2) {
            float az = camYaw + (float) Math.atan((x - W / 2.0F) / focal);
            float hgt = (float) (PulseTrack.smoothNoise(az * 4) * 0.5 + PulseTrack.smoothNoise(az * 11 + 3) * 0.25 + 0.8) * 7;
            int top2 = horizon - Math.round(hgt);
            if (top2 < H && horizon > 0) g.fill(x0 + x, y0 + Math.max(0, top2), x0 + x + 2, y0 + Math.min(H, horizon + 1), shade(hor, 0.3F));
        }
    }

    private static float wrap(float a) {
        while (a > Math.PI) a -= (float) (2 * Math.PI);
        while (a < -Math.PI) a += (float) (2 * Math.PI);
        return a;
    }

    // ---- colours

    /** The music's heat as a colour (cool violet, blue, teal, to hot orange and red), at a brightness. */
    private static int heatColour(float h, float bright) {
        int[] stops = {0xFF6A3CFF, 0xFF2E7BFF, 0xFF18D6C0, 0xFFFFA030, 0xFFFF3050};
        float f = Math.max(0, Math.min(0.999F, h)) * (stops.length - 1);
        int i = (int) f;
        return shade(mix(stops[i], stops[i + 1], f - i), bright);
    }

    private static int shade(int c, float k) {
        int r = Math.min(255, Math.round((c >> 16 & 255) * k)), g = Math.min(255, Math.round((c >> 8 & 255) * k)), b = Math.min(255, Math.round((c & 255) * k));
        return (c & 0xFF000000) | r << 16 | g << 8 | b;
    }

    private static int mix(int a, int b, float k) {
        k = Math.max(0, Math.min(1, k));
        int aa = a >>> 24, ba = b >>> 24;
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * k);
        int g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * k);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * k);
        int al = Math.round(aa + (ba - aa) * k);
        return al << 24 | r << 16 | g << 8 | bl;
    }

    private static float smooth(float x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    @Override
    public int sample(float x, float y) {
        if (state == State.RIDE || state == State.RESULTS) {
            if (y > H * 0.55F && Math.abs(x - W / 2.0F) < 20 + (y - H * 0.55F) * 0.8F) return 13;
            return y < H / 2.0F ? 12 : 0;
        }
        return y < H / 2.0F ? 12 : 0;
    }
}
