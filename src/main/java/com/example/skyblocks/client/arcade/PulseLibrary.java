package com.example.skyblocks.client.arcade;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pulse Rider's own memory, kept in config/skyblocks-pulse-rider.json: the songs you've ridden (the newest first) and
 * your best score on each, by mode and level.
 */
final class PulseLibrary {
    record Song(String title, String source) {}

    private static final int MAX = 40;
    private static final List<Song> SONGS = new ArrayList<>();
    private static final Map<String, Integer> BEST = new HashMap<>();
    private static boolean loaded;

    private PulseLibrary() {}

    private static Path file() {
        return net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("skyblocks-pulse-rider.json");
    }

    private static void ensure() {
        if (loaded) return;
        loaded = true;
        try {
            Path f = file();
            if (!Files.exists(f)) return;
            try (Reader r = Files.newBufferedReader(f)) {
                JsonObject root = new Gson().fromJson(r, JsonObject.class);
                if (root == null) return;
                if (root.has("songs")) {
                    for (var e : root.getAsJsonArray("songs")) {
                        JsonObject o = e.getAsJsonObject();
                        SONGS.add(new Song(o.get("title").getAsString(), o.get("source").getAsString()));
                    }
                }
                if (root.has("best")) {
                    for (var e : root.getAsJsonObject("best").entrySet()) BEST.put(e.getKey(), e.getValue().getAsInt());
                }
            }
        } catch (Exception e) {
            com.example.skyblocks.SkyBlocksMod.LOGGER.warn("Pulse Rider: couldn't read its songs: {}", e.toString());
        }
    }

    private static void save() {
        try {
            JsonObject root = new JsonObject();
            JsonArray a = new JsonArray();
            for (Song s : SONGS) {
                JsonObject o = new JsonObject();
                o.addProperty("title", s.title());
                o.addProperty("source", s.source());
                a.add(o);
            }
            root.add("songs", a);
            JsonObject b = new JsonObject();
            for (var e : BEST.entrySet()) b.addProperty(e.getKey(), e.getValue());
            root.add("best", b);
            try (Writer w = Files.newBufferedWriter(file())) {
                new GsonBuilder().setPrettyPrinting().create().toJson(root, w);
            }
        } catch (Exception e) {
            com.example.skyblocks.SkyBlocksMod.LOGGER.warn("Pulse Rider: couldn't save its songs: {}", e.toString());
        }
    }

    static List<Song> songs() {
        ensure();
        return List.copyOf(SONGS);
    }

    /** A song ridden: to the top of the list. */
    static void ridden(String title, String source) {
        ensure();
        if (source.startsWith("disc:")) return; // (the discs are always listed)
        SONGS.removeIf(s -> s.source().equals(source));
        SONGS.add(0, new Song(title.isBlank() ? source : title, source));
        while (SONGS.size() > MAX) SONGS.remove(SONGS.size() - 1);
        save();
    }

    static void forget(String source) {
        ensure();
        SONGS.removeIf(s -> s.source().equals(source));
        save();
    }

    private static String key(String source, int mode, int level) {
        return source + "|" + mode + "|" + level;
    }

    static int best(String source, int mode, int level) {
        ensure();
        return BEST.getOrDefault(key(source, mode, level), 0);
    }

    /** A score: kept if it's the best. True if it is. */
    static boolean score(String source, int mode, int level, int score) {
        ensure();
        String k = key(source, mode, level);
        if (score <= BEST.getOrDefault(k, 0)) return false;
        BEST.put(k, score);
        save();
        return true;
    }
}
