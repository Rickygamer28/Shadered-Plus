package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.loading.FMLPaths;

/** How a pocket player's song words look to you (kept in config/shadered_plus_lyrics.json): chosen in LyricsSettingsScreen. */
public final class LyricsSettings {
    public enum Style {
        FLOATING("Floating", "The line in the air in front of whoever's playing, old lines drifting up"),
        KARAOKE("Karaoke", "A karaoke panel: the line fills in as it's sung, the next one under it"),
        SPIRAL("Spiral", "The words circle round whoever's playing"),
        STAGE("Stage", "Big words over their head, for everyone round to read"),
        SCREEN("On screen", "Your own song's words on your screen (others' over their heads)"),
        OFF("Off", "No words");

        public final String label, about;

        Style(String label, String about) {
            this.label = label;
            this.about = about;
        }
    }

    public enum Animation {
        FADE("Fade"), POP("Pop"), TYPEWRITER("Typewriter"), WAVE("Wave"), SLIDE("Slide"), BOUNCE("Bounce"), NONE("None");

        public final String label;

        Animation(String label) {
            this.label = label;
        }
    }

    public enum Colours {
        COVER("Song colours"), RAINBOW("Rainbow"), WHITE("White"), CUSTOM("Pick a colour");

        public final String label;

        Colours(String label) {
            this.label = label;
        }
    }

    public Style style = Style.FLOATING;
    public Animation animation = Animation.POP;
    public Colours colours = Colours.COVER;
    /** Size (1: a name tag's), how far from them (blocks), how high (blocks, from their eyes), the colour picked (0-1 hue). */
    public float size = 1.4F, distance = 2.2F, height = 0.3F, hue = 0.75F;
    /** Earlier or later than the song (ms). */
    public int offset;
    public boolean outline = true, background = false, next = true, others = true, title = true;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static LyricsSettings current;

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("shadered_plus_lyrics.json");
    }

    public static LyricsSettings get() {
        if (current == null) {
            try {
                Path f = file();
                current = Files.isRegularFile(f) ? GSON.fromJson(Files.readString(f), LyricsSettings.class) : null;
            } catch (Exception e) {
                SkyBlocksMod.LOGGER.warn("Shadered+: couldn't read the lyrics settings ({})", e.toString());
            }
            if (current == null) current = new LyricsSettings();
            if (current.style == null) current.style = Style.FLOATING;
            if (current.animation == null) current.animation = Animation.POP;
            if (current.colours == null) current.colours = Colours.COVER;
        }
        return current;
    }

    public static void save() {
        try {
            Files.writeString(file(), GSON.toJson(get()));
        } catch (Exception e) {
            SkyBlocksMod.LOGGER.warn("Shadered+: couldn't save the lyrics settings ({})", e.toString());
        }
    }

    public LyricsSettings copy() {
        return GSON.fromJson(GSON.toJson(this), LyricsSettings.class);
    }

    public static void set(LyricsSettings s) {
        current = s;
    }
}
