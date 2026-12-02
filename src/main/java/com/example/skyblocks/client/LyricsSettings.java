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
        FLOATING("Float", "The line in the air in front of whoever's playing, old lines drifting up"),
        WORLD("World", "Each line stays in the world where it's sung, following whoever's playing a little behind - a trail of words as they walk"),
        KARAOKE("Karaoke", "A karaoke panel: the line fills in as it's sung, the next one under it"),
        SPIRAL("Spiral", "The words circle round whoever's playing"),
        STAGE("Stage", "Big words over their head, for everyone round to read"),
        SCREEN("Screen", "Your own song's words on your screen (others' over their heads)"),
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

    /** How the letters look: Minecraft's own (plain, bold, slanted, smooth, the enchanting table's) or a font of their own. */
    public enum Letters {
        PIXEL("Pixel", "minecraft:default", false, false), BOLD("Bold", "minecraft:default", true, false), SLANTED("Slanted", "minecraft:default", false, true),
        SMOOTH("Smooth", "minecraft:uniform", false, false), ROUNDED("Rounded", "skyblocks:lyrics_rounded", false, false),
        SPORTY("Sporty", "skyblocks:lyrics_sporty", false, false), CLASSIC("Classic", "skyblocks:lyrics_classic", false, false),
        ELEGANT("Elegant", "skyblocks:lyrics_elegant", false, false), TYPEWRITER("Typewriter", "skyblocks:lyrics_typewriter", false, false),
        SCRIPT("Script", "skyblocks:lyrics_script", false, false), HANDWRITTEN("Handwritten", "skyblocks:lyrics_handwritten", false, false),
        MARKER("Marker", "skyblocks:lyrics_marker", false, false), BUBBLY("Bubbly", "skyblocks:lyrics_bubbly", false, false),
        COMIC("Comic", "skyblocks:lyrics_comic", false, false), RETRO("Retro", "skyblocks:lyrics_retro", false, false),
        GROOVY("Groovy", "skyblocks:lyrics_groovy", false, false), NEON("Neon", "skyblocks:lyrics_neon", false, false),
        SHADED("Shaded 3D", "skyblocks:lyrics_shaded", false, false), SIGNAGE("Signage", "skyblocks:lyrics_signage", false, false),
        RACER("Racer", "skyblocks:lyrics_racer", false, false), STENCIL("Stencil", "skyblocks:lyrics_stencil", false, false),
        GLITCH("Glitch", "skyblocks:lyrics_glitch", false, false), ARCADE("Arcade", "skyblocks:lyrics_arcade", false, false),
        TERMINAL("Terminal", "skyblocks:lyrics_terminal", false, false), ROYAL("Royal", "skyblocks:lyrics_royal", false, false),
        GOTHIC("Gothic", "skyblocks:lyrics_gothic", false, false), HORROR("Horror", "skyblocks:lyrics_horror", false, false),
        ROUGH("Rough", "skyblocks:lyrics_rough", false, false), ENCHANTED("Enchanted", "minecraft:alt", false, false);

        public final String label;
        public final net.minecraft.network.chat.Style style;

        Letters(String label, String font, boolean bold, boolean italic) {
            this.label = label;
            this.style = net.minecraft.network.chat.Style.EMPTY.withFont(net.minecraft.resources.ResourceLocation.parse(font)).withBold(bold).withItalic(italic);
        }
    }

    public enum Colours {
        COVER("Song's"), RAINBOW("Rainbow"), WHITE("White"), CUSTOM("Picked");

        public final String label;

        Colours(String label) {
            this.label = label;
        }
    }

    public Style style = Style.FLOATING;
    public Animation animation = Animation.POP;
    public Colours colours = Colours.COVER;
    public Letters letters = Letters.PIXEL;
    /** Size (1: a name tag's), how far from them (blocks), how high (blocks, from their eyes), the colour picked (0-1 hue). */
    public float size = 0.8F, distance = 2.8F, height = 0.7F, hue = 0.75F;
    /** Karaoke's second colour, for the words still to sing (under 0.08: white, else a colour along the rest). */
    public float second = 0;

    /** Karaoke's second colour. */
    public int second() {
        return second < 0.08F ? 0xFFFFFF : net.minecraft.util.Mth.hsvToRgb((second - 0.08F) / 0.92F, 0.55F, 1.0F);
    }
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
            if (current.letters == null) current.letters = Letters.PIXEL;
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
