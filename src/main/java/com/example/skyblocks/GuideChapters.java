package com.example.skyblocks;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/**
 * Shadered+'s blocks, like with like: the creative tab's order and the guide book's chapters. (The structures - things
 * built of several blocks - are pages of their own in the guide, and in JEI.)
 */
public final class GuideChapters {
    public record Chapter(String id, ItemStack icon, List<ItemStack> items) {}

    private GuideChapters() {}

    @SafeVarargs
    private static Chapter of(String id, Supplier<? extends ItemLike>... items) {
        List<ItemStack> list = new ArrayList<>();
        for (Supplier<? extends ItemLike> i : items) {
            list.add(new ItemStack(i.get()));
        }
        return new Chapter(id, list.get(0).copy(), list);
    }

    /**
     * What's new since the last CurseForge upload: its own guide chapter (first), and its button by the Shadered+ creative tab.
     * Emptied with every upload (the version bump), then filled again as things are added.
     */
    @SuppressWarnings("unchecked")
    public static List<ItemStack> newest() {
        List<ItemStack> list = new ArrayList<>();
        for (Supplier<? extends ItemLike> i : new Supplier[] {ModItems.SKY_DOOR, ModItems.STARFALL_DOOR, ModItems.RIFT_DOOR, ModItems.ELSEWHERE_DOOR, ModItems.PORTAL_DOOR, ModItems.PAINTED_DOOR, ModItems.BLAST_DOOR, ModItems.IRIS_DOOR, ModItems.ENERGY_DOOR, ModItems.AIRLOCK_DOOR, ModItems.DISCO_DOOR, ModItems.CAT_DOOR, ModItems.ARCADE_DOOR, ModItems.WATERFALL_DOOR, ModItems.VINE_CURTAIN,
                ModItems.SKY_STUDIO, ModItems.SKY_BRUSH, ModItems.SKY_RIFT, ModItems.SKY_BEACON,
                ModItems.SKY_FOUNTAIN, ModItems.WATER_FOUNTAIN, ModItems.PLANET_GLOBE, ModItems.AURORA_CURTAIN, ModItems.SKY_CRYSTAL, ModItems.HEAT_WAND,
                ModItems.ZEN_SAND, ModItems.ZEN_RAKE, ModItems.ZEN_STONE, ModItems.BONSAI, ModItems.HOT_SPRING,
                ModItems.OIIA_CAT_SPAWN_EGG, ModItems.CAMERA, ModItems.PHOTO, ModItems.SMALL_PHOTO_FRAME, ModItems.MEDIUM_PHOTO_FRAME,
                ModItems.LARGE_PHOTO_FRAME, ModItems.CAT_BED, ModItems.CAT_BOWL, ModItems.SCRATCHING_POST, ModItems.CAT_TREE,
                ModItems.CARDBOARD_BOX, ModItems.CAT_FLAP, ModItems.YARN_BALL, ModItems.FEATHER_WAND, ModItems.LASER_POINTER, ModItems.GEODE_LAMP,
                ModItems.INFUSION_ALTAR, ModItems.SKY_LANTERN, ModItems.CAT_WINDOW_PERCH, ModItems.FERROFLUID, ModItems.SKY_CLOCK, ModItems.PRISM,
                ModItems.SKY_WAND, ModItems.RIFT_KNIFE, ModItems.BOTTOMLESS_PIT, ModItems.ROOM_WINDOW, ModItems.MOON_JAR, ModItems.SUN_JAR, ModItems.SPIN_PAD, ModItems.TIME_CRYSTAL, ModItems.ELEVATOR_BASE, ModItems.ELEVATOR_PANEL, ModItems.ELEVATOR_SENSOR, ModItems.HOURGLASS, ModItems.MAGIC_CHALK, ModItems.SONAR, ModItems.ECHO_FIELD, ModItems.PHASE_BLOCK,
                ModItems.INVERTED_FILTER, ModItems.POSTERIZE_FILTER, ModItems.GRAYSCALE_FILTER, ModItems.CHROMATIC_ABERRATION_FILTER, ModItems.BLUEPRINT_FILTER,
                ModItems.GAME_BOY_FILTER, ModItems.PIXEL_FILTER, ModItems.CROSS_STITCH_FILTER, ModItems.RED_FILTER, ModItems.SCREEN_FILTER, ModItems.TINT_FILTER, ModItems.SHADER_LIGHT,
                ModItems.POWER_CORE, ModItems.CORE_FRAME, ModItems.PARTICLE_ACCELERATOR, ModItems.ACCELERATOR_FRAME, ModItems.WEATHER_MACHINE,
                ModItems.WEATHER_MAST, ModItems.STAR_FORGE, ModItems.FORGE_FRAME, ModItems.STAR_GOLD_INGOT, ModItems.NEBULA_STEEL_INGOT,
                ModItems.TELEVISION, ModItems.REMOTE, ModItems.TABLET, ModItems.PROJECTOR, ModItems.TV_STAND, ModItems.TV_WALL_MOUNT, ModItems.BEAT_LAMP,
                ModItems.GAMING_MONITOR, ModItems.GAMING_PC, ModItems.GAMING_KEYBOARD, ModItems.GAMING_CHAIR,
                ModItems.BLANK_RECORD, ModItems.RECORD_LATHE, ModItems.TURNTABLE, ModItems.RECORD_CRATE, ModItems.POCKET_PLAYER}) {
            list.add(new ItemStack(i.get()));
        }
        return list;
    }

