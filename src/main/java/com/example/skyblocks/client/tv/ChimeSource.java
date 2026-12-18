package com.example.skyblocks.client.tv;

import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.chimes.ChimeSong;
import com.example.skyblocks.chimes.Midi;
import com.example.skyblocks.chimes.Transcriber;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A link (or a file) turned into a song for the wind chimes, on a thread of its own: a MIDI file's notes as they are, or
 * any other song - YouTube, YouTube Music, Spotify, a link to a sound file, a file on this computer - its sound read the
 * way the television reads it, then its notes found (Transcriber).
 */
public final class ChimeSource {
    /** The longest song turned into notes (ms): any more is left off. */
    public static final long MAX_MS = 10 * 60 * 1000;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build();
    private static final String AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36";

    /** How it's going: what it's doing (shown), how far (0 .. 1), and - at its end - the song and its name, or what went wrong. */
    public static final class Job {
        public volatile String doing = "Finding the song...";
        public volatile double progress;
        public volatile ChimeSong song;
        public volatile String title = "";
        public volatile String error;
        public volatile boolean done, cancelled;
    }

    private ChimeSource() {}

    public static Job start(String link, Consumer<Job> whenDone) {
        Job job = new Job();
        Thread t = new Thread(() -> {
            try {
                convert(link.trim(), job);
            } catch (Throwable e) {
                SkyBlocksMod.LOGGER.warn("Shadered+ wind chimes: couldn't turn {} into notes", link, e);
                job.error = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            job.done = true;
            if (!job.cancelled) whenDone.accept(job);
        }, "Shadered+ wind chimes song");
        t.setDaemon(true);
        t.start();
        return job;
    }

    private static boolean midiName(String s) {
        String name = s.replaceAll("[?#].*$", "").toLowerCase(java.util.Locale.ROOT);
        return name.endsWith(".mid") || name.endsWith(".midi") || name.endsWith(".kar");
    }

    private static boolean looksLikePath(String s) {
        return s.matches("^[A-Za-z]:[\\\\/].*") || s.startsWith("/") || s.startsWith("\\\\") || s.startsWith("file:");
    }

    private static void convert(String src, Job job) throws Exception {
        if (src.isEmpty()) throw new Exception("no link given");
        // a file on this computer
        if (looksLikePath(src)) {
            Path file = Path.of(src.startsWith("file:") ? src.substring(5) : src);
            if (!Files.isRegularFile(file)) throw new Exception("that file isn't on this computer");
            job.title = file.getFileName().toString().replaceAll("\\.[A-Za-z0-9]+$", "");
            byte[] head = new byte[16];
            try (var in = Files.newInputStream(file)) {
                in.readNBytes(head, 0, 16);
            }
            if (midiName(src) || Midi.looksLike(head)) {
                job.doing = "Reading the MIDI file...";
                job.song = Midi.read(Files.readAllBytes(file));
                return;
            }
            transcribe(List.of(file.toAbsolutePath().toString()), new HashMap<>(), job);
            return;
        }
        String id = YouTube.id(src);
        if (id == null && !src.startsWith(Spotify.SEARCH) && !Playlist.is(src) && src.matches("(?i)^https?://.+")) {
            // a link to a file: a MIDI file read as it is - anything else is a sound file
            if (midiName(src)) {
                job.doing = "Downloading the MIDI file...";
                job.song = Midi.read(fetch(src, 8 << 20));
                job.title = name(src);
                return;
            }
            job.title = name(src);
            Map<String, String> opts = options();
            opts.put("user_agent", AGENT);
            transcribe(List.of(src), opts, job);
            return;
        }
        // YouTube, YouTube Music, Spotify (found on YouTube Music) - a playlist's first song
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
        if (st.live()) throw new Exception("a live stream can't be turned into notes");
        if (!st.title().isEmpty() && (job.title == null || job.title.isEmpty())) job.title = st.title();
        Map<String, String> opts = options();
        opts.put("user_agent", st.userAgent());
        opts.put(Decoder.JAVA_HTTP, st.userAgent());
        transcribe(st.audio(), opts, job);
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

    private static String name(String url) {
        String n = url.replaceAll("[?#].*$", "");
        n = n.substring(n.lastIndexOf('/') + 1);
        return java.net.URLDecoder.decode(n, java.nio.charset.StandardCharsets.UTF_8).replaceAll("\\.[A-Za-z0-9]+$", "");
    }

    private static byte[] fetch(String url, int max) throws Exception {
        HttpResponse<byte[]> r = HTTP.send(HttpRequest.newBuilder(URI.create(url)).header("User-Agent", AGENT).timeout(Duration.ofSeconds(30)).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        if (r.statusCode() / 100 != 2) throw new Exception("the link answered " + r.statusCode());
        if (r.body().length > max) throw new Exception("that file is too big");
        return r.body();
    }

    /** Its sound read through (as fast as it comes, not as it plays), a third of its samples kept (16 000 a second), then its notes found. */
    private static void transcribe(List<String> urls, Map<String, String> opts, Job job) throws Exception {
        if (urls.isEmpty()) throw new Exception("no sound to read in it");
        job.doing = "Listening to it...";
        Decoder d = new Decoder(urls, opts, false);
        d.start(0);
        float[] pcm = new float[Transcriber.RATE * 60];
        int n = 0;
        long lastUs = 0, quietSince = System.currentTimeMillis();
        try {
            while (!job.cancelled) {
                Decoder.Sound s = d.sounds.poll(200, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (s == null) {
                    if (d.failed && !d.open) throw new Exception(d.error.isEmpty() ? "it wouldn't open" : d.error);
                    if (d.ended && d.sounds.isEmpty()) break;
                    if (System.currentTimeMillis() - quietSince > 45000) {
                        if (n > Transcriber.RATE * 10) break; // (stalled part way: what came is used)
                        throw new Exception("it stopped coming");
                    }
                    continue;
                }
                quietSince = System.currentTimeMillis();
                short[] x = s.samples();
                // (48 000 a second to 16 000: each three averaged)
                int m = x.length / 3;
                if (n + m > pcm.length) pcm = java.util.Arrays.copyOf(pcm, Math.max(pcm.length * 2, n + m));
                for (int i = 0; i < m; i++) {
                    pcm[n++] = (x[3 * i] + x[3 * i + 1] + x[3 * i + 2]) / (3 * 32768.0F);
                }
                lastUs = s.us();
                long dur = d.durationUs;
                job.progress = dur > 0 ? 0.6 * Math.min(1.0, lastUs / (double) dur) : 0.3;
                job.doing = "Listening to it... " + lastUs / 60_000_000 + ":" + String.format("%02d", lastUs / 1_000_000 % 60);
                if (lastUs > MAX_MS * 1000) break;
            }
        } finally {
            d.close();
        }
        if (job.cancelled) return;
        if (n < Transcriber.RATE) throw new Exception("there was no sound in it");
        job.doing = "Finding its notes...";
        float[] all = java.util.Arrays.copyOf(pcm, n);
        job.song = Transcriber.notes(all, p -> job.progress = 0.6 + 0.4 * p);
        if (job.song.size() == 0) throw new Exception("no notes could be heard in it");
        SkyBlocksMod.LOGGER.info("Shadered+ wind chimes: {} turned into {} notes ({} s)", job.title, job.song.size(), n / Transcriber.RATE);
    }
}
