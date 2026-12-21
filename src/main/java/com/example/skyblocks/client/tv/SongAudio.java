package com.example.skyblocks.client.tv;

import com.example.skyblocks.SkyBlocksMod;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A song's whole sound, read from a link or a file on a thread of its own - YouTube, YouTube Music, Spotify (found on
 * YouTube Music), a playlist (its first song), a link to a sound file, a file on this computer - the way the wind chimes
 * read theirs (ChimeSource): 16-bit mono, 48 000 a second. For the arcade's Pulse Rider.
 */
public final class SongAudio {
    public static final int RATE = Decoder.RATE;
    /** The longest song read (seconds): any more is left off. */
    public static final int MAX_SECONDS = 10 * 60;

    /** How it's going: what it's doing (shown), how far (0 .. 1), and at its end the sound and its name, or what went wrong. */
    public static final class Job {
        public volatile String doing = "Finding the song...";
        public volatile double progress;
        public volatile short[] pcm;
        public volatile String title = "";
        public volatile String error;
        public volatile boolean done, cancelled;
    }

    private SongAudio() {}

    public static Job start(String source, Consumer<Job> whenDone) {
        Job job = new Job();
        Thread t = new Thread(() -> {
            try {
                read(source.trim(), job);
            } catch (Throwable e) {
                SkyBlocksMod.LOGGER.warn("Shadered+ Pulse Rider: couldn't read {}", source, e);
                job.error = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            job.done = true;
            if (!job.cancelled && whenDone != null) whenDone.accept(job);
        }, "Shadered+ Pulse Rider song");
        t.setDaemon(true);
        t.start();
        return job;
    }

    public static boolean looksLikePath(String s) {
        return s.matches("^[A-Za-z]:[\\\\/].*") || s.startsWith("/") || s.startsWith("\\\\") || s.startsWith("file:");
    }

    private static void read(String src, Job job) throws Exception {
        if (src.isEmpty()) throw new Exception("no link given");
        if (looksLikePath(src)) {
            Path file = Path.of(src.startsWith("file:") ? src.substring(5) : src);
            if (!Files.isRegularFile(file)) throw new Exception("that file isn't on this computer");
            job.title = file.getFileName().toString().replaceAll("\\.[A-Za-z0-9]+$", "");
            decode(List.of(file.toAbsolutePath().toString()), new HashMap<>(), job);
            return;
        }
        String id = YouTube.id(src);
        if (id == null && !src.startsWith(Spotify.SEARCH) && !Playlist.is(src) && src.matches("(?i)^https?://.+")) {
            // a link to a sound file
            String n = src.replaceAll("[?#].*$", "");
            n = n.substring(n.lastIndexOf('/') + 1);
            job.title = java.net.URLDecoder.decode(n, java.nio.charset.StandardCharsets.UTF_8).replaceAll("\\.[A-Za-z0-9]+$", "");
            Map<String, String> opts = options();
            opts.put("user_agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36");
            decode(List.of(src), opts, job);
            return;
        }
        String s = src;
        if (Playlist.is(s)) {
            Playlist.List2 l = Playlist.resolve(s);
            if (l.entries().isEmpty()) throw new Exception("that playlist is empty");
            int i = Playlist.index(l, false, 0, 0, 0);
            s = l.entries().get(i).source();
            job.title = l.entries().get(i).title();
        }
        if (s.startsWith(Spotify.SEARCH)) {
            job.title = Spotify.title(s);
            s = Spotify.find(s);
        }
        id = YouTube.id(s);
        if (id == null) throw new Exception("that isn't a link to a song");
        job.doing = "Opening it on YouTube...";
        YouTube.Streams st = YouTube.resolve(id);
        if (st.live()) throw new Exception("a live stream can't be ridden");
        if (!st.title().isEmpty() && (job.title == null || job.title.isEmpty())) job.title = st.title();
        Map<String, String> opts = options();
        opts.put("user_agent", st.userAgent());
        opts.put(Decoder.JAVA_HTTP, st.userAgent());
        decode(st.audio(), opts, job);
    }

    private static Map<String, String> options() {
        Map<String, String> opts = new HashMap<>();
        opts.put("reconnect", "1");
        opts.put("reconnect_streamed", "1");
        opts.put("reconnect_on_network_error", "1");
        opts.put("reconnect_delay_max", "5");
        opts.put("rw_timeout", "15000000");
        opts.put("icy", "0");
        return opts;
    }

    /** Its sound read through (as fast as it comes, not as it plays). */
    private static void decode(List<String> urls, Map<String, String> opts, Job job) throws Exception {
        if (urls.isEmpty()) throw new Exception("no sound to read in it");
        job.doing = "Downloading it...";
        Decoder d = new Decoder(urls, opts, false);
        d.start(0);
        short[] pcm = new short[RATE * 60];
        int n = 0;
        long quietSince = System.currentTimeMillis();
        try {
            while (!job.cancelled) {
                Decoder.Sound s = d.sounds.poll(200, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (s == null) {
                    if (d.failed && !d.open) throw new Exception(d.error.isEmpty() ? "it wouldn't open" : d.error);
                    if (d.ended && d.sounds.isEmpty()) break;
                    if (System.currentTimeMillis() - quietSince > 45000) {
                        if (n > RATE * 20) break; // (stalled part way: what came is used)
                        throw new Exception("it stopped coming");
                    }
                    continue;
                }
                quietSince = System.currentTimeMillis();
                short[] x = s.samples();
                if (n + x.length > pcm.length) pcm = java.util.Arrays.copyOf(pcm, Math.max(pcm.length * 2, n + x.length));
                System.arraycopy(x, 0, pcm, n, x.length);
                n += x.length;
                long dur = d.durationUs;
                job.progress = dur > 0 ? Math.min(1.0, s.us() / (double) dur) : 0.5;
                job.doing = "Downloading it... " + s.us() / 60_000_000 + ":" + String.format("%02d", s.us() / 1_000_000 % 60);
                if (n >= RATE * MAX_SECONDS) break;
            }
        } finally {
            d.close();
        }
        if (job.cancelled) return;
        if (n < RATE * 5) throw new Exception("there's too little sound in it");
        job.pcm = java.util.Arrays.copyOf(pcm, n);
    }
}
