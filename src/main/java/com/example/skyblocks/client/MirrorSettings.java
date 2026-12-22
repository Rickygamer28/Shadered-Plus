package com.example.skyblocks.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import net.neoforged.fml.loading.FMLPaths;

/**
 * The mirrors' settings, on this computer (config/skyblocks-mirrors.properties): the looks and the ways of saving work,
 * each on or off, and each mirror's own performance mode (High, Medium, Low) - a choice for how this computer draws it,
 * nothing to do with the world, so kept here, by world and the mirror's flat wall.
 */
public final class MirrorSettings {
    /** The looks (glass, glow) and the savings (each: picture the same; see MirrorRenderer). */
    public static final String[] OPTIONS = {"glass", "glow", "still", "hidden", "far_snapshot", "far_less"};
    private static final boolean[] ON = new boolean[OPTIONS.length];
    public static final int HIGH = 0, MEDIUM = 1, LOW = 2;
    private static final Map<String, Integer> MODES = new HashMap<>();
    private static boolean loaded;

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("skyblocks-mirrors.properties");
    }

    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        java.util.Arrays.fill(ON, true);
        String off = System.getenv("SKYBLOCKS_MIRROR_OFF"); // (the render test: compare with options off)
        if (off != null && !off.isBlank()) {
            for (int i = 0; i < OPTIONS.length; i++) {
                ON[i] = !java.util.Arrays.asList(off.split(",")).contains(OPTIONS[i]);
            }
            return;
        }
        Path f = file();
        if (!Files.exists(f)) {
            return;
        }
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(f)) {
            p.load(in);
        } catch (IOException | IllegalArgumentException e) {
            return;
        }
        for (int i = 0; i < OPTIONS.length; i++) {
            ON[i] = !"false".equalsIgnoreCase(p.getProperty(OPTIONS[i], "true").trim());
        }
        for (String k : p.stringPropertyNames()) {
            if (k.startsWith("mode.")) {
                try {
                    MODES.put(k.substring(5), Math.max(HIGH, Math.min(LOW, Integer.parseInt(p.getProperty(k).trim()))));
                } catch (NumberFormatException ignored) {
                    // (a bad line: left out)
                }
            }
        }
    }

    private static void save() {
        Properties p = new Properties();
        for (int i = 0; i < OPTIONS.length; i++) {
            p.setProperty(OPTIONS[i], Boolean.toString(ON[i]));
        }
        for (Map.Entry<String, Integer> e : MODES.entrySet()) {
            if (e.getValue() != HIGH) {
                p.setProperty("mode." + e.getKey(), Integer.toString(e.getValue()));
            }
        }
        try {
            Files.createDirectories(file().getParent());
            try (OutputStream out = Files.newOutputStream(file())) {
                p.store(out, "Shadered+ mirrors (this computer)");
            }
        } catch (IOException ignored) {
            // (not saved: kept for this session)
        }
    }

    public static boolean on(int i) {
        load();
        return ON[i];
    }

    public static void set(int i, boolean on) {
        load();
        ON[i] = on;
        save();
    }

    public static boolean glass() { return on(0); }
    public static boolean glow() { return on(1); }
    public static boolean still() { return on(2); }
    public static boolean hidden() { return on(3); }
    public static boolean farSnapshot() { return on(4); }
    public static boolean farLess() { return on(5); }

    /** A mirror's mode (key: its world and wall - MirrorRenderer.modeKey). */
    public static int mode(String key) {
        load();
        String all = System.getenv("SKYBLOCKS_MIRROR_MODE"); // (the render test: every mirror in one mode)
        if (all != null && !all.isBlank()) {
            try {
                return Math.max(HIGH, Math.min(LOW, Integer.parseInt(all.trim())));
            } catch (NumberFormatException ignored) {
                // (as saved)
            }
        }
        Integer m = MODES.get(key);
        return m == null ? HIGH : m;
    }

    public static void setMode(String key, int mode) {
        load();
        if (mode == HIGH) {
            MODES.remove(key);
        } else {
            MODES.put(key, mode);
        }
        save();
    }

    private MirrorSettings() {}
}