    public static List<Chapter> all() {
        List<Chapter> out = new ArrayList<>();
        List<ItemStack> fresh = newest();
        if (!fresh.isEmpty()) {
            out.add(new Chapter("new", fresh.get(0).copy(), fresh));
        }
        out.add(of("lights", ModItems.EFFECT_BLOCK, ModItems.EFFECT_GLASS, ModItems.NEON_SIGN, ModItems.LAVA_LAMP, ModItems.BIG_LAVA_LAMP,
                ModItems.LAVA_PILLAR, ModItems.PLASMA_BALL, ModItems.TESLA_COIL, ModItems.KALEIDOSCOPE, ModItems.HOLOGRAM_PROJECTOR,
                ModItems.GALAXY_PROJECTOR, ModItems.WEATHER_GLOBE, ModItems.NEON_TUBE, ModItems.GEODE_LAMP, ModItems.SKY_LANTERN, ModItems.SKY_CLOCK, ModItems.PRISM, ModItems.FERROFLUID,
                ModItems.AURORA_CURTAIN));
        out.add(of("music", ModItems.DISCO_BALL, ModItems.DANCE_FLOOR, ModItems.LASER_PROJECTOR, ModItems.FOG_MACHINE, ModItems.SPEAKER,
                ModItems.MUSIC_VISUALIZER, ModItems.MUSIC_BOX, ModItems.ARCADE, ModItems.BIG_SCREEN, ModItems.TELEVISION, ModItems.GAMING_MONITOR, ModItems.GAMING_PC, ModItems.GAMING_KEYBOARD, ModItems.GAMING_CHAIR, ModItems.BLANK_RECORD, ModItems.RECORD_LATHE, ModItems.TURNTABLE, ModItems.RECORD_CRATE, ModItems.TABLET, ModItems.POCKET_PLAYER, ModItems.REMOTE, ModItems.PROJECTOR, ModItems.TV_STAND, ModItems.TV_WALL_MOUNT, ModItems.BEAT_LAMP, ModItems.CLAW_MACHINE, ModItems.STAGE, ModItems.SPOTLIGHT, ModItems.BEAM_LIGHT));
        out.add(of("fire_water", ModItems.BRICK_HEARTH, ModItems.FIRE_TORNADO, ModItems.MAGMA_BASIN, ModItems.WATER_CAUSTICS,
                ModItems.RAIN_GLASS, ModItems.WATERFALL, ModItems.WATER_FOUNTAIN, ModItems.HEAT_WAND));
        out.add(of("aquariums", ModItems.AQUARIUM, ModItems.OCEAN_AQUARIUM, ModItems.DEEP_SEA_AQUARIUM, ModItems.REEF_AQUARIUM,
                ModItems.JUNGLE_AQUARIUM, ModItems.VANILLA_AQUARIUM, ModItems.VANILLA_OCEAN_AQUARIUM, ModItems.AQUARIUM_STAND,
                ModItems.AQUARIUM_LID, ModItems.FISHBOWL, ModItems.TALL_TANK, ModItems.SLIM_TANK, ModItems.JELLYFISH_TANK, ModItems.TERRARIUM));
        out.add(of("ponds", ModItems.KOI_POND, ModItems.VANILLA_KOI_POND, ModItems.POND_STEPPING_STONE, ModItems.POND_BRIDGE,
                ModItems.BAMBOO_SPOUT));
        out.add(of("space", ModItems.ORRERY, ModItems.PLANETARIUM, ModItems.BLACK_HOLE, ModItems.BIG_BLACK_HOLE, ModItems.SINGULARITY,
                ModItems.CONTAINMENT_FRAME, ModItems.PORT_FRAME, ModItems.DISPLAY_FRAME, ModItems.MONITOR_FRAME, ModItems.REDSTONE_FRAME, ModItems.CRAFTING_FRAME,
                ModItems.WHIRLPOOL, ModItems.TANK_FRAME, ModItems.TANK_GLASS, ModItems.POWER_CORE, ModItems.CORE_FRAME, ModItems.PLANET_GLOBE));
        out.add(of("machines", ModItems.STAR_FORGE, ModItems.FORGE_FRAME, ModItems.STAR_GOLD_INGOT, ModItems.NEBULA_STEEL_INGOT,
                ModItems.PARTICLE_ACCELERATOR, ModItems.ACCELERATOR_FRAME, ModItems.WEATHER_MACHINE, ModItems.WEATHER_MAST));
        out.add(of("mirrors", ModItems.MIRROR, ModItems.ROUND_MIRROR, ModItems.CRACKED_MIRROR, ModItems.VANITY_MIRROR,
                ModItems.INFINITY_MIRROR, ModItems.INFINITY_CUBE, ModItems.PORTAL_MIRROR, ModItems.LIGHT_BRIDGE_EMITTER, ModItems.LIGHT_BRIDGE_BENDER, ModItems.TELEPORT_PAD));
        List<ItemStack> toys = new ArrayList<>();
        for (var p : ModItems.PLUSHIES) {
            toys.add(new ItemStack(p.get()));
        }
        toys.add(new ItemStack(ModItems.TROPHY.get()));
        out.add(new Chapter("toys", toys.get(0).copy(), toys));
        out.add(of("garden", ModItems.ZEN_SAND, ModItems.ZEN_RAKE, ModItems.ZEN_STONE, ModItems.BONSAI, ModItems.HOT_SPRING));
        out.add(of("keepsakes", ModItems.CAMERA, ModItems.PHOTO, ModItems.SMALL_PHOTO_FRAME, ModItems.MEDIUM_PHOTO_FRAME, ModItems.LARGE_PHOTO_FRAME));
        out.add(of("infusion", ModItems.INFUSION_ALTAR));
        out.add(of("illusions", ModItems.SKY_WAND, ModItems.RIFT_KNIFE, ModItems.BOTTOMLESS_PIT, ModItems.ROOM_WINDOW, ModItems.MOON_JAR, ModItems.SUN_JAR, ModItems.SPIN_PAD, ModItems.TIME_CRYSTAL, ModItems.ELEVATOR_BASE, ModItems.ELEVATOR_PANEL, ModItems.ELEVATOR_SENSOR, ModItems.HOURGLASS, ModItems.MAGIC_CHALK, ModItems.SONAR, ModItems.ECHO_FIELD, ModItems.PHASE_BLOCK));
        out.add(of("doors", ModItems.SKY_DOOR, ModItems.STARFALL_DOOR, ModItems.RIFT_DOOR, ModItems.ELSEWHERE_DOOR, ModItems.PORTAL_DOOR, ModItems.PAINTED_DOOR, ModItems.BLAST_DOOR, ModItems.IRIS_DOOR, ModItems.ENERGY_DOOR, ModItems.AIRLOCK_DOOR, ModItems.DISCO_DOOR, ModItems.CAT_DOOR, ModItems.ARCADE_DOOR, ModItems.WATERFALL_DOOR, ModItems.VINE_CURTAIN));
        out.add(of("filters", ModItems.INVERTED_FILTER, ModItems.POSTERIZE_FILTER, ModItems.GRAYSCALE_FILTER, ModItems.CHROMATIC_ABERRATION_FILTER, ModItems.BLUEPRINT_FILTER,
                ModItems.GAME_BOY_FILTER, ModItems.PIXEL_FILTER, ModItems.CROSS_STITCH_FILTER, ModItems.RED_FILTER, ModItems.SCREEN_FILTER, ModItems.TINT_FILTER, ModItems.SHADER_LIGHT));
        out.add(of("cat", ModItems.OIIA_CAT_SPAWN_EGG, ModItems.OIIA_CAT, ModItems.CAT_BED, ModItems.CAT_BOWL, ModItems.SCRATCHING_POST, ModItems.CAT_TREE,
                ModItems.CARDBOARD_BOX, ModItems.CAT_FLAP, ModItems.CAT_WINDOW_PERCH, ModItems.YARN_BALL, ModItems.FEATHER_WAND, ModItems.LASER_POINTER));
        out.add(of("islands", ModItems.ISLAND_SCANNER, ModItems.ISLAND_PAINTING));
        out.add(of("sky_craft", ModItems.SKY_STUDIO, ModItems.SKY_BRUSH, ModItems.SKY_RIFT, ModItems.SKY_BEACON, ModItems.SKY_FOUNTAIN, ModItems.SKY_CRYSTAL));
        List<ItemStack> skies = SkyBlocksMod.skyStacks();
        out.add(new Chapter("skies", skies.isEmpty() ? new ItemStack(ModItems.GUIDE_BOOK.get()) : skies.get(0).copy(), skies));
        return out;
    }
}
