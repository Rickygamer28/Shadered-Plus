package com.example.skyblocks.client.tv;

import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.TvState;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * One television's player, on this computer: finds what its source is (a YouTube video, a link, a file), opens a
 * decoder for its picture and one for its sound, plays the sound in the world and shows the picture that goes with
 * it - keeping to where the television is (its block entity's time, the same for everyone; corrected when it drifts).
 */
public final class VideoPlayer {
    public enum State { LOADING, PLAYING, PAUSED, ENDED, ERROR }

    /** Its name (for its textures). */
    private final String name;
    /** Asks the server for something (what's asked at a playlist video's end). */
    private Sender sender = (a, t, v) -> { };
    private final ResourceLocation textureId;
    private final VideoTexture texture = new VideoTexture();
    private final AudioOut audio = new AudioOut();
    private String source = "";
    /** Which of its playlist's videos (as the television counts them), how many there are and which one that is. */
    private int item;
    private volatile int listSize, listIndex;
    private boolean askedNext, askedQueue;
    private long soundGoneAt;
    private int playId;
    /** How far along its playlist's order (0 first). */
    private volatile int listAlong;
    /** Its playlist (once read), and the shuffle it was started with. */
    private volatile Playlist.List2 list;
    private boolean shuffled;
    private long shuffleSeed;
    private int shuffleFirst;
    /** Bumped on every start: a link thread of an older one gives up. */
    private volatile int startGen;
    /** The song's cover, words and look (a YouTube Music link), or null. */
    private volatile Music music;
    private net.minecraft.client.renderer.texture.DynamicTexture coverTexture;
    private ResourceLocation coverId;
    private long errorAt;
    /** Playlist videos that wouldn't play, one after another: after 3, it stops skipping (no running through - and
     *  hammering YouTube with - a whole list it can't get); one that plays starts the count again. */
    private int failedInARow;
    private boolean failCounted;
    private volatile Decoder picture, sound;
    private volatile String error = "", title = "";
    private volatile boolean live;
    private volatile boolean resolving;
    private int pictureGen, soundGen;
    private boolean shown;
    private long seekedAt;
    private Decoder.Picture current;
    private volatile long liveStart;
    private long lastPosition;
    /** Whether it has gone to where it should be once its length is known (joining a repeating video part way). */
    private boolean placed;
    private State state = State.LOADING;

    /** Asks the server for something about this screen (TelevisionPayload's actions). */
    public interface Sender {
        void send(int action, String text, long value);
    }

    /** Since when it's been loading without getting anywhere (0: it isn't). */
    private long loadingSince;
    /** Times in a row it's been started again for loading too long (3 at most: then it's an error, not tried forever). */
    private int stuckRetries;
    /** The YouTube video it plays (its links let go of if they won't play), or null. */
    private volatile String ytId;

    /** Only its sound (a turntable's): no picture read. */
    volatile boolean soundOnly;
    /** Played right where you hear (your own handheld or pocket player): no direction to it. */
    volatile boolean atListener;

    VideoPlayer(String name) {
        this.name = name;
        textureId = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "tv/" + name);
        Minecraft.getInstance().getTextureManager().register(textureId, texture);
    }

    public ResourceLocation textureId() {
        return textureId;
    }

    /**
     * The newest picture, not uploaded yet (it is when it's drawn: a television nobody sees uploads nothing) - kept
     * for it even once it's no longer the one playing (a seek), till a newer one comes; and its size.
     */
    private boolean pending;
    private Decoder.Picture waiting;
    private int picW, picH;

    /** The picture's colour on the whole (RGB), as last uploaded: a television's ambient glow. */
    private int ambient;

    public int ambient() {
        return ambient;
    }

    /** A picture's colour on the whole: 12 x 8 points across it, averaged - its colour pushed a little richer (as ambient lights are). */
    private static int average(java.nio.ByteBuffer rgba, int w, int h) {
        if (rgba == null || w <= 0 || h <= 0 || rgba.capacity() < w * h * 4) return 0;
        long r = 0, g = 0, b = 0;
        int n = 0;
        for (int j = 0; j < 8; j++) {
            int y = (int) ((j + 0.5F) * h / 8);
            for (int i = 0; i < 12; i++) {
                int x = (int) ((i + 0.5F) * w / 12), at = (y * w + x) * 4;
                r += rgba.get(at) & 255;
                g += rgba.get(at + 1) & 255;
                b += rgba.get(at + 2) & 255;
                n++;
            }
        }
        float fr = r / (float) n, fg = g / (float) n, fb = b / (float) n, grey = (fr + fg + fb) / 3;
        fr = Math.max(0, Math.min(255, grey + (fr - grey) * 1.4F));
        fg = Math.max(0, Math.min(255, grey + (fg - grey) * 1.4F));
        fb = Math.max(0, Math.min(255, grey + (fb - grey) * 1.4F));
        return ((int) fr << 16) | ((int) fg << 8) | (int) fb;
    }

    /**
     * Its picture, ready to be drawn where these corners are (in the pose's space; in order: the picture's top-left,
     * top-right, bottom-right, bottom-left - top-left being the corner drawn with the texture's (0, 1)): the newest
     * frame uploaded now if it isn't yet, its smaller copies made if it's seen small enough to use them.
     */
    public ResourceLocation textureFor(org.joml.Matrix4f pose, float[] corners) {
        if (pending && waiting != null) {
            pending = false;
            ambient = average(waiting.rgba(), waiting.w(), waiting.h());
            texture.upload(waiting.rgba(), waiting.w(), waiting.h());
        }
        waiting = null;
        texture.mipmapIfUsed(!seenBig(pose, corners, texture.width, texture.height));
        return textureId;
    }

    /**
     * Whether it's seen big: each texel of the picture spread over at least 1.5 pixels everywhere on it, every way
     * (worked out at its corners, where it's smallest; with room for the graphics card's own estimate of it). Then the
     * card reads only the picture itself, never its smaller copies. False when it can't be told.
     */
    private static boolean seenBig(org.joml.Matrix4f pose, float[] c, int texW, int texH) {
        int vw = com.mojang.blaze3d.platform.GlStateManager.Viewport.width();
        int vh = com.mojang.blaze3d.platform.GlStateManager.Viewport.height();
        if (texW <= 0 || texH <= 0 || vw <= 0 || vh <= 0 || c == null || c.length < 12) {
            return false;
        }
        org.joml.Matrix4f mvp = new org.joml.Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix())
                .mul(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix()).mul(pose);
        float[] px = new float[8];
        org.joml.Vector4f v = new org.joml.Vector4f();
        for (int i = 0; i < 4; i++) {
            mvp.transform(v.set(c[i * 3], c[i * 3 + 1], c[i * 3 + 2], 1.0F));
            if (v.w < 1.0e-3F) {
                return false; // (a corner behind the eye)
            }
            px[i * 2] = (v.x / v.w * 0.5F + 0.5F) * vw;
            px[i * 2 + 1] = (v.y / v.w * 0.5F + 0.5F) * vh;
        }
        // at each corner: the picture's two directions there, in pixels per texel; the least it's stretched, any way
        int[][] near = {{1, 3}, {0, 2}, {3, 1}, {2, 0}}; // (each corner's neighbour across, then up or down)
        for (int i = 0; i < 4; i++) {
            int a = near[i][0], b = near[i][1];
            float ux = (px[a * 2] - px[i * 2]) / texW, uy = (px[a * 2 + 1] - px[i * 2 + 1]) / texW;
            float wx = (px[b * 2] - px[i * 2]) / texH, wy = (px[b * 2 + 1] - px[i * 2 + 1]) / texH;
            double t = ux * ux + uy * uy + wx * wx + wy * wy;
            double d = Math.abs(ux * wy - uy * wx);
            double least = Math.sqrt(Math.max(0.0, (t - Math.sqrt(Math.max(0.0, t * t - 4.0 * d * d))) / 2.0));
            if (!(least >= 1.5)) {
                return false;
            }
        }
        return true;
    }

    public State state() {
        return state;
    }

    public String error() {
        return error;
    }

    /** How its sound is coming (fetched ahead): "" once all there, or nothing to say. */
    public String soundStatus() {
        Decoder s = sound;
        if (s == null || !s.open) {
            return "";
        }
        String problem = s.fetchProblem();
        float f = s.fetched();
        if (problem != null) {
            return "Sound stopped downloading at " + Math.round(f * 100) + "% (" + problem + ")";
        }
        return f < 1.0F ? "Sound downloading: " + Math.round(f * 100) + "%" : "";
    }

    /** Why there's no sound, if its sound couldn't play (the picture still can). */
    public String soundProblem() {
        Decoder s = sound;
        return s != null && s.failed && !s.missing ? s.error : "";
    }

    public String title() {
        return title;
    }

    public boolean live() {
        return live;
    }

    /** Whether there's a picture to show yet. */
    public boolean hasPicture() {
        return shown && picW > 0;
    }

    public int pictureWidth() {
        return picW;
    }

    public int pictureHeight() {
        return picH;
    }

    /** How long it is (ms; 0 unknown or live). */
    /** Whether what's playing is the last there is (a single video, or its playlist's last). */
    public boolean atLast() {
        return listSize <= 1 || listAlong + 1 >= listSize;
    }

    public long duration() {
        Decoder p = picture, s = sound;
        long d = Math.max(p != null && p.open ? p.durationUs : 0, s != null && s.open ? s.durationUs : 0);
        return d / 1000;
    }

    /** Where it is now (ms). */
    public long position() {
        return lastPosition / 1000;
    }

    // ---- starting

    /** Started from its very start (and the clock set back to it) if we chose it moments ago; else from where it is. */
    private boolean fresh;
    /** Told it's loaded (READY) for the song now waiting. */
    private boolean readySent;
    private long freshSentAt;
    /** Where its clock was when we asked for it to be set back (ms). */
    private long freshFrom;

    private void beginAt(TvState be, long target, float pt) {
        Minecraft mc = Minecraft.getInstance();
        boolean mine = mc.player != null && mc.player.getGameProfile().getName().equals(be.chosenBy());
        if (mine && !be.paused() && be.position(pt) < 20000) {
            fresh = true;
            freshSentAt = 0;
            start(be, 0);
        } else {
            fresh = false;
            start(be, Math.max(0, target));
        }
    }

    private void start(TvState be, long atUs) {
        stopDecoders();
        source = be.source();
        item = be.item();
        shuffled = be.shuffle();
        shuffleSeed = be.shuffleSeed();
        shuffleFirst = be.shuffleFirst();
        int gen = ++startGen;
        list = null;
        releaseCover();
        music = null;
        askedNext = false;
        askedQueue = false;
        errorAt = 0;
        failCounted = false;
        listSize = 0;
        listIndex = 0;
        error = "";
        title = "";
        live = false;
        shown = false;
        placed = false;
        current = null;
        pending = false;
        waiting = null;
        state = State.LOADING;
        loadingSince = 0;
        ytId = null;
        String whole = source.trim();
        String by = be.chosenBy();
        int at = item;
        boolean shuf = shuffled;
        long seed = shuffleSeed;
        int sFirst = shuffleFirst;
        resolving = true;
        Thread t = new Thread(() -> {
            try {
                Map<String, String> opts = new HashMap<>();
                opts.put("reconnect", "1");
                opts.put("reconnect_streamed", "1");
                opts.put("reconnect_on_network_error", "1");
                opts.put("reconnect_delay_max", "5");
                opts.put("rw_timeout", "15000000");
                opts.put("icy", "0");
                java.util.List<String> videoUrl, audioUrl;
                String src = whole;
                if (Playlist.is(whole)) {
                    Playlist.List2 l = Playlist.resolve(whole);
                    int n = l.entries().size();
                    int i = Playlist.index(l, shuf, seed, sFirst, at);
                    if (gen != startGen) {
                        return;
                    }
                    list = l;
                    listSize = n;
                    listIndex = i;
                    listAlong = Playlist.along(l, shuf, at);
                    src = l.entries().get(i).source();
                    title = l.entries().get(i).title();
                }
                String songTitle = null, songArtist = null;
                if (src.startsWith(Spotify.SEARCH)) {
                    // (a song from Spotify: found on YouTube Music, by its name and artist)
                    songTitle = Spotify.title(src);
                    songArtist = Spotify.artist(src);
                    src = Spotify.find(src);
                    if (gen != startGen) {
                        return;
                    }
                }
                String id = YouTube.id(src);
                if (src.startsWith(YouTube.HLS)) {
                    // (an HLS list read by Java, as YouTube's are - for trying that way out)
                    videoUrl = audioUrl = java.util.List.of(src);
                    title = "HLS";
                } else if (id != null) {
                    ytId = id;
                    YouTube.Streams s = YouTube.resolve(id);
                    if (!s.title().isEmpty()) {
                        title = s.title();
                    }
                    live = s.live();
                    opts.put("user_agent", s.userAgent());
                    opts.put(Decoder.JAVA_HTTP, s.userAgent());
                    if (live) {
                        // (a live stream's pieces: fetched over one kept-open connection, the next asked for before the
                        // last's done - and any dropped connection made again rather than given up on)
                        opts.put("http_persistent", "1");
                        opts.put("http_multiple", "1");
                        opts.put("reconnect", "1");
                        opts.put("reconnect_streamed", "1");
                        opts.put("reconnect_delay_max", "4");
                    }
                    videoUrl = s.video();
                    audioUrl = s.audio();
                    if ((src.contains("music.youtube.com") || soundOnly) && !live) {
                        // (a song: its cover and words instead of its video - only its sound is read)
                        music = Music.load(songTitle != null ? songTitle : s.title(), songArtist != null && !songArtist.isEmpty() ? songArtist : s.author(),
                                s.thumbnail(), id, s.seconds());
                        videoUrl = java.util.List.of();
                    }
                } else if (src.startsWith("file:") || looksLikePath(src)) {
                    Path file = Path.of(src.startsWith("file:") ? src.substring(5) : src);
                    if (!Files.isRegularFile(file)) {
                        throw new Exception(by.isEmpty() ? "that file isn't on this computer" : "that file is on " + by + "'s computer");
                    }
                    title = file.getFileName().toString();
                    opts.clear();
                    videoUrl = audioUrl = java.util.List.of(file.toAbsolutePath().toString());
                } else if (src.matches("(?i)^(https?|rtmps?|rtsp|srt)://.+")) {
                    String name = src.replaceAll("[?#].*$", "");
                    title = name.substring(name.lastIndexOf('/') + 1);
                    opts.put("user_agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36");
                    videoUrl = audioUrl = java.util.List.of(src);
                } else {
                    throw new Exception("that isn't a link to a video");
                }
                if (soundOnly) {
                    videoUrl = java.util.List.of();
                }
                synchronized (this) {
                    if (gen != startGen || released) {
                        return;
                    }
                    Decoder p = new Decoder(videoUrl, opts, true), s = new Decoder(audioUrl, opts, false);
                    picture = p;
                    sound = s;
                    long from = live ? 0 : atUs;
                    p.start(from);
                    s.start(from);
                    seekedAt = System.currentTimeMillis();
                    liveStart = System.nanoTime();
                }
            } catch (Exception e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
            } finally {
                resolving = false;
            }
        }, "Shadered+ TV link");
        t.setDaemon(true);
        t.start();
    }

    private static boolean looksLikePath(String s) {
        return s.matches("^[A-Za-z]:[\\\\/].*") || s.startsWith("/") || s.startsWith("\\\\");
    }

    private boolean released;

    // ---- every frame

    /** Where it plays from now (its sound's middle). */
    private Vec3 at = Vec3.ZERO;
    private java.util.List<Vec3> speakers = java.util.List.of();

    /** The speakers playing it (where they are). */
    void speakers(java.util.List<Vec3> positions) {
        speakers = positions;
    }

    public Vec3 at() {
        return at;
    }

    /** How hard its beat hits right now (0-1). */
    public float beat() {
        return state == State.PLAYING ? audio.beat() : 0;
    }

    private static final float[] SILENT = new float[16];

    /** How loud each of 16 bands of its sound is right now (0-1). */
    public float[] bands() {
        return state == State.PLAYING ? audio.bands() : SILENT;
    }

    void update(TvState be, Sender send, Vec3 centre, float range, float partialTick) {
        sender = send;
        at = centre;
        Minecraft mc = Minecraft.getInstance();
        long target = be.position(partialTick) * 1000L;
        if (!be.source().equals(source) || be.playId() != playId) {
            SkyBlocksMod.LOGGER.info("Shadered+ television {}: starting ({})", name, !be.source().equals(source) ? "something else chosen" : "chosen again");
            playId = be.playId();
            failedInARow = 0; // (chosen: its counts start again)
            stuckRetries = 0;
            beginAt(be, target, partialTick);
        } else if (be.item() != item || be.shuffle() != shuffled || be.shuffleSeed() != shuffleSeed || be.shuffleFirst() != shuffleFirst) {
            Playlist.List2 l = list;
            if (l != null && Playlist.index(l, be.shuffle(), be.shuffleSeed(), be.shuffleFirst(), be.item()) == listIndex) {
                // (shuffle turned on or off: the same video goes on, only the order after it changed)
                item = be.item();
                shuffled = be.shuffle();
                shuffleSeed = be.shuffleSeed();
                shuffleFirst = be.shuffleFirst();
                listAlong = Playlist.along(l, shuffled, item);
                askedNext = false;
            } else {
                SkyBlocksMod.LOGGER.info("Shadered+ television {}: starting playlist video {} (was {})", name, be.item(), item);
                beginAt(be, target, partialTick);
            }
        }
        Decoder p = picture, s = sound;
        boolean gaveUp = p != null && s != null && !p.open && p.failed && !s.open && s.failed;
        if (!error.isEmpty() || gaveUp) {
            if (error.isEmpty()) {
                error = !p.missing ? p.error : s.error;
            }
            state = State.ERROR;
            audio.flush();
            if (errorAt == 0) {
                errorAt = System.currentTimeMillis();
                YouTube.forget(ytId); // (its links didn't play: asked for afresh if it's chosen again)
            } else if (System.currentTimeMillis() - errorAt > 3000 && !failCounted) {
                failCounted = true;
                if (++failedInARow <= 3) {
                    askNext(be); // (a playlist's video that won't play: on to the next)
                } else {
                    SkyBlocksMod.LOGGER.info("Shadered+ television {}: {} videos in a row wouldn't play - not skipping on", name, failedInARow - 1);
                }
            }
            return;
        }
        if (p == null || s == null || !p.open && !p.failed || !s.open && !s.failed) {
            state = State.LOADING;
            // (still loading after half a minute - a link that never answered, or a stream that never opened: tried again
            // from scratch, rather than left stuck)
            long nowMs = System.currentTimeMillis();
            if (loadingSince == 0) {
                loadingSince = nowMs;
            } else if (nowMs - loadingSince > 30000 && stuckRetries >= 3) {
                // (tried again 3 times, never getting anywhere: an error - not tried on and on, asking YouTube each time)
                loadingSince = 0;
                error = "it wouldn't load - choose it again to try once more";
            } else if (nowMs - loadingSince > 30000) {
                stuckRetries++;
                YouTube.forget(ytId);
                SkyBlocksMod.LOGGER.warn("Shadered+ television {}: still loading after 30 s ({}) - trying again", name,
                        p == null || s == null ? (resolving ? "finding the link" : "no stream") : "picture open " + p.open + " failed " + p.failed
                                + ", sound open " + s.open + " failed " + s.failed);
                loadingSince = 0;
                fresh = false;
                start(be, Math.max(0, target));
            }
            return;
        }
        loadingSince = 0;
        // (chosen, and waiting for us to have it loaded: we have - it starts, for everyone at once, a moment from now)
        if (be.paused() && be.position(partialTick) < 0) {
            if (!readySent) {
                readySent = true;
                SkyBlocksMod.LOGGER.info("Shadered+ television {}: loaded - ready to start", name);
                sender.send(com.example.skyblocks.TelevisionPayload.READY, "", 0);
            }
        } else {
            readySent = false;
        }
        // (just chosen by us, and loaded from its very start: everyone's clock set back to its start now - till then,
        // held there - so no one misses its first seconds to the loading)
        if (fresh) {
            if (live) {
                fresh = false;
            } else {
                long pos = be.position(partialTick);
                if (freshSentAt == 0 && pos < 400) {
                    fresh = false; // (loaded at once - or before its start's even come, a turntable's lead-in: nothing to set back)
                } else if (freshSentAt == 0) {
                    freshSentAt = System.currentTimeMillis();
                    freshFrom = pos;
                    SkyBlocksMod.LOGGER.info("Shadered+ television {}: loaded {} ms after it was chosen - asking for everyone's clock to go back to its start",
                            name, pos);
                    sender.send(com.example.skyblocks.TelevisionPayload.SEEK, "", 0);
                }
                // (held at its start till everyone's clock has been set back - seen here as its time jumping back - so it
                // starts once, from the start, and never plays a moment then jumps back)
                if (!fresh) {
                    // (done)
                } else if (pos + 300 < freshFrom || System.currentTimeMillis() - freshSentAt > 3000) {
                    fresh = false;
                    target = Math.max(0, pos) * 1000L;
                } else {
                    target = 0;
                    placed = true;
                }
            }
        }
        boolean hasSound = s.open && audio.available(), hasPicture = p.open;
        long dur = duration() * 1000L;
        boolean ended = false;
        if (live) {
            target = (System.nanoTime() - liveStart) / 1000L;
        } else if (dur > 0 && listSize > 0) {
            // (in a playlist: at its end, on to the next - repeating the whole list, or stopping after its last)
            if (target >= dur) {
                target = dur;
                ended = true;
                askNext(be);
            }
        } else if (dur > 0) {
            if (be.loop() && be.queueSize() == 0) {
                target %= dur;
            } else if (target >= dur) {
                target = dur;
                ended = true;
                askQueue(be);
            }
        }
        // (before its start - a turntable's needle still on its way down: held, silent, at its very start)
        boolean early = !live && target < 0;
        if (early) {
            target = 0;
            placed = true;
        }
        boolean pause = be.paused() || mc.isPaused() || ended || fresh || early;
        // the sound: in the world, its volume the television's times the game's jukebox volume
        float gain = be.volume() / 100.0F * mc.options.getSoundSourceVolume(SoundSource.RECORDS);
        audio.atListener = atListener;
        audio.place(centre.x, centre.y, centre.z, range, gain);
        if (audio.speakers(speakers, gain) && hasSoundNow()) {
            seekWhy(be.position(partialTick) * 1000L, "speakers changed", clockForLog()); // (speakers came or went: everything queued again, from where it is)
        }
        if (hasSound) {
            audio.pump(s, soundGen, pause, live ? -1 : target);
        }
        long clock = hasSound ? audio.clock() : -1;
        long now;
        boolean settling = System.currentTimeMillis() - seekedAt < 1500;
        if (!placed && !live) {
            placed = true;
            if (be.position(partialTick) * 1000L != target) {
                seekWhy(target, "placed past its end", clockForLog()); // (it started at where it'd be without repeating: past its end)
                settling = true;
            }
        }
        // (its sound stopped coming while it should be playing - stuck: it goes on from where it should be)
        if (!live && hasSound && !pause && clock < 0 && !settling) {
            if (soundGoneAt == 0) {
                soundGoneAt = System.currentTimeMillis();
            } else if (System.currentTimeMillis() - soundGoneAt > 3000) {
                SkyBlocksMod.LOGGER.info("Shadered+ television {}: its sound stopped coming at {} ms, going on from there", name, target / 1000);
                soundGoneAt = 0;
                seekWhy(target, "sound stopped coming", clockForLog());
                settling = true;
            }
        } else {
            soundGoneAt = 0;
        }
        // (its sound ran out before its end - the link dropped: it goes on from where it should be)
        if (!live && !settling && hasSound && s.ended && s.sounds.isEmpty() && dur > 0 && target < dur - 2_000_000L && !pause
                && !audio.playing()) {
            seekWhy(target, "sound ran out early", clockForLog());
            settling = true;
        }
        if (!live && !settling && hasPicture && current == null && p.ended && p.pictures.isEmpty()) {
            seekWhy(target, "picture ran out", clockForLog()); // (ran out with nothing to show: back to where it should be)
            settling = true;
        }
        if (!live) {
            // drifted from where everyone is (or gone somewhere): everything goes there
            long ref = clock >= 0 && !pause && audio.playing() ? clock : -1;
            long head = current != null ? current.us() : -1;
            boolean off = ref >= 0 && Math.abs(ref - target) > 900_000L
                    || !hasSound && head >= 0 && Math.abs(head - target) > 1_500_000L
                    || pause && head >= 0 && Math.abs(head - target) > 250_000L && !settling;
            if (off && !settling) {
                seekWhy(target, "drifted", clockForLog());
                clock = -1;
            }
        }
        now = clock >= 0 && !pause && audio.playing() ? clock : target;
        lastPosition = live ? now : Math.min(now, dur > 0 ? dur : now);
        // the picture that goes with it
        if (hasPicture) {
            Decoder.Picture show = null;
            while (true) {
                Decoder.Picture next = p.pictures.peek();
                if (next == null) {
                    break;
                }
                if (next.gen() < pictureGen) {
                    p.pictures.poll();
                    p.spare.offer(next.rgba());
                    continue;
                }
                if (next.us() > now + 15_000 && (shown || current != null)) {
                    break; // (not yet)
                }
                p.pictures.poll();
                if (show != null) {
                    p.spare.offer(show.rgba());
                }
                show = next;
                if (!shown && current == null) {
                    break; // (the first after starting or going somewhere: shown right away)
                }
            }
            if (show != null) {
                // (uploaded when it's drawn - textureFor: the one before, if it never was, is just passed over)
                if (current != null) {
                    p.spare.offer(current.rgba());
                }
                current = show;
                shown = true;
                pending = true;
                waiting = show;
                picW = show.w();
                picH = show.h();
            }
        }
        state = ended ? State.ENDED : pause ? State.PAUSED : !shown && hasPicture || hasSound && clock < 0 && !pause ? State.LOADING : State.PLAYING;
        if (state == State.PLAYING) {
            failedInARow = 0;
            stuckRetries = 0;
        }
    }

    /** Asks for its playlist's next video (once; everyone watching asks - the television takes the first). */
    private void askNext(TvState be) {
        if (listSize > 0 && listAlong + 1 >= listSize && be.queueSize() > 0) {
            askQueue(be); // (the list done: what's queued plays next)
            return;
        }
        if (askedNext || listSize == 0 || !be.loop() && listAlong + 1 >= listSize) {
            return;
        }
        askedNext = true;
        SkyBlocksMod.LOGGER.info("Shadered+ television {}: asking for its playlist's next ({} of {}, at {} of {} ms, {})", name, listAlong + 1, listSize,
                lastPosition / 1000, duration(), errorAt != 0 ? "it couldn't play" : "it ended");
        sender.send(com.example.skyblocks.TelevisionPayload.GOTO, "", com.example.skyblocks.TelevisionPayload.fromTo(item, item + 1));
    }

    /** Asks for what's next in the television's queue (once; everyone watching asks - it takes the first). */
    private void askQueue(TvState be) {
        if (askedQueue || be.queueSize() == 0) {
            return;
        }
        askedQueue = true;
        SkyBlocksMod.LOGGER.info("Shadered+ television {}: asking for its queue's next", name);
        sender.send(com.example.skyblocks.TelevisionPayload.QUEUE_NEXT, source, 0);
    }

    /** Which of its playlist's videos it is (from 0), and how many; 0 not a playlist. */
    public int listIndex() {
        return listIndex;
    }

    public int listSize() {
        return listSize;
    }

    /** The count that keeps the video playing now with shuffle turned off. */
    public int itemInOrder() {
        Playlist.List2 l = list;
        return l == null ? item : Playlist.itemFor(l, listIndex);
    }

    /** The song shown instead of a video (YouTube Music), or null. */
    @org.jetbrains.annotations.Nullable
    public Music music() {
        return testMusic != null ? testMusic : music;
    }

    /** (The render test: every screen shows this song.) */
    public static volatile Music testMusic;

    /** Its cover as a texture (made on first asking, on the render thread), or null. */
    @org.jetbrains.annotations.Nullable
    public ResourceLocation cover() {
        Music m = music;
        if (m == null) {
            return null;
        }
        if (coverTexture == null && m.cover != null) {
            coverTexture = new com.example.skyblocks.client.SmoothTexture(m.cover);
            coverId = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "tv/cover_" + name + "_" + startGen);
            Minecraft.getInstance().getTextureManager().register(coverId, coverTexture);
        }
        return coverTexture == null ? null : coverId;
    }

    private void releaseCover() {
        if (coverId != null) {
            Minecraft.getInstance().getTextureManager().release(coverId); // (frees the picture too)
        } else if (music != null && music.cover != null) {
            music.cover.close();
            music.cover = null;
        }
        coverTexture = null;
        coverId = null;
    }

    private boolean hasSoundNow() {
        Decoder s = sound;
        return s != null && s.open && !live;
    }

    /** Goes somewhere - and says why in the log (to find what makes a song jump). */
    private void seekWhy(long us, String why, long clockUs) {
        SkyBlocksMod.LOGGER.info("Shadered+ television {}: going to {} ms ({}; its sound was at {} ms)", name, us / 1000, why, clockUs < 0 ? -1 : clockUs / 1000);
        seek(us);
    }

    private long clockForLog() {
        try {
            return audio.clock();
        } catch (Throwable t) {
            return -1;
        }
    }

    private void seek(long us) {
        Decoder p = picture, s = sound;
        if (p != null) {
            pictureGen = p.gen + 1;
            p.seek(us);
        }
        if (s != null) {
            soundGen = s.gen + 1;
            s.seek(us);
        }
        audio.flush();
        // (a picture not shown yet is kept for the screen, the one shown till the next comes: as it was - its buffer not
        // handed back to be written over)
        if (current != null && p != null && !(pending && waiting == current)) {
            p.spare.offer(current.rgba());
        }
        current = null;
        seekedAt = System.currentTimeMillis();
    }

    private synchronized void stopDecoders() {
        if (picture != null) {
            picture.close();
        }
        if (sound != null) {
            sound.close();
        }
        picture = null;
        sound = null;
        pictureGen = soundGen = 0;
        audio.flush();
    }

    synchronized void release() {
        released = true;
        stopDecoders();
        audio.release();
        Minecraft.getInstance().getTextureManager().release(textureId);
        releaseCover();
    }

}
