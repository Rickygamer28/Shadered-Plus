package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Only for the CI run (SKYBLOCKS_RENDER_TEST set): makes a flat world, builds the scene below (commands run as the
 * server), takes a screenshot from each spot and closes the game - so every build shows how the blocks really draw.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class RenderTest {
    /** (This spot: the power core's screen opened, once the player's been moved there.) */
    private static boolean coreUi;
    /** (This spot: the big spin pad's screen opened, by right-clicking it.) */
    private static boolean padUi, quarryUi, waveUi;
    private static boolean timeUi;
    /** (the elevators: which to send up to floor 3 at tick 40 - -1 all, -2 none; and its screen opened) */
    private static int elevCall = -2;
    private static boolean elevUi, elevPress, elevJump;
    private static double elevLastY;
    private static int elevDrops;

    static final boolean ON = System.getenv("SKYBLOCKS_RENDER_TEST") != null;
    /** The TV stress test (SKYBLOCKS_TV_STRESS=n): at the tablet spot, its video switched n times. */
    private static final int TV_STRESS = count(System.getenv("SKYBLOCKS_TV_STRESS"));

    private static int count(String s) {
        try {
            return s == null ? 0 : Math.max(0, Integer.parseInt(s.trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
    private static int tvSwitches;

    /** How long renderers under test took this spot (name -> calls, nanoseconds), logged with each shot. */
    private static final java.util.Map<String, long[]> TIMES = new java.util.TreeMap<>();

    /** A renderer under test took this long (from {@code started}, System.nanoTime) - only in the render test. */
    public static void time(String name, long started) {
        if (ON) {
            long[] t = TIMES.computeIfAbsent(name, k -> new long[2]);
            t[0]++;
            t[1] += System.nanoTime() - started;
        }
    }
    private static final String TAG = System.getenv().getOrDefault("SKYBLOCKS_RENDER_TEST", "x");
    private static int stage = 0;
    /** The first spot to shoot (SKYBLOCKS_RENDER_FROM: to shoot just the newest; the shots keep their numbers). */
    private static final int FROM = Math.max(0, parseInt(System.getenv("SKYBLOCKS_RENDER_FROM")));
    /** The last spot to shoot (SKYBLOCKS_RENDER_TO; 0 or none: to the end). */
    private static final int TO = parseInt(System.getenv("SKYBLOCKS_RENDER_TO"));

    /** How many spots this run goes up to. */
    private static int end() {
        return TO > 0 ? Math.min(TO + 1, spots().length) : spots().length;
    }

    private static int parseInt(String s) {
        try {
            return s == null ? 0 : Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
    private static int ticks = 0;

    private RenderTest() {}

    /** The scene: commands run once the world is there (the ground is at y -61, blocks stand at -60). */
    private static final String[] SCENE = {
            "setblock -6 -60 0 skyblocks:lava_lamp",
            "setblock -4 -60 0 skyblocks:fire_tornado",
            "setblock -2 -60 0 skyblocks:koi_pond",
            "setblock 0 -60 0 skyblocks:aquarium",
            "setblock 2 -60 0 skyblocks:jellyfish_tank",
            "setblock 4 -60 0 skyblocks:infinity_cube",
            "setblock 6 -60 0 skyblocks:dance_floor",
            // the new blocks, in a row of their own (closer up)
            "setblock -1 -60 4 skyblocks:plasma_ball",
            "setblock 1 -60 4 skyblocks:plasma_ball",
            "data merge block 1 -60 4 {colour: 3407871, rgb: 0b}",
            "fill -1 -60 8 0 -60 9 skyblocks:magma_basin",
            "setblock 2 -60 8 skyblocks:magma_basin",
            "data merge block 2 -60 8 {colour: 3381759, rgb: 0b}",
            "setblock -2 -60 12 skyblocks:black_hole",
            "setblock 2 -59 13 skyblocks:big_black_hole",
            "fill -4 -60 16 4 -57 16 minecraft:white_concrete",
            "fill -4 -60 15 4 -60 15 minecraft:red_concrete",
            "fill -4 -58 15 4 -58 15 minecraft:blue_concrete",
            // behind the big hole: a cat and one of Shadered's sky blocks (drawn in its own pass: they must still be bent)
            "setblock 2 -60 15 skyblocks:oiia_cat",
            "setblock 1 -59 15 shadered:space_block",
            // koi ponds (lilies open by day, closed at night; rain)
            "fill -6 -61 20 -3 -61 22 skyblocks:koi_pond",
            "fill 3 -61 20 6 -61 22 skyblocks:vanilla_koi_pond",
            // neon signs: the new letterings and glows (facing north, towards the camera)
            "fill -4 -58 26 4 -55 26 minecraft:black_concrete",
            "setblock -3 -57 25 skyblocks:neon_sign[facing=north]{text:\"Italic\",font:1,mode:8,colour:16728031,colour2:4176127,size:2}",
            "setblock 0 -57 25 skyblocks:neon_sign[facing=north]{text:\"BOLD\",font:2,mode:0,colour:4194047,size:2}",
            "setblock 3 -57 25 skyblocks:neon_sign[facing=north]{text:\"thin\",font:3,mode:7,colour:16760896,size:2}",
            "setblock -2 -56 25 skyblocks:neon_sign[facing=north]{text:\"WIDE\",font:4,mode:8,colour:65340,colour2:16711935,size:2}",
            "setblock 2 -56 25 skyblocks:neon_sign[facing=north]{text:\"NARROW\",font:5,mode:0,colour:16777215,size:2}",
            // hologram projectors: a player, a mob, an item
            "setblock -3 -60 31 skyblocks:hologram_projector[size=2]{mode:1,player:[I;1,2,3,4],playerName:\"Steve\"}",
            "setblock 0 -60 31 skyblocks:hologram_projector[size=2]{mode:2,mob:\"minecraft:fox\",colour:16752190}",
            "setblock 3 -60 31 skyblocks:hologram_projector[size=2]{mode:0,shown:{id:\"minecraft:diamond_sword\",count:1},colour:8453888}",
            "forceload add 1690 -10 1800 24",
            // a nether portal (given a Shadered sky at its spot: "portalsky"), past the aquarium rooms
            "fill 1793 -60 -7 1796 -56 -7 minecraft:obsidian",
            "fill 1794 -59 -7 1795 -57 -7 minecraft:nether_portal[axis=x]",
            // a room with a big aquarium (5 x 3 x 2): planks floor, a wall behind, a sea lantern over it (for the beams)
            "fill 1696 -61 -2 1708 -61 8 minecraft:spruce_planks",
            "fill 1696 -60 -2 1708 -53 -2 minecraft:white_concrete",
            "fill 1696 -60 -1 1696 -53 8 minecraft:white_concrete",
            "fill 1700 -60 0 1704 -58 1 skyblocks:aquarium",
            "setblock 1702 -54 0 minecraft:sea_lantern",
            // the same without a light over it (no beams there)
            "fill 1712 -60 0 1716 -58 1 skyblocks:aquarium",
            // a big ocean tank (8 x 4 x 5: its hills, the open sea, the side glass's mirror) and a big plain one, lit
            "fill 1722 -61 -2 1758 -61 12 minecraft:spruce_planks",
            "fill 1724 -60 0 1731 -57 4 skyblocks:ocean_aquarium",
            "setblock 1727 -53 2 minecraft:sea_lantern",
            "fill 1742 -60 0 1749 -57 4 skyblocks:aquarium",
            "setblock 1745 -53 2 minecraft:sea_lantern",
            // a big vanilla tank (lit) and a big deep sea tank
            "fill 1758 -61 -2 1790 -61 12 minecraft:spruce_planks",
            "fill 1760 -60 0 1767 -57 4 skyblocks:vanilla_aquarium",
            "setblock 1763 -53 2 minecraft:sea_lantern",
            "fill 1778 -60 0 1785 -57 4 skyblocks:deep_sea_aquarium",
            // walls to hide tanks behind (do they come back once seen past the wall's end?)
            "fill 1736 -61 13 1790 -61 22 minecraft:spruce_planks",
            "fill 1738 -60 15 1752 -50 15 minecraft:stone",
            // a tank up in the air, to look at its bottom from below (an aquarium and a vanilla one)
            "fill 1722 -55 17 1727 -54 20 skyblocks:aquarium",
            "fill 1730 -55 17 1735 -54 20 skyblocks:vanilla_aquarium",
            "fill 1755 -60 15 1772 -50 15 minecraft:stone",
            // the themed aquariums: 3 x 2 x 2 tanks
            "fill -5 -60 36 -3 -59 37 skyblocks:reef_aquarium",
            "fill 2 -60 36 4 -59 37 skyblocks:jungle_aquarium",
            // the small tanks: fishbowls (three sets of fish), a tall tank 3 high, slim tanks on a wall (2 x 2 and 1)
            "setblock -4 -60 42 skyblocks:fishbowl",
            "setblock -3 -60 42 skyblocks:fishbowl{variant:1}",
            "setblock -2 -60 42 skyblocks:fishbowl{variant:2}",
            "fill 0 -60 43 0 -58 43 skyblocks:tall_tank",
            "fill 2 -60 44 5 -57 44 minecraft:stone_bricks",
            "fill 2 -59 43 3 -58 43 skyblocks:slim_tank[facing=north]",
            "setblock 5 -59 43 skyblocks:slim_tank[facing=north]{variant:1}",
            // the mirrors: a round one, a cracked wall of them, a vanity mirror 3 x 2 (facing the camera, north)
            "setblock -9 -59 51 minecraft:stone_bricks",
            "setblock -9 -59 50 skyblocks:round_mirror[facing=north]",
            "fill -7 -60 50 -6 -59 50 skyblocks:cracked_mirror",
            "fill -4 -60 50 -2 -59 50 skyblocks:vanity_mirror",
            // two OIIA cats before it: seen in the mirror (posed on the graphics card there too), one glowing (its outline)
            "summon skyblocks:oiia_cat -1.7 -60 48.9 {NoAI:1b,Rotation:[30f,0f]}",
            "summon skyblocks:oiia_cat -4.3 -60 48.9 {NoAI:1b,Glowing:1b,Rotation:[-30f,0f]}",
            "setblock -5 -60 46 minecraft:red_concrete",
            "setblock -8 -60 47 minecraft:blue_concrete",
            // wider tall tanks: 2 x 2 (a reef) and 3 x 3 (jellyfish)
            "fill 2 -60 56 3 -59 57 skyblocks:tall_tank{variant:1}",
            "fill -3 -60 56 -1 -59 58 skyblocks:tall_tank{variant:1}",
            // past the biggest a tank gets: a row 5 x 2 (two 2 x 2 tanks, two single columns) and a column 10 high (8 + 2)
            "fill 6 -60 56 10 -60 57 skyblocks:tall_tank", "setblock -2 -60 -4 skyblocks:kaleidoscope", "fill 36 -60 -44 44 -52 -36 skyblocks:containment_frame hollow", "fill 37 -59 -44 43 -53 -44 air", "fill 37 -59 -36 43 -53 -36 air", "fill 36 -59 -43 36 -53 -37 air", "fill 44 -59 -43 44 -53 -37 air", "fill 37 -52 -43 43 -52 -37 air", "setblock 40 -56 -40 skyblocks:singularity{items:[{item:{id:\"minecraft:diamond\",count:1},count:2000000L},{item:{id:\"minecraft:grass_block\",count:1},count:9000L}],colour:16744272}", "fill 18 -60 -27 22 -56 -23 skyblocks:containment_frame hollow", "fill 19 -59 -27 21 -57 -27 air", "fill 19 -59 -23 21 -57 -23 air", "fill 18 -59 -26 18 -57 -24 air", "fill 22 -59 -26 22 -57 -24 air", "fill 19 -60 -26 21 -60 -24 air", "fill 19 -56 -26 21 -56 -24 air", "setblock 20 -58 -25 skyblocks:singularity{items:[{item:{id:\"minecraft:diamond\",count:1},count:250000L},{item:{id:\"minecraft:gold_ingot\",count:1},count:9000L},{item:{id:\"minecraft:emerald\",count:1},count:420L},{item:{id:\"minecraft:redstone\",count:1},count:3000L}],colour:16733695}", "setblock 20 -56 -23 skyblocks:display_frame", "fill 60 -60 -25 64 -56 -21 skyblocks:tank_frame hollow", "fill 61 -59 -25 63 -57 -25 skyblocks:tank_glass", "fill 61 -59 -21 63 -57 -21 skyblocks:tank_glass", "fill 60 -59 -24 60 -57 -22 skyblocks:tank_glass", "fill 64 -59 -24 64 -57 -22 skyblocks:tank_glass", "fill 61 -60 -24 63 -60 -22 skyblocks:tank_glass", "fill 61 -56 -24 63 -56 -22 skyblocks:tank_glass", "fill 61 -59 -24 63 -57 -22 air", "setblock 62 -58 -23 skyblocks:whirlpool{fluids:[{fluid:{id:\"minecraft:lava\",amount:1},amount:3600000L},{fluid:{id:\"minecraft:water\",amount:1},amount:5600000L}]}", "fill 57 -61 -18 59 -61 -17 minecraft:water", "fill 70 -46 -12 75 -46 -10 minecraft:barrier", "fill 80 -46 -15 82 -46 -13 minecraft:barrier", "fill 68 -60 -27 76 -52 -19 skyblocks:tank_frame hollow", "fill 69 -59 -27 75 -53 -27 minecraft:glass", "fill 69 -59 -19 75 -53 -19 minecraft:glass", "fill 68 -59 -26 68 -53 -20 minecraft:glass", "fill 76 -59 -26 76 -53 -20 minecraft:glass", "fill 69 -60 -26 75 -60 -20 minecraft:glass", "fill 69 -52 -26 75 -52 -20 minecraft:glass", "fill 69 -59 -26 75 -53 -20 air", "setblock 72 -56 -23 skyblocks:whirlpool{fluids:[{fluid:{id:\"minecraft:water\",amount:1},amount:150000000L},{fluid:{id:\"minecraft:lava\",amount:1},amount:90000000L}]}", "setblock 57 -60 -14 skyblocks:whirlpool{still:1b,fluids:[{fluid:{id:\"minecraft:lava\",amount:1},amount:500000L},{fluid:{id:\"minecraft:water\",amount:1},amount:700000L}]}", "setblock 58 -60 -14 skyblocks:whirlpool{drain:1b,fluids:[{fluid:{id:\"minecraft:water\",amount:1},amount:480000L},{fluid:{id:\"minecraft:lava\",amount:1},amount:240000L}]}", "setblock 19 -60 -23 skyblocks:port_frame[output=true]{filter:{id:\"minecraft:diamond\",count:1}}", "setblock 19 -60 -22 minecraft:chest", "setblock 21 -60 -23 skyblocks:redstone_frame", "setblock 21 -60 -22 minecraft:redstone_lamp", "setblock 22 -58 -23 skyblocks:monitor_frame{filter:{id:\"minecraft:gold_ingot\",count:1}}", "fill -6 -60 -4 -5 -59 -4 skyblocks:kaleidoscope", "fill -3 -60 -18 4 -55 -18 minecraft:stone", "fill 0 -60 -15 1 -58 -15 skyblocks:portal_mirror[facing=south,color=lime]", "fill 30 -60 -15 31 -58 -15 skyblocks:portal_mirror[facing=north,color=lime]", "fill -12 -60 -15 -11 -58 -15 skyblocks:portal_mirror[facing=south,color=orange]", "fill 84 -61 -32 94 -61 -16 minecraft:red_concrete", "fill 88 -60 -15 89 -58 -15 skyblocks:portal_mirror[facing=north,color=orange]", "fill 86 -60 -24 91 -57 -24 minecraft:gold_block", "setblock 88 -60 -19 minecraft:jack_o_lantern[facing=south]", "fill 29 -60 -20 32 -57 -20 minecraft:gold_block", "setblock 30 -60 -18 minecraft:jack_o_lantern[facing=south]", "setblock 31 -60 -17 minecraft:diamond_block", "setblock -3 -60 -4 skyblocks:kaleidoscope{palette:3,symmetry:4}", "setblock 3 -60 -3 skyblocks:singularity{items:[{item:{id:\"minecraft:diamond\",count:1},count:250000L},{item:{id:\"minecraft:gold_ingot\",count:1},count:9000L},{item:{id:\"minecraft:emerald\",count:1},count:420L}],colour:3847130}", "summon item_frame 1 -59 -4 {Facing:2,Fixed:1b,Item:{id:\"shadered:space_block\",count:1}}", "setblock -30 -60 10 skyblocks:planetarium{size:1}", "fill -32 -60 13 -29 -58 13 minecraft:stone_bricks", "fill 12 -60 56 12 -51 56 skyblocks:tall_tank",
            // tesla coils (two near each other), and a galaxy projector in a closed stone room
            "setblock 10 -60 -4 skyblocks:tesla_coil",
            "setblock 13 -60 -4 skyblocks:tesla_coil",
            "setblock 8 -60 -3 minecraft:iron_block",
            "setblock 15 -60 -3 minecraft:anvil",
            "setblock 11 -58 -3 minecraft:copper_block",
            "fill 10 -61 2 18 -55 10 minecraft:stone_bricks hollow",
            "fill 10 -60 2 18 -60 10 minecraft:oak_planks",
            "setblock 14 -59 6 skyblocks:galaxy_projector",
            // the solar systems: a brass orrery, a hologram planetarium
            "setblock -12 -60 4 skyblocks:orrery",
            "setblock -12 -60 10 skyblocks:planetarium",
            // effect blocks: a joined wall (the swirl), another (plasma), a floor (ripples), and every effect on its own
            "fill 24 -60 24 29 -57 24 skyblocks:effect_block{group:11L,anchor:6597069868996L,settings:{effect:0,count:3,speed:100,size:100,brightness:100,pixel:1b}}", "fill 31 -60 24 36 -57 24 skyblocks:effect_block{group:12L,anchor:8521215217604L,settings:{effect:6,count:5,speed:100,size:100,brightness:100,pixel:0b,colours:[I;16724838,16763904,3407769,3381759,11154431,0,0,0]}}", "fill 24 -61 16 29 -61 21 skyblocks:effect_block{group:13L,anchor:6597069836227L,settings:{effect:8,count:4,speed:100,size:100,brightness:100,pixel:0b,colours:[I;58879,7995647,16711850,1052736,0,0,0,0]}}", "setblock 24 -60 36 skyblocks:effect_block{group:100L,anchor:6597069918148L,settings:{effect:0,count:4,speed:100,size:100,brightness:100,pixel:1b,colours:[I;16728128,4243711,16764992,6356864,0,0,0,0]}}", "setblock 25 -60 36 skyblocks:effect_block{group:101L,anchor:6871947825092L,settings:{effect:1,count:4,speed:100,size:100,brightness:100,pixel:0b,colours:[I;16728128,4243711,16764992,6356864,0,0,0,0]}}", "setblock 26 -60 36 skyblocks:effect_block{group:102L,anchor:7146825732036L,settings:{effect:2,count:4,speed:100,size:100,brightness:100,pixel:0b,colours:[I;16728128,4243711,16764992,6356864,0,0,0,0]}}", "setblock 27 -60 36 skyblocks:effect_block{group:103L,anchor:7421703638980L,settings:{effect:3,count:4,speed:100,size:100,brightness:100,pixel:0b,colours:[I;16728128,4243711,16764992,6356864,0,0,0,0]}}", "setblock 28 -60 36 skyblocks:effect_block{group:104L,anchor:7696581545924L,settings:{effect:4,count:4,speed:100,size:100,brightness:100,pixel:0b,colours:[I;16728128,4243711,16764992,6356864,0,0,0,0]}}", "setblock 29 -60 36 skyblocks:effect_block{group:105L,anchor:7971459452868L,settings:{effect:5,count:4,speed:100,size:100,brightness:100,pixel:1b,colours:[I;16728128,4243711,16764992,6356864,0,0,0,0]}}", "setblock 30 -60 36 skyblocks:effect_block{group:106L,anchor:8246337359812L,settings:{effect:6,count:4,speed:100,size:100,brightness:100,pixel:0b,colours:[I;16728128,4243711,16764992,6356864,0,0,0,0]}}", "setblock 31 -60 36 skyblocks:effect_block{group:107L,anchor:8521215266756L,settings:{effect:7,count:4,speed:100,size:100,brightness:100,pixel:0b,colours:[I;16728128,4243711,16764992,6356864,0,0,0,0]}}", "setblock 32 -60 36 skyblocks:effect_block{group:108L,anchor:8796093173700L,settings:{effect:8,count:4,speed:100,size:100,brightness:100,pixel:0b,colours:[I;16728128,4243711,16764992,6356864,0,0,0,0]}}", "setblock 33 -60 36 skyblocks:effect_block{group:109L,anchor:9070971080644L,settings:{effect:9,count:4,speed:100,size:100,brightness:100,pixel:0b,colours:[I;16728128,4243711,16764992,6356864,0,0,0,0]}}", "setblock 34 -60 36 skyblocks:effect_block{group:110L,anchor:9345848987588L,settings:{effect:10,count:4,speed:100,size:100,brightness:100,pixel:0b,colours:[I;16728128,4243711,16764992,6356864,0,0,0,0]}}", "setblock 35 -60 36 skyblocks:effect_block{group:111L,anchor:9620726894532L,settings:{effect:11,count:4,speed:100,size:100,brightness:100,pixel:0b,colours:[I;16728128,4243711,16764992,6356864,0,0,0,0]}}",
            // a wall of the underwater sky, seen from the same spot turned two ways (the sky must stay put)
            "fill -20 -60 20 -17 -56 20 skyblocks:underwater_liquid", "fill -16 -60 20 -14 -56 20 skyblocks:aurora_liquid",
            // the arcade: a cabinet, painted ones beside it (yellow, blue, red), a wall of big screens over them
            "forceload add 262 -6 280 6",
            "setblock 270 -60 0 skyblocks:arcade[facing=north,half=lower]", "setblock 270 -59 0 skyblocks:arcade[facing=north,half=upper]",
            "setblock 272 -60 0 skyblocks:arcade[facing=north,half=lower,color=5]", "setblock 272 -59 0 skyblocks:arcade[facing=north,half=upper,color=5]",
            "setblock 273 -60 0 skyblocks:arcade[facing=north,half=lower,color=12]", "setblock 273 -59 0 skyblocks:arcade[facing=north,half=upper,color=12]",
            "setblock 268 -60 0 skyblocks:arcade[facing=north,half=lower,color=15]", "setblock 268 -59 0 skyblocks:arcade[facing=north,half=upper,color=15]",
            "fill 267 -57 1 274 -54 1 skyblocks:big_screen[facing=north]",
            // the garden: raked zen sand (lines, waves, a ring round stones), bonsais of each style, a sunken hot spring,
            // OIIA cats (standing, sitting), photos (on a wall, standing); a map table (and a big one of four) over built land
            "forceload add 320 -70 450 70",
            "forceload add 451 -20 500 20", // (the newest things, east of the rest)
            "fill 330 -61 0 336 -61 1 skyblocks:zen_sand[pattern=lines_x]", "fill 330 -61 5 336 -61 6 skyblocks:zen_sand[pattern=waves_x]",
            "fill 330 -61 2 331 -61 4 skyblocks:zen_sand[pattern=lines_z]", "fill 335 -61 2 336 -61 4 skyblocks:zen_sand[pattern=waves_z]",
            "setblock 332 -61 2 skyblocks:zen_sand[pattern=ring_nw]", "setblock 333 -61 2 skyblocks:zen_sand[pattern=ring_n]",
            "setblock 334 -61 2 skyblocks:zen_sand[pattern=ring_ne]", "setblock 332 -61 3 skyblocks:zen_sand[pattern=ring_w]",
            "setblock 333 -61 3 skyblocks:zen_sand[pattern=ring]", "setblock 334 -61 3 skyblocks:zen_sand[pattern=ring_e]",
            "setblock 332 -61 4 skyblocks:zen_sand[pattern=ring_sw]", "setblock 333 -61 4 skyblocks:zen_sand[pattern=ring_s]",
            "setblock 334 -61 4 skyblocks:zen_sand[pattern=ring_se]", "setblock 333 -60 3 skyblocks:zen_stone[rocks=2]",
            "setblock 330 -60 6 skyblocks:zen_stone[rocks=1]", "setblock 336 -60 0 skyblocks:zen_stone[rocks=0]",
            "setblock 330 -60 9 skyblocks:bonsai[kind=oak,age=4,style=upright,facing=north]",
            "setblock 332 -60 9 skyblocks:bonsai[kind=cherry,age=4,style=cascade,facing=north]",
            "setblock 334 -60 9 skyblocks:bonsai[kind=azalea,age=4,style=clouds,facing=north]",
            "setblock 336 -60 9 skyblocks:bonsai[kind=spruce,age=3,style=windswept,facing=north]",
            "setblock 338 -60 9 skyblocks:bonsai[kind=birch,age=4,style=round,facing=north]",
            "setblock 340 -60 9 skyblocks:bonsai[kind=jungle,age=1,style=upright,facing=north]",
            "setblock 330 -60 12 skyblocks:bonsai[kind=oak,age=4,style=natural,facing=north]",
            "setblock 332 -60 12 skyblocks:bonsai[kind=cherry,age=4,style=natural,facing=north]",
            "setblock 334 -60 12 skyblocks:bonsai[kind=spruce,age=4,style=natural,facing=north]",
            "setblock 336 -60 12 skyblocks:bonsai[kind=azalea,age=4,style=natural,facing=north]",
            "setblock 338 -60 12 skyblocks:bonsai[kind=dark_oak,age=3,style=natural,facing=north]",
            "setblock 342 -61 0 skyblocks:hot_spring[east=true,south=true]", "setblock 343 -61 0 skyblocks:hot_spring[east=true,west=true,south=true]",
            "setblock 344 -61 0 skyblocks:hot_spring[west=true,south=true]", "setblock 342 -61 1 skyblocks:hot_spring[east=true,north=true]",
            "setblock 343 -61 1 skyblocks:hot_spring[east=true,west=true,north=true]", "setblock 344 -61 1 skyblocks:hot_spring[west=true,north=true]",
            "summon skyblocks:oiia_cat 338.5 -60 3.5 {NoAI:1b,Rotation:[180f,0f]}", "summon skyblocks:oiia_cat 339.7 -60 4.6 {NoAI:1b,Sitting:1b,Rotation:[150f,0f]}",
            "fill 344 -60 10 349 -57 10 minecraft:stone_bricks", "#photo 345 -59 9 north false", "#photo 348 -60 8 north true",
            "fill 352 -60 12 362 -56 12 minecraft:stone_bricks", "#photo 354 -58 11 north false medium", "#photo 359 -58 11 north false large",
            "#photo 353 -60 8 north true medium", "#photo 357 -60 8 north true large",
            // the cat's things, a cat at each: napping in its bed, scratching, eating, in a box, up its tree; a cat flap; yarn; a named cat
            "setblock 370 -60 2 skyblocks:cat_bed[facing=south,color=light_blue]", "setblock 373 -60 2 skyblocks:scratching_post",
            "setblock 376 -60 2 skyblocks:cat_bowl[food=3,color=pink]", "setblock 379 -60 2 skyblocks:cardboard_box",
            "setblock 382 -60 2 skyblocks:cat_tree[facing=south,half=lower]", "setblock 382 -59 2 skyblocks:cat_tree[facing=south,half=upper]",
            "fill 385 -60 1 389 -58 1 minecraft:stone_bricks", "setblock 387 -60 1 skyblocks:cat_flap[facing=south,open=true]{material:{Name:\"minecraft:stone_bricks\"}}",
            "setblock 388 -60 4 skyblocks:cat_flap[facing=south]", "setblock 389 -60 4 skyblocks:cat_bowl", "setblock 390 -60 4 skyblocks:cat_bed",
            "summon skyblocks:oiia_cat 370.5 -59.8 2.5 {NoAI:1b,Owner:[I;1,2,3,4],Mood:1b,Rotation:[20f,0f]}",
            "summon skyblocks:oiia_cat 373.5 -60 3.15 {NoAI:1b,Owner:[I;1,2,3,4],Mood:3b,CollarColor:4b,Rotation:[180f,0f]}",
            "summon skyblocks:oiia_cat 376.5 -60 3.2 {NoAI:1b,Owner:[I;1,2,3,4],Mood:4b,CollarColor:5b,Rotation:[180f,0f]}",
            "summon skyblocks:oiia_cat 379.5 -59.94 2.5 {NoAI:1b,Owner:[I;1,2,3,4],Mood:5b,CollarColor:10b,Rotation:[10f,0f]}",
            "summon skyblocks:oiia_cat 382.5 -58.12 2.5 {NoAI:1b,Owner:[I;1,2,3,4],Mood:6b,CollarColor:1b,Rotation:[0f,0f]}",
            "summon skyblocks:oiia_cat 374.5 -60 5.5 {NoAI:1b,Owner:[I;1,2,3,4],CollarColor:11b,CustomName:'\"Mochi\"',Rotation:[15f,0f]}",
            "summon skyblocks:yarn_ball 371.6 -60 4.6",
            // crystal geode lamps in a stone room (rainbow, amethyst)
            "fill 393 -61 -4 401 -55 4 minecraft:smooth_stone hollow", "fill 397 -60 4 397 -59 4 minecraft:air",
            "setblock 395 -60 0 skyblocks:geode_lamp[crystal=4]", "setblock 399 -60 -1 skyblocks:geode_lamp[crystal=0]",
            // infusion altars holding shader-painted swords (galaxy blade, magma hilt; holo foil / aurora), and one dropped
            "setblock 404 -60 0 skyblocks:infusion_altar{item:{id:\"minecraft:diamond_sword\",count:1,components:{\"skyblocks:shader_paint\":{w:16,h:16,pixels:[B;0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b]}}}}",
            "setblock 407 -60 0 skyblocks:infusion_altar{item:{id:\"minecraft:netherite_sword\",count:1,components:{\"skyblocks:shader_paint\":{w:16,h:16,pixels:[B;0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,0b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,0b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b]}}}}",
            "setblock 410 -60 0 skyblocks:infusion_altar{item:{id:\"minecraft:diamond_sword\",count:1,components:{\"skyblocks:shader_paint\":{w:16,h:16,pixels:[B;0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,42b,42b,42b,42b,42b,42b,42b,0b,0b,0b,0b,0b,0b,0b,0b,42b,42b,42b,42b,42b,42b,42b,0b,0b,0b,0b,0b,0b,0b,0b,42b,42b,42b,42b,42b,42b,42b,0b,0b,0b,0b,0b,0b,0b,0b,0b,42b,42b,42b,42b,42b,42b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,42b,42b,42b,42b,42b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,42b,42b,42b,42b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b]}}}}",
            "setblock 413 -60 0 skyblocks:infusion_altar{item:{id:\"minecraft:diamond_sword\",count:1,components:{\"skyblocks:shader_paint\":{w:16,h:16,pixels:[B;0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,39b,39b,39b,39b,39b,39b,39b,0b,0b,0b,0b,0b,0b,0b,0b,39b,39b,39b,39b,39b,39b,39b,0b,0b,0b,0b,0b,0b,0b,0b,39b,39b,39b,39b,39b,39b,39b,0b,0b,0b,0b,0b,0b,0b,0b,0b,39b,39b,39b,39b,39b,39b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,39b,39b,39b,39b,39b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,39b,39b,39b,39b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b]}}}}",
            "summon item 405.5 -60 2 {Item:{id:\"minecraft:diamond_sword\",count:1,components:{\"skyblocks:shader_paint\":{w:16,h:16,pixels:[B;0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b]}}},PickupDelay:32767s,Age:-32768s}",
            // armour painted with skies, worn by armour stands; an altar with a chestplate (its editor opened as worn below)
            armourStandA(), armourStandB(), armourAltar(),
            // the cat things, remodelled: a bed, posts (new, worn, frayed), a tree, bowls (full, a little), a box, flaps
            "setblock 425 -60 0 skyblocks:cat_bed[color=purple,facing=south]", "setblock 427 -60 0 skyblocks:scratching_post[wear=0]",
            "setblock 428 -60 0 skyblocks:scratching_post[wear=1]", "setblock 429 -60 0 skyblocks:scratching_post[wear=2]",
            "setblock 431 -60 0 skyblocks:cat_tree[facing=south,half=lower]", "setblock 431 -59 0 skyblocks:cat_tree[facing=south,half=upper]",
            "setblock 433 -60 0 skyblocks:cat_bowl[food=4]", "setblock 434 -60 0 skyblocks:cat_bowl[food=1,color=lime]", "setblock 436 -60 0 skyblocks:cardboard_box",
            "fill 438 -60 -1 440 -59 -1 minecraft:stone_bricks", "setblock 438 -60 -1 skyblocks:cat_flap[facing=south,open=true]{material:{Name:\"minecraft:stone_bricks\"}}",
            "setblock 440 -60 -1 skyblocks:cat_flap[facing=south]",
            // two cats together: one grooming the other, two touching noses, two asleep in one bed
            "summon skyblocks:oiia_cat 443.1 -60 1.5 {NoAI:1b,Owner:[I;1,2,3,4],Mood:7b,CollarColor:3b,Rotation:[-90f,0f]}",
            "summon skyblocks:oiia_cat 443.9 -60 1.5 {NoAI:1b,Owner:[I;1,2,3,4],Mood:8b,CollarColor:6b,Rotation:[90f,0f]}",
            "summon skyblocks:oiia_cat 446.1 -60 1.5 {NoAI:1b,Owner:[I;1,2,3,4],Mood:9b,CollarColor:5b,Rotation:[-90f,0f]}",
            "summon skyblocks:oiia_cat 446.85 -60 1.5 {NoAI:1b,Owner:[I;1,2,3,4],Mood:9b,CollarColor:14b,Rotation:[90f,0f]}",
            "setblock 449 -60 1 skyblocks:cat_bed[color=pink,facing=south]",
            "summon skyblocks:oiia_cat 449.31 -59.81 1.5 {NoAI:1b,Owner:[I;1,2,3,4],Mood:1b,CollarColor:11b,Rotation:[0f,0f]}",
            "summon skyblocks:oiia_cat 449.69 -59.81 1.5 {NoAI:1b,Owner:[I;1,2,3,4],Mood:1b,CollarColor:1b,Rotation:[180f,0f]}",
            // sky lanterns in a dark stone room: golden hour and underwater standing, a nebula hanging from the ceiling
            "fill 452 -61 -4 460 -55 4 minecraft:smooth_stone hollow", "fill 456 -60 4 456 -59 4 minecraft:air",
            "setblock 454 -60 -1 skyblocks:sky_lantern{sky:\"SKYBLOCKS_GOLDEN_HOUR\",pass:\"NORMAL\"}",
            "setblock 458 -60 -1 skyblocks:sky_lantern{sky:\"SKYBLOCKS_UNDERWATER\",pass:\"NORMAL\"}",
            "setblock 456 -56 1 skyblocks:sky_lantern[hanging=true]{sky:\"SKYBLOCKS_NEBULA\",pass:\"NORMAL\"}",
            // a cat in its window perch looking out (butterflies outside); a cat by a koi pond; ferrofluid with redstone and
            // without; a sky clock on a wall; a prism in the sun
            "fill 463 -60 -1 466 -58 -1 minecraft:glass", "setblock 464 -59 0 skyblocks:cat_window_perch[facing=south]",
            "summon skyblocks:oiia_cat 464.5 -58.725 0.344 {NoAI:1b,Owner:[I;1,2,3,4],Mood:10b,CollarColor:4b,Rotation:[180f,0f]}",
            "fill 468 -61 0 469 -61 1 skyblocks:koi_pond", "summon skyblocks:oiia_cat 470.4 -60 0.9 {NoAI:1b,Mood:11b,CollarColor:9b,Rotation:[90f,0f]}",
            "setblock 473 -60 0 skyblocks:ferrofluid", "setblock 473 -60 -1 minecraft:redstone_block", "setblock 475 -60 0 skyblocks:ferrofluid",
            "fill 477 -60 -1 479 -58 -1 minecraft:stone_bricks", "setblock 478 -59 0 skyblocks:sky_clock[facing=south]",
            "setblock 482 -60 0 skyblocks:prism",
            // the cats' animations, held still: the walk and the gallop through their strides, a jump going up and coming
            // down, the stretch on waking, sat
            "summon skyblocks:oiia_cat 486.0 -60 0.5 {NoAI:1b,CustomName:'\"anim:walk:0\"',Rotation:[-90f,0f]}",
            "summon skyblocks:oiia_cat 487.4 -60 0.5 {NoAI:1b,CustomName:'\"anim:walk:0.25\"',Rotation:[-90f,0f]}",
            "summon skyblocks:oiia_cat 488.8 -60 0.5 {NoAI:1b,CustomName:'\"anim:walk:0.5\"',Rotation:[-90f,0f]}",
            "summon skyblocks:oiia_cat 490.2 -60 0.5 {NoAI:1b,CustomName:'\"anim:walk:0.75\"',Rotation:[-90f,0f]}",
            "summon skyblocks:oiia_cat 491.6 -60 0.5 {NoAI:1b,CustomName:'\"anim:gallop:0\"',Rotation:[-90f,0f]}",
            "summon skyblocks:oiia_cat 493.0 -60 0.5 {NoAI:1b,CustomName:'\"anim:gallop:0.25\"',Rotation:[-90f,0f]}",
            "summon skyblocks:oiia_cat 494.4 -60 0.5 {NoAI:1b,CustomName:'\"anim:gallop:0.5\"',Rotation:[-90f,0f]}",
            "summon skyblocks:oiia_cat 495.8 -60 0.5 {NoAI:1b,CustomName:'\"anim:gallop:0.75\"',Rotation:[-90f,0f]}",
            "summon skyblocks:oiia_cat 486.0 -59.4 4.5 {NoAI:1b,NoGravity:1b,CustomName:'\"anim:up\"',Rotation:[-90f,0f]}",
            "summon skyblocks:oiia_cat 487.4 -59.4 4.5 {NoAI:1b,NoGravity:1b,CustomName:'\"anim:down\"',Rotation:[-90f,0f]}",
            "summon skyblocks:oiia_cat 488.8 -60 4.5 {NoAI:1b,NoGravity:1b,CustomName:'\"anim:stretch:0.3\"',Rotation:[-90f,0f]}",
            "summon skyblocks:oiia_cat 490.2 -60 4.5 {NoAI:1b,NoGravity:1b,CustomName:'\"anim:stretch:0.75\"',Rotation:[-90f,0f]}",
            "summon skyblocks:oiia_cat 491.6 -60 4.5 {NoAI:1b,NoGravity:1b,CustomName:'\"anim:sit\"',Rotation:[-90f,0f]}",
            // rifts and illusions: a bottomless pit (three by three); a wall of room windows (the top row's lights on);
            // the moon in a jar; a dark fountain; a cat on a spin pad; lines of sky in the air; see-through sky paint
            "forceload add 497 -20 560 20",
            "fill 500 -61 -2 502 -61 0 skyblocks:bottomless_pit",
            "fill 505 -61 -1 510 -58 -1 minecraft:bricks", "fill 506 -60 -1 509 -60 -1 skyblocks:room_window[facing=south]",
            "fill 506 -59 -1 509 -59 -1 skyblocks:room_window[facing=south,lights=1]",
            "setblock 513 -60 0 skyblocks:moon_jar[moon=true]",
            "setblock 518 -60 0 skyblocks:dark_fountain",
            "summon minecraft:pig 518.5 -60 0.5 {CustomName:'\"fountain_rider\"',PersistenceRequired:1b}",
            "effect give @e[type=minecraft:pig,name=fountain_rider] minecraft:slowness 20 255 true",
            "setblock 524 -60 0 skyblocks:spin_pad",
            "summon skyblocks:oiia_cat 524.5 -59.75 0.5 {NoAI:1b,Owner:[I;1,2,3,4],CollarColor:14b,Rotation:[180f,0f]}",
            "summon skyblocks:sky_trail 529.5 -58.6 0 {sky:\"SKYBLOCKS_SYNTHWAVE\",pass:\"NORMAL\",keep:1b,points:[I;0,1051931443,0,958945824,1052063094,0,984066349,1052453791,0,999063318,1053090900,0,1009052583,1053953832,0,1017057973,1055014715,0,1023893230,1056239307,0,1028858678,1057276359,0,1033525221,1057991126,0,1037476098,1058723220,0,1041194025,1059449030,0,1043941734,1060145104,0,1047062278,1060788858,0,1049554021,1061359242,0,1051446412,1061837334,0,1053474269,1062206852,0,1055611082,1062454558,0,1057395535,1062570543,0,1058525720,1062548395,0,1059660398,1062385240,0,1060780776,1062081659,0,1061867701,1061641488,0,1062902114,1061071519,0,1063865495,1060381111,0,1064740300,1059581730,0,1065431797,1058686440,0,1065757285,1057709371,0,1066017091,1056365749,0,1066206289,1054172435,0,1066321274,1051902549,0,1066359849,1049582633,0,1066321274,1045897402,0,1066206289,1041195380,0,1066017091,1032848978,0,1065757285,985209180,0,1065431797,-1115159886,0,1064740300,-1106763205,0,1063865495,-1102392474,0,1062902114,-1098512862,0,1061867701,-1096422885,0,1060780776,-1094377800,0,1059660398,-1092374569,0,1058525720,-1090464592,0,1057395535,-1089500576,0,1055611082,-1088554161,0,1053474269,-1087625606,0,1051446412,-1086716210,0,1049554021,-1085828426,0,1047062278,-1084965906,0,1043941734,-1084133468,0,1041194025,-1083336997,0,1037476098,-1082583270,0,1033525221,-1082005083,0,1028858678,-1081682336,0,1023893230,-1081392582,0,1017057973,-1081139683,0,1009052583,-1080927237,0,999063318,-1080758421,0,984066349,-1080635860,0,958945824,-1080561515,0,0,-1080536596,0,-1188537824,-1080561515,0,-1163417299,-1080635860,0,-1148420330,-1080758421,0,-1138431065,-1080927237,0,-1130425675,-1081139683,0,-1123590418,-1081392582,0,-1118624970,-1081682336,0,-1113958427,-1082005083,0,-1110007550,-1082583270,0,-1106289623,-1083336997,0,-1103541914,-1084133468,0,-1100421370,-1084965906,0,-1097929627,-1085828426,0,-1096037236,-1086716210,0,-1094009379,-1087625606,0,-1091872566,-1088554161,0,-1090088113,-1089500576,0,-1088957928,-1090464592,0,-1087823250,-1092374569,0,-1086702872,-1094377800,0,-1085615947,-1096422885,0,-1084581534,-1098512862,0,-1083618153,-1102392474,0,-1082743348,-1106763205,0,-1082051851,-1115159886,0,-1081726363,985209180,0,-1081466557,1032848978,0,-1081277359,1041195380,0,-1081162374,1045897402,0,-1081123799,1049582633,0,-1081162374,1051902549,0,-1081277359,1054172435,0,-1081466557,1056365749,0,-1081726363,1057709371,0,-1082051851,1058686440,0,-1082743348,1059581730,0,-1083618153,1060381111,0,-1084581534,1061071519,0,-1085615947,1061641488,0,-1086702872,1062081659,0,-1087823250,1062385240,0,-1088957928,1062548395,0,-1090088113,1062570543,0,-1091872566,1062454558,0,-1094009379,1062206852,0,-1096037236,1061837334,0,-1097929627,1061359242,0,-1100421370,1060788858,0,-1103541914,1060145104,0,-1106289623,1059449030,0,-1110007550,1058723220,0,-1113958427,1057991126,0,-1118624970,1057276359,0,-1123590418,1056239307,0,-1130425675,1055014715,0,-1138431065,1053953832,0,-1148420330,1053090900,0,-1163417299,1052453791,0,-1188537824,1052063094,0,-2147483648,1051931443,0]}",
            "summon skyblocks:sky_trail 531.5 -60 0 {sky:\"SPACE\",pass:\"NORMAL\",keep:1b,points:[I;1050253722,0,0,1050374336,1015280545,1025386687,1050325683,1023669153,1033895403,1050102190,1027992946,1039228550,1049701284,1032057761,1042343143,1049123530,1034219657,1044899256,1048169435,1036381554,1047328486,1046335765,1038543450,1049079859,1044190557,1040446369,1050097716,1041760564,1041527317,1050984292,1037969555,1042608265,1051719728,1032177588,1043689214,1052286240,1017169040,1044770162,1052668496,-1125867642,1045851110,1052853964,-1113803779,1046932058,1052833216,-1107269878,1048013006,1052600178,-1104027359,1048834977,1052152331,-1100879203,1049375451,1051490853,-1098394880,1049915925,1050620696,-1096999695,1050456399,1049550591,-1095734669,1050996873,1048009996,-1094625068,1051537348,1045151958,-1093694147,1052077822,1041990005,-1092962682,1052618296,1036951374,-1092448552,1053158770,1027590431,-1092166346,1053699244,-1139029565,-1092127035,1054239718,-1115052476,-1092337690,1054780192,-1107272891,-1092801268,1055320666,-1103407393,-1093516459,1055861140,-1099643933,-1094477617,1056401614,-1097478048,-1095674749,1056942088,-1095796625,-1097093598,1057223585,-1094262643,-1098715785,1057493822,-1092905448,-1102130430,1057764059,-1091752065,-1106047337,1058034296,-1090826681,-1113136645,1058304533,-1090334602,-1131963576,1058574770,-1090129336,1028488074,1058845007,-1090063564,1039194499,1059115244,-1090141566,1044190133,1059385481,-1090365289,1048581717,1059655718,-1090949481,1050691698,1059925956,-1091972052,1052675977,1060196193,-1093268462,1054498853,1060466430,-1094823081,1056126597,1060736667,-1096615611,1057246333,1061006904,-1098621333,1057819930,1061277141,-1102715240,1058254247,1061547378,-1107502289,1058539231,1061817615,-1118985639,1058667130,1062087852,1020258099,1058632668,1062358089,1037110917,1058433180,1062628326,1043787731,1058068708,1062898563,1048704277,1057542050,1063168800,1051137230,1056752920,1063439037,1053438823,1055089637,1063709274,1055568561,1053151445,1063979511,1057226331,1050965125,1064249748,1058063155,1048548153,1064519985,1058760980,1043379752,1064790222,1059305744,1035667609,1065060459,1059685680,1005125610,1065330696,1059891547,-1113504955,1065477075,1059916830,-1104622020,1065612193,1059757898,-1098920954,1065747312,1059414108,-1096150033,1065882430,1058887873,-1093518918,1066017549,1058184668,-1091066438,1066152667,1057312991,-1089677460,1066287786,1055603933,-1088693313,1066422904,1053260839,-1087858635,1066558023,1050665718,-1087189594,1066693141,1047137826,-1086699886,1066828260,1041177843,-1086400468,1066963378,1027696452,-1086299332,1067098497,-1119684704,-1086401327,1067233615,-1106076426,-1086708031,1067368734,-1099715450,-1087217671,1067503852,-1096210071,-1087925104,1067638971,-1093239569,-1088821853,1067774089,-1090484847,-1089896191,1067909208,-1089205380,-1091747546,1068044326,-1088063580,-1094511827,1068179445,-1087080197,-1097525431,1068314564,-1086273691,-1102578152,1068449682,-1085659887,-1111347477,1068584801,-1085251678,1007588598,1068719919,-1085058770,1038658128,1068855038,-1085087473,1046442197,1068990156,-1085340555,1050951174,1069125275,-1085817137,1054268517,1069260393,-1086512665,1057184942,1069395512,-1087418928,1058636191,1069530630,-1088524146,1059945017,1069665749,-1089813115,1061088109,1069800867,-1092015775,1062044550,1069935986,-1095212234,1062796194,1070071104,-1098648491,1063328000,1070206223,-1105636142,1063628322,1070341341,-1122300187,1063689145,1070476460,1033631328,1063506265,1070611578,1044580652,1063079407,1070746697,1050361839,1062412281,1070881815,1054030997,1061512573,1071016934,1057244622,1060391869,1071152052,1058874137,1059065513,1071287171,1060358338,1057552407,1071422289,1061671229,1054784876,1071557408,1062789280,1051150742,1071692526,1063691846,1046010609,1071827645,1064361538,1035750206,1071962764,1064784550,-1124272805,1072097882,1064950927,-1105301262,1072233001,1064854781,-1097981245,1072368119,1064494428,-1093957829,1072503238,1063872474,-1090309877,1072638356,1062995822,-1088496772,1072773475,1061875606,-1086829925,1072908593,1060527063,-1085338126,1073043712,1058969333,-1084047655,1073178830,1057225188,-1082981824,1073313949,1053676803,-1082160558,1073449067,1049605145,-1081865233,1073584186,1042091462,-1081721402,1073719304,1018506330,-1081717912,1073798123,-1109172829,-1081856433,1073865683,-1099317406,-1082142258,1073933242,-1094734983,-1082979009,1074000801,-1090514674,-1084082263,1074068360,-1088513856,-1085437147,1074135920,-1086658221,-1087024530,1074203479,-1084979445,-1088821291,1074271038,-1083506682,-1091082265,1074338597,-1082266058,-1095346108,1074406157,-1081705322,-1100791120,1074473716,-1081349162,-1112975658,1074541275,-1081137018,1030968068,1074608834,-1081073881,1045359369,1074676394,-1081162376,1051696622,1074743953,-1081402696,1056290383,1074811512,-1081792568,1058818911,1074879072,-1082524106,1060868300,1074946631,-1083868917,1062741024,1075014190,-1085470271,1064404952,1075081749,-1087304943,1065592112,1075149309,-1089345683,1066173447,1075216868,-1092604190,1066612336,1075284427,-1097318379,1066900229,1075351986,-1105575464,1067030938,1075419546,-1501682343]}",
            "setblock 534 -60 0 skyblocks:infusion_altar{item:{id:\"minecraft:diamond_sword\",count:1,components:{\"skyblocks:shader_paint\":{w:16,h:16,pixels:[B;0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,80b,0b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,80b,0b,80b,0b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,80b,0b,80b,0b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,80b,0b,80b,0b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,80b,0b,80b,0b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,80b,0b,80b,0b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,80b,0b,80b,0b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,80b,0b,80b,0b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,80b,0b,80b,0b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,80b,0b,80b,0b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,80b,0b,80b,0b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,80b,0b,80b,0b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,80b,0b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b]}}}}",
            "setblock 537 -60 0 skyblocks:infusion_altar{item:{id:\"minecraft:diamond_sword\",count:1,components:{\"skyblocks:shader_paint\":{w:16,h:16,pixels:[B;0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-128b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-128b,80b,-128b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-128b,80b,-128b,80b,-128b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-128b,80b,-128b,80b,-128b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-128b,80b,-128b,80b,-128b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-128b,80b,-128b,80b,-128b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-128b,80b,-128b,80b,-128b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-128b,80b,-128b,80b,-128b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-128b,80b,-128b,80b,-128b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-128b,80b,-128b,80b,-128b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-128b,80b,-128b,80b,-128b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-128b,80b,-128b,80b,-128b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-128b,80b,-128b,80b,-128b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-128b,80b,-128b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-128b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b]}}}}",
            "setblock 540 -60 0 skyblocks:infusion_altar{item:{id:\"minecraft:diamond_sword\",count:1,components:{\"skyblocks:shader_paint\":{w:16,h:16,pixels:[B;0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-48b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-48b,80b,-48b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-48b,80b,-48b,80b,-48b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-48b,80b,-48b,80b,-48b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-48b,80b,-48b,80b,-48b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-48b,80b,-48b,80b,-48b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-48b,80b,-48b,80b,-48b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-48b,80b,-48b,80b,-48b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-48b,80b,-48b,80b,-48b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-48b,80b,-48b,80b,-48b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-48b,80b,-48b,80b,-48b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-48b,80b,-48b,80b,-48b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-48b,80b,-48b,80b,-48b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-48b,80b,-48b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,-48b,80b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b]}}}}",
            // see-through: a glassy chestplate and helmet on a stand, a ghostly sword on an altar; a cat block on a spin pad
            armourStandGlass(),
            "setblock 546 -60 0 skyblocks:infusion_altar{item:" + piece("diamond_sword", "\"skyblocks:item_texture\":" + glassSword()) + "}",
            "setblock 550 -60 0 skyblocks:spin_pad", "setblock 550 -59 0 skyblocks:oiia_cat[facing=south]",
            "forceload add 553 -20 600 20",
            // the filter blocks (The Valley Mod's, by D0nkey100): 2 x 2 panes in front of a striped wall; then TVM's skies, as liquids in glass
            "fill 554 -60 -3 596 -60 -3 minecraft:red_wool",
            "fill 554 -59 -3 596 -59 -3 minecraft:yellow_wool",
            "fill 554 -58 -3 596 -58 -3 minecraft:lime_wool",
            "fill 554 -57 -3 596 -57 -3 minecraft:light_blue_wool",
            "fill 554 -56 -3 596 -56 -3 minecraft:magenta_wool",
            "fill 554 -60 -2 554 -57 -2 minecraft:black_concrete",
            "fill 557 -60 -2 557 -57 -2 minecraft:black_concrete",
            "fill 560 -60 -2 560 -57 -2 minecraft:black_concrete",
            "fill 563 -60 -2 563 -57 -2 minecraft:black_concrete",
            "fill 566 -60 -2 566 -57 -2 minecraft:black_concrete",
            "fill 569 -60 -2 569 -57 -2 minecraft:black_concrete",
            "fill 572 -60 -2 572 -57 -2 minecraft:black_concrete",
            "fill 575 -60 -2 575 -57 -2 minecraft:black_concrete",
            "fill 578 -60 -2 578 -57 -2 minecraft:black_concrete",
            "fill 581 -60 -2 581 -57 -2 minecraft:black_concrete",
            "fill 584 -60 -2 584 -57 -2 minecraft:black_concrete",
            "fill 587 -60 -2 587 -57 -2 minecraft:black_concrete",
            "fill 590 -60 -2 590 -57 -2 minecraft:black_concrete",
            "fill 593 -60 -2 593 -57 -2 minecraft:black_concrete",
            "fill 596 -60 -2 596 -57 -2 minecraft:black_concrete",
            "fill 556 -60 0 557 -59 0 skyblocks:inverted_filter",
            "fill 559 -60 0 560 -59 0 skyblocks:posterize_filter",
            "fill 562 -60 0 563 -59 0 skyblocks:grayscale_filter",
            "fill 565 -60 0 566 -59 0 skyblocks:chromatic_aberration_filter",
            "fill 568 -60 0 569 -59 0 skyblocks:blueprint_filter",
            "fill 571 -60 0 572 -59 0 skyblocks:game_boy_filter",
            "fill 574 -60 0 575 -59 0 skyblocks:pixel_filter",
            "fill 577 -60 0 578 -59 0 skyblocks:cross_stitch_filter",
            "fill 580 -60 0 581 -59 0 skyblocks:red_filter",
            "fill 583 -60 0 584 -59 0 skyblocks:screen_filter",
            "fill 586 -60 0 587 -59 0 skyblocks:tint_filter",
            "fill 589 -60 0 590 -59 0 skyblocks:blueprint_filter{colour:16711680}",
            "fill 592 -60 0 593 -59 0 skyblocks:tint_filter{colour:3847130}",
            "fill 555 -61 11 558 -57 13 minecraft:glass hollow",
            "fill 556 -60 12 557 -58 12 skyblocks:swirl_liquid",
            "fill 558 -61 11 561 -57 13 minecraft:glass hollow",
            "fill 559 -60 12 560 -58 12 skyblocks:light_cycle_liquid",
            "fill 561 -61 11 564 -57 13 minecraft:glass hollow",
            "fill 562 -60 12 563 -58 12 skyblocks:universe_within_liquid",
            "fill 564 -61 11 567 -57 13 minecraft:glass hollow",
            "fill 565 -60 12 566 -58 12 skyblocks:data_cube_liquid",
            "fill 567 -61 11 570 -57 13 minecraft:glass hollow",
            "fill 568 -60 12 569 -58 12 skyblocks:end_portal_liquid",
            "fill 570 -61 11 573 -57 13 minecraft:glass hollow",
            "fill 571 -60 12 572 -58 12 skyblocks:end_gateway_liquid",
            "fill 573 -61 11 576 -57 13 minecraft:glass hollow",
            "fill 574 -60 12 575 -58 12 skyblocks:classic_end_portal_liquid",
            // the Colored Fluid skies (TVM), and three shader lights (red, the first light blue, green) by a white wall
            "fill 577 -61 11 580 -57 13 minecraft:glass hollow", "fill 578 -60 12 579 -58 12 skyblocks:ink_swirl_liquid",
            "fill 580 -61 11 583 -57 13 minecraft:glass hollow", "fill 581 -60 12 582 -58 12 skyblocks:lava_blobs_liquid",
            "fill 583 -61 11 586 -57 13 minecraft:glass hollow", "fill 584 -60 12 585 -58 12 skyblocks:marble_liquid",
            "fill 586 -61 15 598 -61 20 minecraft:white_concrete", "fill 586 -60 20 598 -55 20 minecraft:white_concrete",
            "setblock 588 -60 18 skyblocks:shader_light[level=7]{colour:16711680}", "setblock 592 -60 18 skyblocks:shader_light[level=7]",
            "setblock 596 -60 18 skyblocks:shader_light[level=7]{colour:65280}",
            // a sun jar, full, and stacked filters (a red pane seen through an inverted one)
            "setblock 590 -60 -8 skyblocks:sun_jar[sun=true]",
            // the power core: alone in each of its skins; in core chambers (a 7 star, a 5 storm, a 5 atom)
            "forceload add 600 -20 645 20",
            "setblock 604 -60 0 skyblocks:power_core{energy:600000000L,skin:0}",
            "setblock 606 -60 0 skyblocks:power_core{energy:550000000L,skin:1}",
            "setblock 608 -60 0 skyblocks:power_core{energy:500000000L,skin:2}",
            "setblock 610 -60 0 skyblocks:power_core{energy:700000000L,skin:3}",
            "fill 615 -60 -3 621 -54 3 skyblocks:core_frame hollow",
            "fill 615 -59 -2 615 -55 2 air",
            "fill 621 -59 -2 621 -55 2 air",
            "fill 616 -60 -2 620 -60 2 air",
            "fill 616 -54 -2 620 -54 2 air",
            "fill 616 -59 -3 620 -55 -3 air",
            "fill 616 -59 3 620 -55 3 air",
            "setblock 618 -57 0 skyblocks:power_core{energy:400000000000L,skin:0}",
            // spin pads with cats in their screens: one alone, and a 3x3 big spin pad with 27 (a 3x3x3 cat)
            "setblock 600 -60 -12 skyblocks:spin_pad{speed:0.8f,cats:{Size:1,Items:[{Slot:0,id:\"skyblocks:oiia_cat\",count:1}]}}",
            "setblock 604 -60 -14 skyblocks:spin_pad{speed:0.8f,cats:{Size:1,Items:[{Slot:0,id:\"skyblocks:oiia_cat\",count:27}]}}", "fill 604 -60 -14 606 -60 -12 skyblocks:spin_pad keep",
            "fill 628 -60 -2 632 -56 2 skyblocks:core_frame hollow",
            "fill 628 -59 -1 628 -57 1 air",
            "fill 632 -59 -1 632 -57 1 air",
            "fill 629 -60 -1 631 -60 1 air",
            "fill 629 -56 -1 631 -56 1 air",
            "fill 629 -59 -2 631 -57 -2 air",
            "fill 629 -59 2 631 -57 2 air",
            "setblock 630 -58 0 skyblocks:power_core{energy:40000000000L,skin:1}",
            "fill 636 -60 -2 640 -56 2 skyblocks:core_frame hollow",
            "fill 636 -59 -1 636 -57 1 air",
            "fill 640 -59 -1 640 -57 1 air",
            "fill 637 -60 -1 639 -60 1 air",
            "fill 637 -56 -1 639 -56 1 air",
            "fill 637 -59 -2 639 -57 -2 air",
            "fill 637 -59 2 639 -57 2 air",
            "setblock 638 -58 0 skyblocks:power_core{energy:50000000000L,skin:3}",
            // the sky wand and rift knife: held by an armour stand, in item frames on a wall, lying on the ground
            "fill 594 -60 -9 597 -58 -9 minecraft:white_concrete",
            "summon minecraft:item_frame 595 -59 -8 {Facing:3b,Fixed:1b,Item:{id:\"skyblocks:sky_wand\",count:1}}",
            "summon minecraft:item_frame 596 -59 -8 {Facing:3b,Fixed:1b,Item:{id:\"skyblocks:rift_knife\",count:1}}",
            "summon minecraft:armor_stand 594.5 -60 -7 {ShowArms:1b,NoGravity:1b,Rotation:[180f,0f],HandItems:[{id:\"skyblocks:sky_wand\",count:1},{id:\"skyblocks:rift_knife\",count:1}]}",
            "summon minecraft:item 597.5 -60 -7 {NoGravity:1b,Age:-32768,PickupDelay:32767,Item:{id:\"skyblocks:rift_knife\",count:1}}",
            "fill 584 -60 -10 585 -59 -10 skyblocks:inverted_filter", "fill 584 -60 -13 585 -59 -13 skyblocks:red_filter", "fill 583 -60 -16 586 -56 -16 minecraft:lime_wool",
            // time crystals: one at x256 over a wheat field just planted (4 blocks round); one switched off; one at x256, 8 blocks round, with a
            // lit furnace and saplings
            "forceload add 645 -20 700 20",
            "fill 651 -61 -4 659 -61 4 minecraft:farmland", "fill 651 -60 -4 659 -60 4 minecraft:wheat[age=0]",
            "setblock 655 -60 0 skyblocks:time_crystal{speed:3,radius:0}",
            "setblock 668 -60 0 skyblocks:time_crystal{speed:1,radius:0,off:1b}",
            "setblock 680 -60 0 skyblocks:time_crystal{speed:3,radius:1}",
            "setblock 683 -60 2 minecraft:furnace[lit=true,facing=south]", "fill 676 -60 3 678 -60 4 minecraft:oak_sapling",
            // (and wheat in the dark - shut in tinted glass, no light gets in: grown all the same)
            "fill 683 -61 -5 687 -58 -1 minecraft:tinted_glass hollow", "fill 684 -61 -4 686 -61 -2 minecraft:farmland",
            "fill 684 -60 -4 686 -60 -2 minecraft:wheat[age=0]",
            // an hourglass running (looping, 5 seconds), one stopped; magic circles (5x5 feather, 7x7 heart)
            "forceload add 760 -20 810 20",
            "setblock 765 -60 0 skyblocks:hourglass{duration:2,loop:1b}",
            "setblock 765 -60 -1 minecraft:redstone_block",
            "setblock 767 -60 0 skyblocks:hourglass",
            "fill 772 -60 -3 780 -56 -3 minecraft:lime_wool",
            "fill 772 -60 -2 780 -60 -2 minecraft:red_wool",
            "fill 788 -60 -2 792 -60 2 skyblocks:chalk_mark",
            "fill 789 -60 -1 791 -60 1 minecraft:air",
            "setblock 790 -60 0 skyblocks:chalk_rune[rune=1]",
            "fill 797 -60 -3 803 -60 3 skyblocks:chalk_mark",
            "fill 798 -60 -2 802 -60 2 minecraft:air",
            "setblock 800 -60 0 skyblocks:chalk_rune[rune=2]",
            // the prism crystal: one by a lantern (at night), one a spotlight's aimed at, a wall behind each for its rainbows
            "forceload add 826 -8 866 8",
            "fill 828 -60 -3 837 -56 -3 minecraft:stone_bricks", "setblock 832 -60 0 skyblocks:prism", "setblock 834 -60 1 minecraft:lantern",
            "fill 838 -60 -3 849 -56 -3 minecraft:stone_bricks", "setblock 842 -60 0 skyblocks:prism",
            "setblock 846 -60 3 skyblocks:spotlight[facing=up]{aim_yaw:-2.2143f,aim_pitch:-0.0275f}",
            // the new four: a phase wall (another opening, caught mid-burn), an echo field with a
            // pig nudged along by it, ores in a stone box and a zombie behind a wall for a sonar pulse
            "forceload add 866 -8 930 12",
            "fill 870 -60 -2 874 -57 -2 skyblocks:phase_block{look:{Name:\"minecraft:oak_planks\"},mode:1}",
            "fill 877 -60 -2 881 -57 -2 skyblocks:phase_block{look:{Name:\"minecraft:stone_bricks\"},mode:2}",
            "setblock 898 -60 0 skyblocks:echo_field", "summon minecraft:pig 894 -60 2 {NoAI:1b,Tags:[\"echo\"],PersistenceRequired:1b}",
            "fill 908 -60 -4 914 -56 2 minecraft:stone", "setblock 910 -58 -1 minecraft:diamond_ore", "setblock 911 -59 0 minecraft:gold_ore",
            "setblock 912 -57 -2 minecraft:iron_ore", "setblock 909 -60 -3 minecraft:coal_ore", "setblock 913 -59 1 minecraft:emerald_ore",
            "fill 918 -60 -4 918 -56 4 minecraft:stone_bricks", "difficulty easy", "summon minecraft:creeper 920 -60 0 {NoAI:1b,PersistenceRequired:1b}",
            // elevators of other sizes: a 5x5 glass capsule, a 2x2 warp cabin 2 tall, a 1x1 hard-light platform 4 tall
            "forceload add 934 -8 962 8",
            "setblock 940 -61 0 skyblocks:elevator_base{skin:0,size:5}", "setblock 949 -61 0 skyblocks:elevator_base{skin:3,size:2,cabin_height:2}",
            "setblock 955 -61 0 skyblocks:elevator_base{skin:1,size:1,cabin_height:4}",
            // a beam light pointed at a prism
            "fill 852 -60 -3 862 -56 -3 minecraft:stone_bricks", "setblock 856 -60 0 skyblocks:prism",
            "setblock 859 -60 2 skyblocks:beam_light[facing=up]{aim_yaw:-2.1588f,aim_pitch:0.0744f}",
            // elevators: one in each look, three floors (floor 2 and 3 platforms, 3x3 holes; walls on two sides; a call panel
            // on each floor)
            "forceload add 695 -20 760 20",
            "fill 696 -55 -4 704 -55 4 minecraft:smooth_stone",
            "fill 696 -49 -4 704 -49 4 minecraft:smooth_stone",
            "fill 699 -55 -1 701 -55 1 minecraft:air",
            "fill 699 -49 -1 701 -49 1 minecraft:air",
            "fill 699 -60 -2 701 -45 -2 minecraft:white_concrete",
            "fill 698 -60 -1 698 -45 1 minecraft:white_concrete",
            "setblock 700 -61 0 skyblocks:elevator_base{skin:0,speed:0}",
            "setblock 702 -60 1 skyblocks:elevator_panel[facing=west]",
            "setblock 702 -54 1 skyblocks:elevator_panel[facing=west]",
            "setblock 702 -48 1 skyblocks:elevator_panel[facing=west]",
            "fill 706 -55 -4 714 -55 4 minecraft:smooth_stone",
            "fill 706 -49 -4 714 -49 4 minecraft:smooth_stone",
            "fill 709 -55 -1 711 -55 1 minecraft:air",
            "fill 709 -49 -1 711 -49 1 minecraft:air",
            "fill 709 -60 -2 711 -45 -2 minecraft:white_concrete",
            "fill 708 -60 -1 708 -45 1 minecraft:white_concrete",
            "setblock 710 -61 0 skyblocks:elevator_base{skin:1,speed:0}",
            "setblock 712 -60 1 skyblocks:elevator_panel[facing=west]",
            "setblock 712 -54 1 skyblocks:elevator_panel[facing=west]",
            "setblock 712 -48 1 skyblocks:elevator_panel[facing=west]",
            "fill 716 -55 -4 724 -55 4 minecraft:smooth_stone",
            "fill 716 -49 -4 724 -49 4 minecraft:smooth_stone",
            "fill 719 -55 -1 721 -55 1 minecraft:air",
            "fill 719 -49 -1 721 -49 1 minecraft:air",
            "fill 719 -60 -2 721 -45 -2 minecraft:white_concrete",
            "fill 718 -60 -1 718 -45 1 minecraft:white_concrete",
            "setblock 720 -61 0 skyblocks:elevator_base{skin:2,speed:0}",
            "setblock 722 -60 1 skyblocks:elevator_panel[facing=west]",
            "setblock 722 -54 1 skyblocks:elevator_panel[facing=west]",
            "setblock 722 -48 1 skyblocks:elevator_panel[facing=west]",
            "fill 726 -55 -4 734 -55 4 minecraft:smooth_stone",
            "fill 726 -49 -4 734 -49 4 minecraft:smooth_stone",
            "fill 729 -55 -1 731 -55 1 minecraft:air",
            "fill 729 -49 -1 731 -49 1 minecraft:air",
            "fill 729 -60 -2 731 -45 -2 minecraft:white_concrete",
            "fill 728 -60 -1 728 -45 1 minecraft:white_concrete",
            "setblock 730 -61 0 skyblocks:elevator_base{skin:3,speed:2}",
            "setblock 732 -60 1 skyblocks:elevator_panel[facing=west]",
            "setblock 732 -54 1 skyblocks:elevator_panel[facing=west]",
            "setblock 732 -48 1 skyblocks:elevator_panel[facing=west]",
            "fill 736 -55 -4 744 -55 4 minecraft:smooth_stone",
            "fill 736 -49 -4 744 -49 4 minecraft:smooth_stone",
            "fill 739 -55 -1 741 -55 1 minecraft:air",
            "fill 739 -49 -1 741 -49 1 minecraft:air",
            "fill 739 -60 -2 741 -45 -2 minecraft:white_concrete",
            "fill 738 -60 -1 738 -45 1 minecraft:white_concrete",
            "setblock 740 -61 0 skyblocks:elevator_base{skin:4,speed:0}",
            "setblock 742 -60 1 skyblocks:elevator_panel[facing=west]",
            "setblock 742 -54 1 skyblocks:elevator_panel[facing=west]",
            "setblock 742 -48 1 skyblocks:elevator_panel[facing=west]",
            "fill 746 -55 -4 754 -55 4 minecraft:smooth_stone",
            "fill 746 -49 -4 754 -49 4 minecraft:smooth_stone",
            "fill 749 -55 -1 751 -55 1 minecraft:air",
            "fill 749 -49 -1 751 -49 1 minecraft:air",
            "fill 749 -60 -2 751 -45 -2 minecraft:white_concrete",
            "fill 748 -60 -1 748 -45 1 minecraft:white_concrete",
            "setblock 750 -61 0 skyblocks:elevator_base{skin:5,speed:0}",
            "setblock 752 -60 1 skyblocks:elevator_panel[facing=west]",
            "setblock 752 -54 1 skyblocks:elevator_panel[facing=west]",
            "setblock 752 -48 1 skyblocks:elevator_panel[facing=west]",
            // sky islands: a little island built and scanned (a tree, a hut, a pond, a chest, sheep), shown on 9
            // pedestals and in 3 island paintings on a wall
            "forceload add 1090 -20 1230 60",
            "fill 1090 -60 30 1112 -50 52 minecraft:air",
            "place feature minecraft:oak 1097 -60 37",
            "place feature minecraft:birch 1104 -60 44",
            "fill 1100 -61 34 1104 -61 37 minecraft:water",
            "fill 1093 -60 43 1097 -57 47 minecraft:oak_planks hollow",
            "fill 1095 -59 43 1095 -58 43 minecraft:glass",
            "fill 1093 -56 43 1097 -56 47 minecraft:spruce_slab",
            "setblock 1095 -60 45 minecraft:chest[facing=south]",
            "setblock 1096 -59 46 minecraft:lantern",
            "setblock 1099 -60 41 minecraft:poppy", "setblock 1100 -60 42 minecraft:dandelion", "setblock 1102 -60 40 minecraft:cornflower",
            "summon minecraft:sheep 1102.5 -60 47.5 {NoAI:1b}", "summon minecraft:cow 1098.5 -60 49.5 {NoAI:1b}",
            "fill 1118 -60 -2 1130 -60 10 minecraft:air",
            "setblock 1120 -60 0 skyblocks:sky_island", "setblock 1124 -60 0 skyblocks:sky_island", "setblock 1128 -60 0 skyblocks:sky_island",
            "setblock 1120 -60 4 skyblocks:sky_island", "setblock 1124 -60 4 skyblocks:sky_island", "setblock 1128 -60 4 skyblocks:sky_island",
            "setblock 1120 -60 8 skyblocks:sky_island", "setblock 1124 -60 8 skyblocks:sky_island", "setblock 1128 -60 8 skyblocks:sky_island",
            "fill 1138 -60 0 1148 -55 1 minecraft:stone_bricks",
            "setblock 1140 -58 -1 skyblocks:island_painting[facing=north]",
            "setblock 1143 -58 -1 skyblocks:island_painting[facing=north]",
            "setblock 1146 -58 -1 skyblocks:island_painting[facing=north]",
            "#island 1100 -60 42 25 12 3 1120 -60 0 1124 -60 0 1128 -60 0 1120 -60 4 1124 -60 4 1128 -60 4 1120 -60 8 1124 -60 8 1128 -60 8 1140 -58 -1 1143 -58 -1 1146 -58 -1",
            // sky shapes: stairs, slabs, walls, panes, carpets and buttons of two skies, and their items lying about
            "fill 1158 -61 -4 1176 -61 8 minecraft:smooth_stone", "fill 1158 -60 -4 1176 -50 8 minecraft:air",
            "setblock 1160 -60 2 skyblocks:space_stairs[facing=south]", "setblock 1161 -60 2 skyblocks:space_stairs[facing=south]",
            "setblock 1162 -60 2 skyblocks:space_stairs[facing=west]", "setblock 1160 -59 3 skyblocks:space_stairs[facing=south]",
            "setblock 1160 -60 3 skyblocks:space_slab[type=double]", "setblock 1161 -60 3 skyblocks:space_slab[type=double]",
            "setblock 1164 -60 2 skyblocks:aurora_slab", "setblock 1165 -60 2 skyblocks:aurora_slab[type=top]", "setblock 1166 -60 2 skyblocks:aurora_slab",
            "fill 1168 -60 3 1172 -60 3 skyblocks:space_wall", "setblock 1170 -59 3 skyblocks:space_wall",
            "fill 1168 -60 5 1172 -58 5 skyblocks:aurora_pane",
            "fill 1164 -60 4 1166 -60 6 skyblocks:aurora_carpet",
            "setblock 1162 -59 5 minecraft:stone", "setblock 1162 -59 4 skyblocks:space_button[face=wall,facing=north]",
            "summon item 1166.5 -60 0.5 {Item:{id:\"skyblocks:space_stairs\",count:1},Age:-32768,PickupDelay:32767}",
            "summon item 1167.5 -60 0.5 {Item:{id:\"skyblocks:aurora_wall\",count:1},Age:-32768,PickupDelay:32767}",
            "summon item 1168.5 -60 0.5 {Item:{id:\"skyblocks:aurora_pane\",count:1},Age:-32768,PickupDelay:32767}",
            // sky paint (the brush) on a brick wall and the floor before it
            "fill 1172 -60 12 1180 -55 12 minecraft:stone_bricks",
            "#paint 1174 -59 12 1176 -57 12 north SPACE", "#paint 1178 -58 12 1179 -57 12 north AURORA",
            "#paint 1173 -61 9 1179 -61 9 up AURORA", "#paint 1176 -61 7 1176 -61 11 up SPACE",
            // (where the sky creatures were: a sky lantern)
            "fill 1184 -60 -4 1208 -40 30 minecraft:air",
            "setblock 1187 -60 4 skyblocks:sky_lantern{sky:\"SKYBLOCKS_GOLDEN_HOUR\",pass:\"NORMAL\"}",
            // the Sky Studio, and its skies on stairs, a slab wall, and paint
            "fill 1210 -61 -4 1228 -61 10 minecraft:smooth_stone", "fill 1210 -60 -4 1228 -50 10 minecraft:air",
            "setblock 1212 -60 -2 skyblocks:sky_studio",
            // fountains, planet globes, aurora curtains, heat shimmer, a sky-trimmed armour stand
            "fill 1196 -61 -4 1209 -61 10 minecraft:smooth_stone", "fill 1196 -60 -4 1209 -50 10 minecraft:air", "setblock 1198 -60 -2 skyblocks:water_fountain", "setblock 1201 -60 -2 skyblocks:sky_fountain{sky:\"SKYBLOCKS_GOLDEN_HOUR\"}", "setblock 1204 -60 -2 skyblocks:planet_globe{look:0}", "setblock 1205 -60 -2 skyblocks:planet_globe{look:1,rings:1b}", "setblock 1206 -60 -2 skyblocks:planet_globe{look:5,rings:1b}", "fill 1197 -60 2 1200 -57 2 minecraft:stone_bricks", "fill 1203 -57 3 1205 -57 3 skyblocks:aurora_curtain[axis=x]", "fill 1206 -61 6 1208 -61 8 minecraft:lava", "setblock 1203 -60 7 minecraft:campfire", "setblock 1201 -61 7 minecraft:netherrack", "setblock 1201 -60 7 minecraft:fire", "fill 1196 -61 11 1226 -61 19 minecraft:smooth_stone", "fill 1196 -60 11 1226 -50 19 minecraft:air", "fill 1196 -60 12 1202 -54 18 skyblocks:containment_frame hollow", "setblock 1199 -57 15 skyblocks:singularity{items:[{item:{id:\"minecraft:diamond\",count:1},count:2500000L},{item:{id:\"minecraft:gold_ingot\",count:1},count:900000L},{item:{id:\"minecraft:emerald\",count:1},count:420000L},{item:{id:\"minecraft:redstone\",count:1},count:300000L},{item:{id:\"minecraft:lapis_lazuli\",count:1},count:200000L},{item:{id:\"minecraft:iron_ingot\",count:1},count:150000L},{item:{id:\"minecraft:copper_ingot\",count:1},count:90000L},{item:{id:\"minecraft:amethyst_shard\",count:1},count:50000L}],skin:1}", "fill 1204 -60 12 1210 -54 18 skyblocks:containment_frame hollow", "setblock 1207 -57 15 skyblocks:singularity{items:[{item:{id:\"minecraft:diamond\",count:1},count:2500000L},{item:{id:\"minecraft:gold_ingot\",count:1},count:900000L},{item:{id:\"minecraft:emerald\",count:1},count:420000L},{item:{id:\"minecraft:redstone\",count:1},count:300000L},{item:{id:\"minecraft:lapis_lazuli\",count:1},count:200000L},{item:{id:\"minecraft:iron_ingot\",count:1},count:150000L},{item:{id:\"minecraft:copper_ingot\",count:1},count:90000L},{item:{id:\"minecraft:amethyst_shard\",count:1},count:50000L}],skin:2}", "fill 1212 -60 12 1218 -54 18 skyblocks:containment_frame hollow", "setblock 1215 -57 15 skyblocks:singularity{items:[{item:{id:\"minecraft:diamond\",count:1},count:2500000L},{item:{id:\"minecraft:gold_ingot\",count:1},count:900000L},{item:{id:\"minecraft:emerald\",count:1},count:420000L},{item:{id:\"minecraft:redstone\",count:1},count:300000L},{item:{id:\"minecraft:lapis_lazuli\",count:1},count:200000L},{item:{id:\"minecraft:iron_ingot\",count:1},count:150000L},{item:{id:\"minecraft:copper_ingot\",count:1},count:90000L},{item:{id:\"minecraft:amethyst_shard\",count:1},count:50000L},{item:{id:\"shadered:space_block\",count:1},count:40000L},{item:{id:\"skyblocks:aurora_stairs\",count:1},count:30000L},{item:{id:\"skyblocks:vaporwave_sky_block\",count:1},count:35000L}],skin:3}", "fill 1220 -60 13 1224 -56 17 skyblocks:tank_glass hollow", "fill 1220 -60 13 1220 -60 17 skyblocks:tank_frame", "fill 1220 -56 13 1220 -56 17 skyblocks:tank_frame", "fill 1224 -60 13 1224 -60 17 skyblocks:tank_frame", "fill 1224 -56 13 1224 -56 17 skyblocks:tank_frame", "fill 1220 -60 13 1224 -60 13 skyblocks:tank_frame", "fill 1220 -60 17 1224 -60 17 skyblocks:tank_frame", "fill 1220 -56 13 1224 -56 13 skyblocks:tank_frame", "fill 1220 -56 17 1224 -56 17 skyblocks:tank_frame", "fill 1220 -60 13 1220 -56 13 skyblocks:tank_frame", "fill 1220 -60 17 1220 -56 17 skyblocks:tank_frame", "fill 1224 -60 13 1224 -56 13 skyblocks:tank_frame", "fill 1224 -60 17 1224 -56 17 skyblocks:tank_frame", "setblock 1222 -58 15 skyblocks:whirlpool{fluids:[{fluid:{id:\"minecraft:water\",amount:1},amount:40000000L},{fluid:{id:\"minecraft:lava\",amount:1},amount:30000000L},{fluid:{id:\"skyblocks:vaporwave_liquid\",amount:1},amount:20000000L},{fluid:{id:\"skyblocks:golden_hour_liquid\",amount:1},amount:20000000L},{fluid:{id:\"skyblocks:aurora_liquid\",amount:1},amount:15000000L},{fluid:{id:\"skyblocks:hell_liquid\",amount:1},amount:15000000L},{fluid:{id:\"skyblocks:nebula_liquid\",amount:1},amount:10000000L}],skin:3}", "fill 1238 -61 -6 1282 -61 24 minecraft:smooth_stone", "fill 1238 -60 -6 1282 -44 24 minecraft:air", "fill 1240 -60 0 1246 -54 6 skyblocks:containment_frame hollow", "setblock 1240 -57 3 skyblocks:port_frame", "setblock 1239 -57 3 minecraft:chest{Items:[{Slot:0b,id:\"minecraft:diamond\",count:64},{Slot:1b,id:\"minecraft:gold_ingot\",count:64},{Slot:2b,id:\"minecraft:emerald\",count:64},{Slot:3b,id:\"minecraft:apple\",count:64},{Slot:4b,id:\"minecraft:oak_log\",count:64},{Slot:5b,id:\"minecraft:redstone\",count:64},{Slot:6b,id:\"minecraft:iron_ingot\",count:64},{Slot:7b,id:\"minecraft:diamond\",count:64},{Slot:8b,id:\"minecraft:gold_ingot\",count:64},{Slot:9b,id:\"minecraft:emerald\",count:64}]}", "setblock 1243 -54 2 skyblocks:port_frame[output=true]", "setblock 1243 -53 2 minecraft:chest", "fill 1242 -58 6 1244 -56 6 skyblocks:display_frame", "setblock 1243 -57 3 skyblocks:singularity{items:[{item:{id:\"minecraft:diamond\",count:1},count:2500000L},{item:{id:\"minecraft:gold_ingot\",count:1},count:900000L},{item:{id:\"minecraft:emerald\",count:1},count:420000L},{item:{id:\"minecraft:redstone\",count:1},count:300000L},{item:{id:\"minecraft:lapis_lazuli\",count:1},count:200000L},{item:{id:\"minecraft:iron_ingot\",count:1},count:150000L},{item:{id:\"minecraft:copper_ingot\",count:1},count:90000L},{item:{id:\"minecraft:amethyst_shard\",count:1},count:50000L},{item:{id:\"minecraft:oak_log\",count:1},count:30000L},{item:{id:\"minecraft:apple\",count:1},count:12000L}]}", "fill 1250 -60 0 1254 -56 4 skyblocks:core_frame hollow", "fill 1251 -59 4 1253 -57 4 air", "setblock 1252 -58 2 skyblocks:power_core{energy:2000000000L,skin:0,push:1b}", "setblock 1255 -59 2 skyblocks:weather_mast", "setblock 1255 -58 2 skyblocks:weather_mast", "setblock 1255 -60 2 skyblocks:weather_machine{energy:0,mode:0}", "setblock 1252 -60 5 skyblocks:spin_pad{speed:0.8f,cats:{Size:1,Items:[{Slot:0,id:\"skyblocks:oiia_cat\",count:1}]}", "fill 1257 -60 0 1261 -56 4 skyblocks:core_frame hollow", "fill 1258 -59 4 1260 -57 4 air", "setblock 1259 -58 2 skyblocks:power_core{energy:900000000000L,skin:3}", "fill 1264 -60 0 1268 -56 4 skyblocks:tank_glass hollow", "fill 1264 -60 0 1264 -60 4 skyblocks:tank_frame", "fill 1268 -60 0 1268 -60 4 skyblocks:tank_frame", "fill 1264 -60 0 1268 -60 0 skyblocks:tank_frame", "fill 1264 -60 4 1268 -60 4 skyblocks:tank_frame", "fill 1264 -56 0 1264 -56 4 skyblocks:tank_frame", "fill 1268 -56 0 1268 -56 4 skyblocks:tank_frame", "fill 1264 -56 0 1268 -56 0 skyblocks:tank_frame", "fill 1264 -56 4 1268 -56 4 skyblocks:tank_frame", "fill 1264 -60 0 1264 -56 0 skyblocks:tank_frame", "fill 1264 -60 4 1264 -56 4 skyblocks:tank_frame", "fill 1268 -60 0 1268 -56 0 skyblocks:tank_frame", "fill 1268 -60 4 1268 -56 4 skyblocks:tank_frame", "setblock 1266 -58 2 skyblocks:whirlpool{fluids:[{fluid:{id:\"minecraft:lava\",amount:1},amount:30000000L},{fluid:{id:\"minecraft:water\",amount:1},amount:40000000L},{fluid:{id:\"skyblocks:aurora_liquid\",amount:1},amount:20000000L},{fluid:{id:\"skyblocks:vaporwave_liquid\",amount:1},amount:15000000L}],still:1b}", "setblock 1272 -60 2 skyblocks:spin_pad{speed:0.8f,style:0,gauge:1b,cats:{Size:1,Items:[{Slot:0,id:\"skyblocks:oiia_cat\",count:1}]}}", "setblock 1275 -60 2 skyblocks:spin_pad{speed:0.8f,style:1,gauge:0b,cats:{Size:1,Items:[{Slot:0,id:\"skyblocks:oiia_cat\",count:1}]}}", "setblock 1278 -60 2 skyblocks:spin_pad{speed:0.8f,style:2,gauge:0b,cats:{Size:1,Items:[{Slot:0,id:\"skyblocks:oiia_cat\",count:1}]}}", "forceload add 1230 -10 1330 30", "fill 1286 -61 -6 1326 -61 24 minecraft:smooth_stone", "fill 1286 -60 -6 1326 -44 24 minecraft:air", "setblock 1292 -60 2 skyblocks:accelerator_frame", "setblock 1292 -60 3 skyblocks:accelerator_frame", "setblock 1292 -60 4 skyblocks:accelerator_frame", "setblock 1293 -60 1 skyblocks:accelerator_frame", "setblock 1293 -60 5 skyblocks:accelerator_frame", "setblock 1294 -60 0 skyblocks:accelerator_frame", "setblock 1294 -60 6 skyblocks:accelerator_frame", "setblock 1295 -60 0 skyblocks:accelerator_frame", "setblock 1295 -60 6 skyblocks:accelerator_frame", "setblock 1296 -60 0 skyblocks:accelerator_frame", "setblock 1296 -60 6 skyblocks:accelerator_frame", "setblock 1297 -60 1 skyblocks:accelerator_frame", "setblock 1297 -60 5 skyblocks:accelerator_frame", "setblock 1298 -60 2 skyblocks:accelerator_frame", "setblock 1298 -60 3 skyblocks:accelerator_frame", "setblock 1298 -60 4 skyblocks:accelerator_frame", "setblock 1295 -60 3 skyblocks:particle_accelerator{energy:4000000,speed:0.85f,items:{Size:10,Items:[{Slot:0,id:\"minecraft:cobblestone\",count:64}]}}", "setblock 1302 -60 3 skyblocks:weather_machine{energy:4000000,mode:1}", "fill 1302 -59 3 1302 -54 3 skyblocks:weather_mast", "fill 1310 -60 0 1314 -56 4 skyblocks:forge_frame hollow", "fill 1311 -59 4 1313 -57 4 air", "setblock 1312 -58 2 skyblocks:star_forge{items:{Size:19,Items:[{Slot:0,id:\"minecraft:blaze_rod\",count:16},{Slot:1,id:\"minecraft:raw_iron\",count:64}]}}", "fill 1318 -60 0 1322 -56 4 skyblocks:forge_frame hollow", "fill 1319 -59 4 1321 -57 4 air", "setblock 1320 -58 2 skyblocks:star_forge{items:{Size:19,Items:[{Slot:0,id:\"minecraft:ghast_tear\",count:4},{Slot:1,id:\"minecraft:cobblestone\",count:64}]},mode:1}", "fill 1300 -60 14 1302 -59 14 skyblocks:television[facing=south]", "data merge block 1300 -60 14 {source:\"https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_1MB.mp4\",start:0L}", "fill 1316 -60 14 1318 -59 14 skyblocks:television[facing=south]", "data merge block 1316 -60 14 {source:\"shadered-hls:https://test-streams.mux.dev/x36xhzz/url_0/193039199_mp4_h264_aac_hd_7.m3u8\",start:0L}", "summon minecraft:armor_stand 1306.5 -60 18.5 {Rotation:[0f],NoGravity:1b,ShowArms:1b,NoBasePlate:1b,HandItems:[{id:\"skyblocks:tablet\",count:1,components:{\"skyblocks:tablet\":{id:[I;1,2,3,4],source:\"https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_1MB.mp4\",start:0L,volume:70,loop:1b}}},{}]}", "fill 1286 -60 26 1330 -48 42 minecraft:air", "fill 1286 -61 26 1330 -61 42 minecraft:smooth_stone", "fill 1288 -60 30 1291 -59 30 skyblocks:television[facing=south]", "fill 1292 -60 31 1292 -59 33 skyblocks:television[facing=west]", "fill 1288 -60 31 1288 -59 32 skyblocks:television[facing=east]", "data merge block 1288 -60 32 {source:\"https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_1MB.mp4\",start:0L}", "fill 1336 -60 32 1345 -55 37 minecraft:air", "fill 1337 -60 34 1343 -60 35 minecraft:dark_oak_planks", "fill 1339 -59 34 1341 -59 34 skyblocks:gaming_monitor[facing=south]", "setblock 1338 -59 35 skyblocks:gaming_monitor[facing=east]", "setblock 1342 -59 35 skyblocks:gaming_monitor[facing=west]", "setblock 1340 -59 35 skyblocks:gaming_keyboard[facing=south]", "setblock 1344 -60 36 skyblocks:gaming_pc[facing=south]", "setblock 1336 -60 36 skyblocks:gaming_pc[facing=east]", "fill 1350 -60 32 1360 -55 39 minecraft:air", "fill 1352 -60 34 1356 -60 34 minecraft:dark_oak_planks", "setblock 1354 -59 34 skyblocks:gaming_monitor[facing=south]", "setblock 1356 -59 34 skyblocks:gaming_pc[facing=south]", "setblock 1354 -59 35 minecraft:air", "setblock 1353 -59 34 skyblocks:gaming_keyboard[facing=south]", "setblock 1354 -60 36 skyblocks:gaming_chair[facing=north,colour=0]", "setblock 1352 -60 37 skyblocks:gaming_chair[facing=north,colour=1]", "setblock 1356 -60 37 skyblocks:gaming_chair[facing=east,colour=2]", "setblock 1358 -60 36 skyblocks:gaming_chair[facing=south,colour=3]", "fill 1359 -60 33 1367 -55 39 minecraft:air", "fill 1360 -60 34 1364 -60 35 minecraft:dark_oak_planks", "setblock 1362 -59 35 skyblocks:turntable[facing=south]", "data merge block 1362 -59 35 {record:{id:\"skyblocks:burned_record\",count:1,components:{\"skyblocks:burned_record\":{source:\"https://www.youtube.com/watch?v=aqz-KE-bpKQ\",title:\"Big Buck Bunny\",artist:\"Blender\",cover:\"https://i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault.jpg\",tracks:[\"Big Buck Bunny\"]}}},source:\"https://www.youtube.com/watch?v=aqz-KE-bpKQ\",start:0L}", "setblock 1366 -60 35 skyblocks:record_crate[facing=south]", "data merge block 1366 -60 35 {Items:[{Slot:0b,id:\"skyblocks:burned_record\",count:1,components:{\"skyblocks:burned_record\":{source:\"https://www.youtube.com/watch?v=aqz-KE-bpKQ\",title:\"Big Buck Bunny\",artist:\"Blender\",cover:\"https://i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault.jpg\",tracks:[\"Big Buck Bunny\"]}}},{Slot:1b,id:\"skyblocks:blank_record\",count:1},{Slot:2b,id:\"skyblocks:burned_record\",count:1,components:{\"skyblocks:burned_record\":{source:\"https://www.youtube.com/watch?v=aqz-KE-bpKQ\",title:\"Big Buck Bunny\",artist:\"Blender\",cover:\"https://i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault.jpg\",tracks:[\"Big Buck Bunny\"]}}}]}", "setblock 1360 -59 34 minecraft:white_wool", "fill 1368 -60 33 1376 -55 39 minecraft:air", "fill 1378 -60 30 1392 -54 41 minecraft:air", "fill 1378 -61 30 1392 -61 41 minecraft:grass_block", "fill 1384 -60 33 1388 -58 33 minecraft:white_concrete", "summon minecraft:item_frame 1385 -59 34 {Facing:3b,Fixed:1b,Item:{id:\"skyblocks:pocket_player\",count:1}}", "summon minecraft:item_frame 1386 -59 34 {Facing:3b,Fixed:1b,Item:{id:\"skyblocks:pocket_player\",count:1,components:{\"minecraft:dyed_color\":{rgb:14427686}}}}", "summon minecraft:item_frame 1387 -59 34 {Facing:3b,Fixed:1b,Item:{id:\"skyblocks:pocket_player\",count:1,components:{\"minecraft:dyed_color\":{rgb:16701501}}}}", "fill 1368 -60 34 1374 -60 35 minecraft:dark_oak_planks", "setblock 1370 -59 35 skyblocks:record_lathe[facing=south]", "data merge block 1370 -59 35 {record:{id:\"skyblocks:blank_record\",count:1}}", "summon minecraft:item_frame 1360 -59 35 {Facing:3b,Fixed:1b,Item:{id:\"skyblocks:burned_record\",count:1,components:{\"skyblocks:burned_record\":{source:\"https://www.youtube.com/watch?v=aqz-KE-bpKQ\",title:\"Big Buck Bunny\",artist:\"Blender\",cover:\"https://i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault.jpg\",tracks:[\"Big Buck Bunny\"]}}}}", "data merge block 1338 -59 35 {source:\"https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_1MB.mp4\",start:0L}", "fill 1302 -60 26 1328 -53 26 minecraft:white_concrete", "setblock 1308 -60 37 skyblocks:projector[facing=north]", "data merge block 1308 -60 37 {source:\"https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_1MB.mp4\",start:0L,lift:4}", "setblock 1320 -60 33 skyblocks:tv_stand[facing=south]", "fill 1320 -59 33 1321 -58 33 skyblocks:television[facing=south,frame=2]", "setblock 1324 -57 27 skyblocks:tv_wall_mount[facing=south]", "fill 1324 -57 28 1325 -56 28 skyblocks:television[facing=south,frame=1]", "setblock 1317 -60 33 skyblocks:speaker[facing=south]", "setblock 1323 -60 33 skyblocks:speaker[facing=south]", "setblock 1318 -60 34 skyblocks:beat_lamp[colour=1]", "setblock 1326 -60 33 skyblocks:beat_lamp[colour=4]", "fill 1327 -60 30 1327 -59 30 skyblocks:television[facing=south,frame=3]", "data merge block 1300 -60 14 {queue:[{s:\"https://www.youtube.com/watch?v=dQw4w9WgXcQ\",by:\"Dev\"},{s:\"https://example.com/clip.mp4\",by:\"Alex\"}],channels:[\"https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_1MB.mp4\",\"\",\"\",\"\",\"\",\"\",\"\",\"\",\"\"],channel:0}", "setblock 1199 -60 10 skyblocks:singularity{items:[{item:{id:\"minecraft:diamond\",count:1},count:250000L},{item:{id:\"minecraft:gold_ingot\",count:1},count:90000L},{item:{id:\"minecraft:emerald\",count:1},count:42000L},{item:{id:\"minecraft:redstone\",count:1},count:30000L},{item:{id:\"minecraft:lapis_lazuli\",count:1},count:20000L},{item:{id:\"minecraft:iron_ingot\",count:1},count:15000L},{item:{id:\"minecraft:copper_ingot\",count:1},count:9000L},{item:{id:\"minecraft:amethyst_shard\",count:1},count:5000L}],skin:1}", "setblock 1201 -60 10 skyblocks:singularity{items:[{item:{id:\"minecraft:diamond\",count:1},count:250000L},{item:{id:\"minecraft:gold_ingot\",count:1},count:90000L},{item:{id:\"minecraft:emerald\",count:1},count:42000L},{item:{id:\"minecraft:redstone\",count:1},count:30000L},{item:{id:\"minecraft:lapis_lazuli\",count:1},count:20000L},{item:{id:\"minecraft:iron_ingot\",count:1},count:15000L},{item:{id:\"minecraft:copper_ingot\",count:1},count:9000L},{item:{id:\"minecraft:amethyst_shard\",count:1},count:5000L}],skin:2}", "setblock 1203 -60 10 skyblocks:singularity{items:[{item:{id:\"minecraft:diamond\",count:1},count:250000L},{item:{id:\"minecraft:gold_ingot\",count:1},count:90000L},{item:{id:\"minecraft:emerald\",count:1},count:42000L},{item:{id:\"minecraft:redstone\",count:1},count:30000L},{item:{id:\"minecraft:lapis_lazuli\",count:1},count:20000L},{item:{id:\"minecraft:iron_ingot\",count:1},count:15000L},{item:{id:\"minecraft:copper_ingot\",count:1},count:9000L},{item:{id:\"minecraft:amethyst_shard\",count:1},count:5000L}],skin:3}", "setblock 1205 -60 10 skyblocks:whirlpool{fluids:[{fluid:{id:\"minecraft:water\",amount:1},amount:5000000L},{fluid:{id:\"minecraft:lava\",amount:1},amount:3000000L},{fluid:{id:\"skyblocks:vaporwave_liquid\",amount:1},amount:2000000L}],skin:1}", "setblock 1207 -60 10 skyblocks:whirlpool{fluids:[{fluid:{id:\"minecraft:water\",amount:1},amount:5000000L},{fluid:{id:\"minecraft:lava\",amount:1},amount:3000000L},{fluid:{id:\"skyblocks:vaporwave_liquid\",amount:1},amount:2000000L}],skin:2}", "setblock 1211 -60 10 skyblocks:whirlpool{fluids:[{fluid:{id:\"minecraft:water\",amount:1},amount:400000L},{fluid:{id:\"minecraft:lava\",amount:1},amount:300000L}],skin:3}", "setblock 1213 -60 10 skyblocks:whirlpool{fluids:[{fluid:{id:\"minecraft:water\",amount:1},amount:400000L},{fluid:{id:\"minecraft:lava\",amount:1},amount:300000L},{fluid:{id:\"skyblocks:aurora_liquid\",amount:1},amount:300000L},{fluid:{id:\"skyblocks:vaporwave_liquid\",amount:1},amount:300000L}],skin:3}", "setblock 1215 -60 10 skyblocks:whirlpool{fluids:[{fluid:{id:\"minecraft:water\",amount:1},amount:400000L},{fluid:{id:\"minecraft:lava\",amount:1},amount:300000L},{fluid:{id:\"skyblocks:aurora_liquid\",amount:1},amount:300000L},{fluid:{id:\"skyblocks:vaporwave_liquid\",amount:1},amount:300000L}],skin:1}", "setblock 1209 -60 10 skyblocks:whirlpool{fluids:[{fluid:{id:\"minecraft:water\",amount:1},amount:4000000L},{fluid:{id:\"minecraft:lava\",amount:1},amount:3000000L},{fluid:{id:\"skyblocks:vaporwave_liquid\",amount:1},amount:2000000L},{fluid:{id:\"skyblocks:golden_hour_liquid\",amount:1},amount:2000000L},{fluid:{id:\"skyblocks:aurora_liquid\",amount:1},amount:1500000L},{fluid:{id:\"skyblocks:hell_liquid\",amount:1},amount:1500000L},{fluid:{id:\"skyblocks:nebula_liquid\",amount:1},amount:1000000L}],skin:3}", "setblock 1196 -60 5 skyblocks:water_fountain[north=false,east=true,south=true,west=false]", "setblock 1196 -60 6 skyblocks:water_fountain[north=true,east=true,south=true,west=false]", "setblock 1196 -60 7 skyblocks:water_fountain[north=true,east=true,south=false,west=false]", "setblock 1197 -60 5 skyblocks:water_fountain[north=false,east=true,south=true,west=true]", "setblock 1197 -60 6 skyblocks:water_fountain[north=true,east=true,south=true,west=true]", "setblock 1197 -60 7 skyblocks:water_fountain[north=true,east=true,south=false,west=true]", "setblock 1198 -60 5 skyblocks:water_fountain[north=false,east=false,south=true,west=true]", "setblock 1198 -60 6 skyblocks:water_fountain[north=true,east=false,south=true,west=true]", "setblock 1198 -60 7 skyblocks:water_fountain[north=true,east=false,south=false,west=true]", "setblock 1201 -60 4 skyblocks:sky_fountain[north=false,east=true,south=true,west=false]{sky:\"SKYBLOCKS_VAPORWAVE\"}", "setblock 1201 -60 5 skyblocks:sky_fountain[north=true,east=true,south=false,west=false]{sky:\"SKYBLOCKS_VAPORWAVE\"}", "setblock 1202 -60 4 skyblocks:sky_fountain[north=false,east=false,south=true,west=true]{sky:\"SKYBLOCKS_VAPORWAVE\"}", "setblock 1202 -60 5 skyblocks:sky_fountain[north=true,east=false,south=false,west=true]{sky:\"SKYBLOCKS_VAPORWAVE\"}", "setblock 1209 -60 -1 minecraft:gold_block", "summon minecraft:armor_stand 1207.5 -60 2.5 {Rotation:[180f],NoGravity:1b,ShowArms:1b,ArmorItems:[{id:\"minecraft:diamond_boots\",count:1,components:{\"minecraft:trim\":{material:\"skyblocks:sky\",pattern:\"minecraft:coast\"},\"skyblocks:sky_glow\":\"SKYBLOCKS_GOLDEN_HOUR\"}},{id:\"minecraft:diamond_leggings\",count:1,components:{\"minecraft:trim\":{material:\"skyblocks:sky\",pattern:\"minecraft:wild\"},\"skyblocks:sky_glow\":\"SKYBLOCKS_GOLDEN_HOUR\"}},{id:\"minecraft:diamond_chestplate\",count:1,components:{\"minecraft:trim\":{material:\"skyblocks:sky\",pattern:\"minecraft:sentry\"},\"skyblocks:sky_glow\":\"SKYBLOCKS_GOLDEN_HOUR\"}},{id:\"minecraft:diamond_helmet\",count:1,components:{\"minecraft:trim\":{material:\"skyblocks:sky\",pattern:\"minecraft:eye\"},\"skyblocks:sky_glow\":\"SKYBLOCKS_GOLDEN_HOUR\"}}]}",
            // a Sky Rift and a Sky Beacon
            "setblock 1226 -60 -2 skyblocks:sky_rift{sky:\"SKYBLOCKS_GOLDEN_HOUR\"}", "setblock 1222 -60 -2 skyblocks:sky_beacon{sky:\"SPACE\"}",
            // studio skies 4 (dawn: day and night) and 6 (storm: rain and lightning)
            "fill 1214 -60 8 1216 -57 8 skyblocks:studio_4_slab[type=double]", "fill 1217 -60 8 1219 -57 8 skyblocks:studio_6_slab[type=double]",
            "fill 1215 -60 3 1219 -60 3 skyblocks:studio_1_stairs[facing=south]", "fill 1215 -59 4 1219 -59 4 skyblocks:studio_1_stairs[facing=south]",
            "fill 1215 -60 4 1219 -60 4 skyblocks:studio_1_slab[type=double]",
            "fill 1221 -60 4 1225 -56 4 skyblocks:studio_2_slab[type=double]", "fill 1221 -60 6 1225 -56 6 minecraft:stone_bricks",
            "#paint 1221 -60 6 1225 -56 6 north SKYBLOCKS_STUDIO_3", "forceload add 1495 -5 1535 20", "fill 1495 -60 -5 1535 -40 20 minecraft:air", "fill 1495 -61 -5 1535 -61 20 minecraft:grass_block", "fill 1505 -55 4 1510 -54 7 skyblocks:cloud", "fill 1506 -53 5 1508 -53 6 skyblocks:cloud", "setblock 1504 -55 5 skyblocks:cloud", "setblock 1511 -54 5 skyblocks:cloud", "fill 1514 -55 4 1516 -55 6 skyblocks:rain_cloud", "fill 1514 -61 4 1516 -61 6 minecraft:farmland", "fill 1514 -60 4 1516 -60 6 minecraft:wheat[age=5]", "fill 1520 -55 4 1522 -55 6 skyblocks:snow_cloud", "fill 1526 -55 4 1528 -55 6 skyblocks:storm_cloud", "setblock 1527 -56 5 minecraft:redstone_lamp", "forceload add 1530 -20 1640 30", "fill 1530 -60 -20 1640 -40 30 minecraft:air", "setblock 1541 -63 4 minecraft:diamond_ore", "setblock 1538 -63 5 minecraft:gold_ore", "setblock 1542 -62 7 minecraft:redstone_ore", "setblock 1539 -63 8 minecraft:emerald_ore", "setblock 1540 -62 2 minecraft:iron_ore", "setblock 1540 -60 -5 skyblocks:quarry[facing=south]", "data merge block 1540 -60 -5 {area:[I;16,16,4],skin:0,running:1b,status:1,upgrades:{Size:4,Items:[{Slot:0,id:\"skyblocks:quarry_speed_upgrade\",count:1}]}}", "setblock 1556 -63 4 minecraft:diamond_ore", "setblock 1553 -63 5 minecraft:gold_ore", "setblock 1557 -62 7 minecraft:redstone_ore", "setblock 1554 -63 8 minecraft:emerald_ore", "setblock 1555 -62 2 minecraft:iron_ore", "setblock 1555 -60 -5 skyblocks:quarry[facing=south]", "data merge block 1555 -60 -5 {area:[I;16,16,4],skin:1,running:1b,status:1,upgrades:{Size:4,Items:[{Slot:0,id:\"skyblocks:quarry_speed_upgrade\",count:1}]}}", "setblock 1571 -63 4 minecraft:diamond_ore", "setblock 1568 -63 5 minecraft:gold_ore", "setblock 1572 -62 7 minecraft:redstone_ore", "setblock 1569 -63 8 minecraft:emerald_ore", "setblock 1570 -62 2 minecraft:iron_ore", "setblock 1570 -60 -5 skyblocks:quarry[facing=south]", "data merge block 1570 -60 -5 {area:[I;16,16,4],skin:2,running:1b,status:1,upgrades:{Size:4,Items:[{Slot:0,id:\"skyblocks:quarry_speed_upgrade\",count:1}]}}", "setblock 1586 -63 4 minecraft:diamond_ore", "setblock 1583 -63 5 minecraft:gold_ore", "setblock 1587 -62 7 minecraft:redstone_ore", "setblock 1584 -63 8 minecraft:emerald_ore", "setblock 1585 -62 2 minecraft:iron_ore", "setblock 1585 -60 -5 skyblocks:quarry[facing=south]", "setblock 1600 -60 -5 skyblocks:quarry[facing=south]", "setblock 1615 -60 -5 skyblocks:quarry[facing=south]", "data merge block 1615 -60 -5 {area:[I;8,8,3],skin:5,running:1b,status:1,pick:\"minecraft:netherite_pickaxe\"}", "setblock 1630 -60 -5 skyblocks:quarry[facing=south]", "data merge block 1630 -60 -5 {area:[I;3,3,2],skin:5,running:0b,status:0,pick:\"minecraft:diamond_pickaxe\"}", "forceload add 1645 -10 1690 25", "fill 1645 -60 -10 1690 -40 25 minecraft:air", "fill 1650 -63 0 1662 -61 14 minecraft:smooth_quartz", "fill 1651 -62 1 1661 -61 13 minecraft:water", "setblock 1656 -61 0 skyblocks:wave_machine[facing=south]", "summon minecraft:boat 1656.5 -60.2 8.5", "fill 1670 -60 3 1671 -59 3 skyblocks:frosted_glass", "fill 1675 -60 3 1676 -59 3 skyblocks:magnifying_glass", "fill 1680 -60 3 1681 -59 3 skyblocks:rippled_glass", "fill 1668 -60 7 1683 -58 7 minecraft:bookshelf", "fill 1668 -60 6 1683 -60 6 minecraft:red_wool", "fill 1670 -59 6 1672 -59 6 minecraft:yellow_wool", "fill 1677 -59 6 1679 -59 6 minecraft:lime_wool", "setblock 1675 -59 6 minecraft:sea_lantern", "setblock 1681 -59 6 minecraft:blue_wool", "data merge block 1585 -60 -5 {area:[I;16,16,4],skin:3,running:1b,status:1,upgrades:{Size:4,Items:[{Slot:0,id:\"skyblocks:quarry_speed_upgrade\",count:1},{Slot:1,id:\"skyblocks:quarry_ore_radar_upgrade\",count:1}]}}", "data merge block 1600 -60 -5 {area:[I;16,16,4],skin:4,running:1b,status:1,upgrades:{Size:4,Items:[{Slot:0,id:\"skyblocks:quarry_speed_upgrade\",count:1},{Slot:1,id:\"skyblocks:quarry_ore_radar_upgrade\",count:1}]}}", "fill 1499 -57 -1 1505 -57 1 minecraft:dark_oak_planks", "setblock 1500 -58 0 skyblocks:wind_chimes[hanging=true]", "setblock 1502 -58 0 skyblocks:wind_chimes[hanging=true]", "setblock 1504 -58 0 skyblocks:wind_chimes[hanging=true]", "setblock 1507 -60 0 skyblocks:wind_chimes[hanging=false]", "#chimes 1500 -58 0 https://raw.githubusercontent.com/cuthbertLab/music21/master/music21/omr/k525MIDIMvt1.mid", "#chimes 1502 -58 0 https://raw.githubusercontent.com/librosa/data/main/audio/Kevin_MacLeod_-_Vibe_Ace.hq.ogg", "#chimes 1504 -58 0 https://www.youtube.com/watch?v=aqz-KE-bpKQ",
            // the photo things (PhotoTest): a tripod (its camera facing south, sepia), an album on a lectern, a few flowers
            "fill 1895 -60 -3 1906 -60 8 minecraft:air", "#tripod 1900 -60 0 0 6 2", "#albumlectern 1902 -60 0 south",
            "setblock 1898 -60 1 minecraft:poppy", "setblock 1899 -60 -1 minecraft:oxeye_daisy", "setblock 1903 -60 2 minecraft:cornflower",
            "fill 1897 -60 -3 1903 -57 -3 minecraft:spruce_planks",
            // two power cores and a core monitor (PowerTest), and a wall behind the monitor (once their chunks are loaded: #cores)
            "#cores", "fill 1951 -60 -3 1955 -57 -3 minecraft:polished_deepslate",
            // a time crystal farm (TimeTest)
            "#timefarm",
            // the water and tanks upgrades (GroupOneTest): waterfalls on a wall, a bamboo spout by a pond, caustics under a
            // ceiling, a bridge over a pond
            "#g1falls", "#g1bamboo", "#g1caustics", "#g1bridge",
            // the weather and sky upgrades (GroupTwoTest): rain glass, four ways wet
            "#g2glass", "#g2puddles",
    };
    /** The newer things (SKYBLOCKS_RENDER_SET=new: only these), well away from the rest. */
    static final boolean NEW = "new".equals(System.getenv("SKYBLOCKS_RENDER_SET"));
    private static final String[] NEW_SCENE = {
            "forceload add 190 -10 300 60", // (far from where the world starts: loaded, so things can be put there)
            // a claw machine and an arcade cabinet
            "setblock 200 -60 0 skyblocks:claw_machine[facing=north,half=lower]", "setblock 200 -59 0 skyblocks:claw_machine[facing=north,half=upper]",
            "setblock 270 -60 0 skyblocks:arcade[facing=north,half=lower]", "setblock 270 -59 0 skyblocks:arcade[facing=north,half=upper]",
            // painted cabinets beside it (yellow, blue, red), and a wall of big screens over them
            "setblock 272 -60 0 skyblocks:arcade[facing=north,half=lower,color=5]", "setblock 272 -59 0 skyblocks:arcade[facing=north,half=upper,color=5]",
            "setblock 273 -60 0 skyblocks:arcade[facing=north,half=lower,color=12]", "setblock 273 -59 0 skyblocks:arcade[facing=north,half=upper,color=12]",
            "setblock 268 -60 0 skyblocks:arcade[facing=north,half=lower,color=15]", "setblock 268 -59 0 skyblocks:arcade[facing=north,half=upper,color=15]",
            "fill 267 -57 1 274 -54 1 skyblocks:big_screen[facing=north]",
            // every plushie
            "setblock 280 -60 0 skyblocks:plushie_cat[facing=north]", "setblock 281 -60 0 skyblocks:plushie_ember[facing=north]",
            "setblock 282 -60 0 skyblocks:plushie_frost[facing=north]", "setblock 283 -60 0 skyblocks:plushie_moss[facing=north]",
            "setblock 284 -60 0 skyblocks:plushie_bloom[facing=north]", "setblock 285 -60 0 skyblocks:plushie_frog[facing=north]",
            "setblock 286 -60 0 skyblocks:plushie_axolotl[facing=north]", "setblock 287 -60 0 skyblocks:plushie_clownfish[facing=north]",
            "setblock 288 -60 0 skyblocks:plushie_blue_tang[facing=north]", "setblock 289 -60 0 skyblocks:plushie_goldfish[facing=north]",
            "setblock 290 -60 0 skyblocks:plushie_angelfish[facing=north]", "setblock 291 -60 0 skyblocks:plushie_shark[facing=north]",
            "setblock 292 -60 0 skyblocks:plushie_octopus[facing=north]", "setblock 293 -60 0 skyblocks:plushie_crab[facing=north]",
            "setblock 294 -60 0 skyblocks:plushie_ocean_sunfish[facing=north]",
            // neon tubes: along the floor, up a wall (round the corner), along a ceiling
            "fill 200 -60 6 204 -60 6 skyblocks:neon_tube[down=true,color=cyan]",
            "fill 200 -60 11 204 -56 11 minecraft:stone_bricks",
            "fill 200 -60 10 204 -60 10 skyblocks:neon_tube[down=true,south=true,color=pink]",
            "fill 202 -59 10 202 -57 10 skyblocks:neon_tube[down=false,south=true,color=pink]",
            "fill 205 -60 11 208 -56 11 minecraft:stone_bricks", "fill 206 -60 7 206 -60 9 skyblocks:neon_tube[down=true,color=yellow]",
            "setblock 206 -60 10 skyblocks:neon_tube[down=true,south=true,color=yellow]",
            "fill 206 -59 10 206 -57 10 skyblocks:neon_tube[down=false,south=true,color=yellow]",
            "fill 199 -55 6 205 -55 9 minecraft:stone_bricks",
            "fill 200 -56 8 204 -56 8 skyblocks:neon_tube[down=false,up=true,color=lime]",
            // light bridges: round a bender; a ramp; an arch; a tunnel; a wall; a wide moving walkway with rails and stars
            "setblock 220 -60 10 skyblocks:light_bridge_emitter[facing=east]", "setblock 226 -60 10 skyblocks:light_bridge_bender[facing=west,radius=2]",
            "setblock 226 -60 4 skyblocks:light_bridge_emitter[facing=south]",
            "setblock 232 -60 10 skyblocks:light_bridge_emitter[facing=east]", "fill 240 -61 10 240 -57 10 minecraft:stone_bricks",
            "setblock 240 -56 10 skyblocks:light_bridge_emitter[facing=west]",
            "setblock 232 -60 20 skyblocks:light_bridge_emitter[facing=east]{mode:1}", "setblock 244 -60 20 skyblocks:light_bridge_emitter[facing=west]{mode:1}",
            "setblock 232 -60 30 skyblocks:light_bridge_emitter[facing=east,color=3]{mode:4,colour:3847130}",
            "setblock 244 -60 30 skyblocks:light_bridge_emitter[facing=west,color=3]{mode:4,colour:3847130}",
            "setblock 232 -60 40 skyblocks:light_bridge_emitter[facing=east,color=14]{mode:3,colour:11546150,pattern:1}",
            "setblock 244 -60 40 skyblocks:light_bridge_emitter[facing=west,color=14]{mode:3,colour:11546150,pattern:1}",
            "setblock 232 -60 50 skyblocks:light_bridge_emitter[facing=east]{mode:2,width:2,rails:1b,pattern:4}",
            "setblock 244 -60 50 skyblocks:light_bridge_emitter[facing=west]{mode:2,width:2,rails:1b,pattern:4}",
            // terrariums: four joined into one big desert tank, and a jungle one on its own
            "setblock 250 -60 0 skyblocks:terrarium[scene=0,north=false,west=false,east=true,south=true]",
            "setblock 251 -60 0 skyblocks:terrarium[scene=0,north=false,west=true,east=false,south=true]",
            "setblock 250 -60 1 skyblocks:terrarium[scene=0,north=true,west=false,east=true,south=false]",
            "setblock 251 -60 1 skyblocks:terrarium[scene=0,north=true,west=true,east=false,south=false]",
            "setblock 254 -60 0 skyblocks:terrarium[scene=1]",
            // teleport pads with names
            "setblock 260 -60 0 skyblocks:teleport_pad[color=5]{name:\"Home\"}", "setblock 262 -60 0 skyblocks:teleport_pad[color=5]{name:\"Mine\"}",
            "setblock 264 -60 0 skyblocks:teleport_pad[color=14]{name:\"Farm\"}",
            // the garden: raked zen sand (lines, waves, a ring round stones), bonsais of each style, a sunken hot spring,
            // OIIA cats (standing, sitting), photos (on a wall, standing); a map table (and a big one of four) over built land
            "forceload add 320 -70 450 70",
            "fill 330 -61 0 336 -61 1 skyblocks:zen_sand[pattern=lines_x]", "fill 330 -61 5 336 -61 6 skyblocks:zen_sand[pattern=waves_x]",
            "fill 330 -61 2 331 -61 4 skyblocks:zen_sand[pattern=lines_z]", "fill 335 -61 2 336 -61 4 skyblocks:zen_sand[pattern=waves_z]",
            "setblock 332 -61 2 skyblocks:zen_sand[pattern=ring_nw]", "setblock 333 -61 2 skyblocks:zen_sand[pattern=ring_n]",
            "setblock 334 -61 2 skyblocks:zen_sand[pattern=ring_ne]", "setblock 332 -61 3 skyblocks:zen_sand[pattern=ring_w]",
            "setblock 333 -61 3 skyblocks:zen_sand[pattern=ring]", "setblock 334 -61 3 skyblocks:zen_sand[pattern=ring_e]",
            "setblock 332 -61 4 skyblocks:zen_sand[pattern=ring_sw]", "setblock 333 -61 4 skyblocks:zen_sand[pattern=ring_s]",
            "setblock 334 -61 4 skyblocks:zen_sand[pattern=ring_se]", "setblock 333 -60 3 skyblocks:zen_stone[rocks=2]",
            "setblock 330 -60 6 skyblocks:zen_stone[rocks=1]", "setblock 336 -60 0 skyblocks:zen_stone[rocks=0]",
            "setblock 330 -60 9 skyblocks:bonsai[kind=oak,age=4,style=upright,facing=north]",
            "setblock 332 -60 9 skyblocks:bonsai[kind=cherry,age=4,style=cascade,facing=north]",
            "setblock 334 -60 9 skyblocks:bonsai[kind=azalea,age=4,style=clouds,facing=north]",
            "setblock 336 -60 9 skyblocks:bonsai[kind=spruce,age=3,style=windswept,facing=north]",
            "setblock 338 -60 9 skyblocks:bonsai[kind=birch,age=4,style=round,facing=north]",
            "setblock 340 -60 9 skyblocks:bonsai[kind=jungle,age=1,style=upright,facing=north]",
            "setblock 330 -60 12 skyblocks:bonsai[kind=oak,age=4,style=natural,facing=north]",
            "setblock 332 -60 12 skyblocks:bonsai[kind=cherry,age=4,style=natural,facing=north]",
            "setblock 334 -60 12 skyblocks:bonsai[kind=spruce,age=4,style=natural,facing=north]",
            "setblock 336 -60 12 skyblocks:bonsai[kind=azalea,age=4,style=natural,facing=north]",
            "setblock 338 -60 12 skyblocks:bonsai[kind=dark_oak,age=3,style=natural,facing=north]",
            "setblock 342 -61 0 skyblocks:hot_spring[east=true,south=true]", "setblock 343 -61 0 skyblocks:hot_spring[east=true,west=true,south=true]",
            "setblock 344 -61 0 skyblocks:hot_spring[west=true,south=true]", "setblock 342 -61 1 skyblocks:hot_spring[east=true,north=true]",
            "setblock 343 -61 1 skyblocks:hot_spring[east=true,west=true,north=true]", "setblock 344 -61 1 skyblocks:hot_spring[west=true,north=true]",
            "summon skyblocks:oiia_cat 338.5 -60 3.5 {NoAI:1b,Rotation:[180f,0f]}", "summon skyblocks:oiia_cat 339.7 -60 4.6 {NoAI:1b,Sitting:1b,Rotation:[150f,0f]}",
            "fill 344 -60 10 349 -57 10 minecraft:stone_bricks", "#photo 345 -59 9 north false", "#photo 348 -60 8 north true",
            "fill 352 -60 12 362 -56 12 minecraft:stone_bricks", "#photo 354 -58 11 north false medium", "#photo 359 -58 11 north false large",
            "#photo 353 -60 8 north true medium", "#photo 357 -60 8 north true large",
            // the cat's things, a cat at each: napping in its bed, scratching, eating, in a box, up its tree; a cat flap; yarn; a named cat
            "setblock 370 -60 2 skyblocks:cat_bed[facing=south,color=light_blue]", "setblock 373 -60 2 skyblocks:scratching_post",
            "setblock 376 -60 2 skyblocks:cat_bowl[food=3,color=pink]", "setblock 379 -60 2 skyblocks:cardboard_box",
            "setblock 382 -60 2 skyblocks:cat_tree[facing=south,half=lower]", "setblock 382 -59 2 skyblocks:cat_tree[facing=south,half=upper]",
            "fill 385 -60 1 389 -58 1 minecraft:stone_bricks", "setblock 387 -60 1 skyblocks:cat_flap[facing=south,open=true]{material:{Name:\"minecraft:stone_bricks\"}}",
            "setblock 388 -60 4 skyblocks:cat_flap[facing=south]", "setblock 389 -60 4 skyblocks:cat_bowl", "setblock 390 -60 4 skyblocks:cat_bed",
            "summon skyblocks:oiia_cat 370.5 -59.8 2.5 {NoAI:1b,Owner:[I;1,2,3,4],Mood:1b,Rotation:[20f,0f]}",
            "summon skyblocks:oiia_cat 373.5 -60 3.15 {NoAI:1b,Owner:[I;1,2,3,4],Mood:3b,CollarColor:4b,Rotation:[180f,0f]}",
            "summon skyblocks:oiia_cat 376.5 -60 3.2 {NoAI:1b,Owner:[I;1,2,3,4],Mood:4b,CollarColor:5b,Rotation:[180f,0f]}",
            "summon skyblocks:oiia_cat 379.5 -59.94 2.5 {NoAI:1b,Owner:[I;1,2,3,4],Mood:5b,CollarColor:10b,Rotation:[10f,0f]}",
            "summon skyblocks:oiia_cat 382.5 -58.12 2.5 {NoAI:1b,Owner:[I;1,2,3,4],Mood:6b,CollarColor:1b,Rotation:[0f,0f]}",
            "summon skyblocks:oiia_cat 374.5 -60 5.5 {NoAI:1b,Owner:[I;1,2,3,4],CollarColor:11b,CustomName:'\"Mochi\"',Rotation:[15f,0f]}",
            "summon skyblocks:yarn_ball 371.6 -60 4.6",
            // crystal geode lamps in a stone room (rainbow, amethyst)
            "fill 393 -61 -4 401 -55 4 minecraft:smooth_stone hollow", "fill 397 -60 4 397 -59 4 minecraft:air",
            "setblock 395 -60 0 skyblocks:geode_lamp[crystal=4]", "setblock 399 -60 -1 skyblocks:geode_lamp[crystal=0]",
            // infusion altars holding shader-painted swords (galaxy blade, magma hilt; holo foil / aurora), and one dropped
            "setblock 404 -60 0 skyblocks:infusion_altar{item:{id:\"minecraft:diamond_sword\",count:1,components:{\"skyblocks:shader_paint\":{w:16,h:16,pixels:[B;0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b]}}}}",
            "setblock 407 -60 0 skyblocks:infusion_altar{item:{id:\"minecraft:netherite_sword\",count:1,components:{\"skyblocks:shader_paint\":{w:16,h:16,pixels:[B;0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,0b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,0b,5b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,16b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,5b,16b,5b,16b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b]}}}}",
            "setblock 410 -60 0 skyblocks:infusion_altar{item:{id:\"minecraft:diamond_sword\",count:1,components:{\"skyblocks:shader_paint\":{w:16,h:16,pixels:[B;0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,21b,21b,21b,21b,21b,21b,21b,0b,0b,0b,0b,0b,0b,0b,0b,42b,42b,42b,42b,42b,42b,42b,0b,0b,0b,0b,0b,0b,0b,0b,42b,42b,42b,42b,42b,42b,42b,0b,0b,0b,0b,0b,0b,0b,0b,42b,42b,42b,42b,42b,42b,42b,0b,0b,0b,0b,0b,0b,0b,0b,0b,42b,42b,42b,42b,42b,42b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,42b,42b,42b,42b,42b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,42b,42b,42b,42b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b]}}}}",
            "setblock 413 -60 0 skyblocks:infusion_altar{item:{id:\"minecraft:diamond_sword\",count:1,components:{\"skyblocks:shader_paint\":{w:16,h:16,pixels:[B;0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,41b,41b,41b,41b,41b,41b,41b,0b,0b,0b,0b,0b,0b,0b,0b,39b,39b,39b,39b,39b,39b,39b,0b,0b,0b,0b,0b,0b,0b,0b,39b,39b,39b,39b,39b,39b,39b,0b,0b,0b,0b,0b,0b,0b,0b,39b,39b,39b,39b,39b,39b,39b,0b,0b,0b,0b,0b,0b,0b,0b,0b,39b,39b,39b,39b,39b,39b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,39b,39b,39b,39b,39b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,39b,39b,39b,39b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b]}}}}",
            "summon item 405.5 -60 2 {Item:{id:\"minecraft:diamond_sword\",count:1,components:{\"skyblocks:shader_paint\":{w:16,h:16,pixels:[B;0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,1b,1b,1b,1b,1b,1b,1b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,9b,9b,9b,9b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b,0b]}}},PickupDelay:32767s,Age:-32768s}",
            // armour painted with skies, worn by armour stands (painted as worn: stripes, redrawn pixels, checks; or left to their icons: all over, round the edges), and an altar with a chestplate
            armourStandA(), armourStandB(), armourAltar(),
    };
    private static final String[] NEW_SPOTS = {"200.5 -59.2 -3 0 18", "open 200 -60 0 200.5 -60 -1.6 0 15", "283.5 -59.6 -2.4 0 32",
            "290.5 -59.6 -2.4 0 32", "286.5 -60 -1.2 0 30", "202.5 -58.5 2.6 0 22", "night 202.5 -58.5 2.6 0 22", "229 -56 13 130 35",
            "night 229 -56 13 130 35", "236 -58 2 0 10", "238 -58 12 0 10", "238 -58 22 0 8", "night 238 -58 22 0 8", "238 -58 32 0 8",
            "238 -57 43 0 20", "251 -59 -3 0 30", "254.5 -59 -2.2 0 32", "262 -59 -3 0 30", "open 260 -60 0 260.5 -60 -1.5 0 30",
            "open 220 -60 10 219.5 -60 8 0 30", "playpick 7 open 270 -60 0 270.5 -60 -1.6 0 10", "play 7 open 270 -60 0 270.5 -60 -1.6 0 10",
            "play 3 open 270 -60 0 270.5 -60 -1.6 0 10", "playmoves 7 open 270 -60 0 270.5 -60 -1.6 0 10", "controls open 270 -60 0 270.5 -60 -1.6 0 10",
            "334 -58 -4 0 32", "333.5 -57.6 0.8 0 72", "335 -59.6 6.6 0 18", "331.5 -59.8 7.7 0 24", "334.5 -59.8 7.7 0 24", "343.5 -59.2 -2.2 0 38",
            "night 343.5 -59.2 -2.2 0 38", "338.8 -59.6 1.4 0 18", "346.5 -59.5 6.4 0 10",
            "catwalk 338.8 -59.6 1.4 0 18", "catwalk 340.6 -59.7 3.2 90 12", "holdphoto 333.5 -60 -3 0 8", "holdcamera 333.5 -60 -3 0 8", "356.5 -59.4 4.5 0 8", "night 356.5 -59.4 4.5 0 8", "334 -59.5 10.2 0 22", "331 -59.7 10.9 0 25", 
            "376 -58.3 8.8 180 22", "373.5 -59.35 5.4 180 12", "376.5 -59.35 5.4 180 15", "379.5 -59.1 4.4 180 32", "382.5 -57.6 5.6 180 12",
            "370.5 -59.2 4.6 180 30", "374.5 -59.45 7.0 180 4", "372 -59.6 6.2 200 18", "387.5 -59.2 4.2 180 8", "night 397.5 -58.5 3.3 180 25", "397 -58.2 3.3 160 10", "405.5 -58.6 3.4 180 18", "405.5 -59.2 3.6 180 28", "411.5 -58.6 3.4 180 18", 
            "watch 7 open 270 -60 0 270.5 -58.6 -7 0 3", "watch 7 open 270 -60 0 270.5 -59.3 -1.1 0 52", "watch 7 open 270 -60 0 night 270.5 -58.6 -7 0 3",
            "418 -59.1 3.9 180 10", "416.5 -58.7 2.2 180 14", "419.5 -58.7 2.2 180 14", "418 -59.1 -2.9 0 10", "night 418 -59.1 3.9 180 10",
            "worn open 422 -60 0 422.5 -60 -1.6 0 15", "wornflat open 422 -60 0 422.5 -60 -1.6 0 15", "open 422 -60 0 422.5 -60 -1.6 0 15"};
    // ---- (painted armour) ----

    /** NBT of an ArmorPaint, w x h: style(x, y) on each pixel; colour(x, y) (0: as it was), or none. */
    private static String armourPaint(int w, int h, java.util.function.IntBinaryOperator style, @org.jetbrains.annotations.Nullable java.util.function.IntBinaryOperator colour) {
        StringBuilder b = new StringBuilder("{w:").append(w).append(",h:").append(h).append(",skies:[B;");
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int s = style.applyAsInt(x, y);
                b.append((byte) (s >> 8)).append("b,").append((byte) s).append("b,");
            }
        }
        b.setLength(b.length() - 1);
        b.append(']');
        if (colour != null) {
            b.append(",argb:[B;");
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int c = colour.applyAsInt(x, y);
                    b.append((byte) (c >>> 24)).append("b,").append((byte) (c >> 16)).append("b,").append((byte) (c >> 8)).append("b,").append((byte) c).append("b,");
                }
            }
            b.setLength(b.length() - 1);
            b.append(']');
        }
        return b.append('}').toString();
    }

    /** NBT of an icon's ShaderPaint (16 x 16): the first `count` pixels (row by row) painted with style. */
    private static String iconPaint(int count, int style) {
        StringBuilder b = new StringBuilder("{w:16,h:16,pixels:[B;");
        for (int i = 0; i < 256; i++) {
            int s = i < count ? style : 0;
            b.append((byte) (s >> 8)).append("b,").append((byte) s).append("b,");
        }
        b.setLength(b.length() - 1);
        return b.append("]}").toString();
    }

    private static String piece(String id, String components) {
        return "{id:\"minecraft:" + id + "\",count:1,components:{" + components + "}}";
    }

    private static String armourStandGlass() {
        return "summon armor_stand 543.5 -60 0.5 {NoGravity:1b,ShowArms:1b,NoBasePlate:1b,Rotation:[0f,0f],ArmorItems:[{},{},"
                + piece("diamond_chestplate", "\"skyblocks:armor_paint\":" + armourPaint(64, 32, (x, y) -> 0, (x, y) -> 0x7090D0FF)) + ","
                + piece("diamond_helmet", "\"skyblocks:armor_paint\":" + armourPaint(64, 32, (x, y) -> 0, (x, y) -> (y & 2) == 0 ? 0x60FF80C0 : 0)) + "]}";
    }

    /** A sword redrawn see-through (16 x 16, ARGB): its blade a pale ghost. */
    private static String glassSword() {
        StringBuilder b = new StringBuilder("{w:16,h:16,argb:[B;");
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int c = Math.abs(x + y - 15) <= 1 && x >= 2 && x <= 14 ? (x > 10 ? 0x80B0F0FF : 0xFF5A3A22) : 0;
                b.append((byte) (c >>> 24)).append("b,").append((byte) (c >> 16)).append("b,").append((byte) (c >> 8)).append("b,").append((byte) c).append("b,");
            }
        }
        b.setLength(b.length() - 1);
        return b.append("]}").toString();
    }

    private static String armourStandA() {
        return "summon armor_stand 416.5 -60 0.5 {NoGravity:1b,ShowArms:1b,NoBasePlate:1b,Rotation:[0f,0f],ArmorItems:["
                + piece("diamond_boots", "\"skyblocks:armor_paint\":" + armourPaint(64, 32, (x, y) -> 0, (x, y) -> (x + y) % 3 == 0 ? 0xFFFFC030 : 0)) + ","
                + piece("diamond_leggings", "\"skyblocks:armor_paint\":" + armourPaint(64, 32, (x, y) -> ((x + y) >> 1 & 1) == 0 ? 48 : 0, null)) + ","
                + piece("diamond_chestplate", "\"skyblocks:shader_paint\":" + iconPaint(256, 96)) + ","
                + piece("diamond_helmet", "\"skyblocks:shader_paint\":" + iconPaint(30, 64)) + "]}";
    }

    private static String armourStandB() {
        return "summon armor_stand 419.5 -60 0.5 {NoGravity:1b,ShowArms:1b,NoBasePlate:1b,Rotation:[0f,0f],ArmorItems:["
                + piece("golden_boots", "\"skyblocks:shader_paint\":" + iconPaint(256, 112)) + ",{},"
                + piece("iron_chestplate", "\"skyblocks:armor_paint\":" + armourPaint(64, 32, (x, y) -> ((x >> 1) + (y >> 1) & 1) == 0 ? 32 : 0,
                        (x, y) -> x % 4 == 0 ? 0xFF9040E0 : 0)) + ","
                + piece("leather_helmet", "\"minecraft:dyed_color\":{rgb:3361970},\"skyblocks:armor_paint\":" + armourPaint(64, 32, (x, y) -> 145, null)) + "]}";
    }

    private static String armourAltar() {
        return "setblock 422 -60 0 skyblocks:infusion_altar{item:" + piece("diamond_chestplate", "\"skyblocks:shader_paint\":" + iconPaint(60, 64)
                + ",\"skyblocks:armor_paint\":" + armourPaint(64, 32, (x, y) -> ((x + y) >> 1 & 1) == 0 ? 96 : 0, null)) + "}";
    }

    private static int playGame = -1, pulseWait, pulseRode, testGameKind, testGameB;
    private static float testGameA;
    private static boolean pickOnly, controls, moveList, watch;
    /** (the picture a cabinet sends, given back to its own player too: there's nobody else here to see it) */
    static boolean keepPicture() {
        return ON && watch;
    }

    private static String[] spots() {
        return NEW ? NEW_SPOTS : SPOTS;
    }

    /** Where the player stands for each picture: x y z yaw pitch ("night " first: at night). */
    private static net.minecraft.core.BlockPos clickAt;
    private static boolean mirrorUi;
    /** "burn x y z": a redstone block put there at tick 90 (a phase wall caught opening); "sonar": a pulse sent at tick 75;
     *  "echo": things tagged echo nudged along every 3 ticks (an echo field's ghosts behind them). */
    private static net.minecraft.core.BlockPos burnAt;
    private static boolean sonarTest, echoTest, arrowTest;
    private static long timedFrames, timedFrom;
    private static int aqTest;
    private static final String[] SPOTS = {"0.5 -60 -6.5 0 15", "itemswhole 0.5 -60 -6.5 0 15", "0.5 -60 1.6 0 20", "night 0.5 -60 1.6 0 20", "0.5 -59 5.6 0 40", "night 0.5 -59 5.6 0 40", "0.5 -59.5 8.5 0 8", "night 0.5 -59.5 8.5 0 8", "-2.5 -59.3 10.4 0 30", "-4 -58 18.3 0 55", "night -4 -58 18.3 0 55", "rain -4 -58 18.3 0 55", "4.5 -58 18.3 0 55", "night 4.5 -58 18.3 0 55", "night 0.5 -57 20.5 0 -8", "0.5 -59 27 0 10", "night 0.5 -59 27 0 10", "-4 -59.5 33.3 0 15", "3 -59.5 33.3 0 15", "-4.3 -59.4 34.7 0 22", "3.3 -59.4 34.7 0 22", "2.5 -59.6 12.3 0 23", "1 -59.3 2.9 0 45", "-3 -60 40 0 30", "1 -59.5 39.5 0 10", "night 1 -59.5 39.5 0 10", "-5.5 -60 45 0 5", "0.5 -59.5 52 0 12", "9 -55.5 45 0 6", "-30.5 -57 1 0 10", "-12.6 -58.9 10.1 0 10", "click -12 -60 10 -11.5 -60 8 0 25", "open 3 -60 -3 3.5 -60 -5.5 0 20", "open -12 -60 4 -11.5 -60 2 0 25", "-2 -60 -6.2 0 28", "-5 -59.5 -7.6 0 12", "1 -60 -10.5 180 5", "night 1 -60 -10.5 180 5", "1 -60 -10.5 180 5", "farportal 1 -60 -10.5 180 5", "farportal 3.6 -60 -11.8 160 5", "farportal -1.8 -60 -11.5 200 5", "20.5 -59 -15.5 180 8", "night 20.5 -59 -15.5 180 8", "22.4 -57.2 -20.2 160 22", "20.5 -60 -21.2 180 -12", "20.5 -59.5 -20.2 180 -18", "62.5 -59 -16 180 8", "62.5 -51 -20.5 180 72", "72.5 -45 -11 180 45", "fabulous 72.5 -45 -11 180 45", "81 -45 -14 136 45", "fabulous 81 -45 -14 136 45", "fabulous 72.5 -51 -21.5 180 80", "fabulous 72.5 -57 -17.9 180 -5", "72.5 -60 -17.8 180 -14", "75.5 -60 -17.8 205 -8", "72.5 -59 -20.3 180 35", "74 -59 -20.5 220 10", "62.5 -59 -30 0 8", "69 -59 -22.5 90 8", "56 -59 -22.5 -90 8", "67 -60 -18 135 2", "57.5 -57 -28 -45 20", "58.5 -59 -11.5 180 40", "open 58 -60 -14 58.5 -60 -11.5 180 30", "41.5 -59 -42.5 18 -42", "43.5 -59 -43 37 -30", "40.5 -59 -39.2 0 -88", "40.5 -59 -43.2 0 -18", "42.4 -59 -39.5 70 -40", "42.9 -59 -39.5 70 -40", "43.4 -59 -39.5 70 -40", "37.5 -59 -42.6 -35 -8", "nodepth 41.5 -59 -42.5 18 -42", "nodepth 43.5 -59 -43 37 -30", "38 -59 -33 175 -20", "night 11.5 -60 -8 0 5", "11.5 -59 3.5 -45 15", "11.5 -59 3.5 -45 -25", "10.5 -59.6 -7.8 0 8", "-12.5 -59.3 2.7 0 38", "-12.5 -59.0 5.6 0 15", "night -12.5 -59.0 5.6 0 15", "-17 -59 16 -10 0", "-17 -59 16 10 0", "burst 1 -56 -2 180 10", "burst 1 -53 8 180 12", "burst 1 -50 20 180 13", "burst move 1 -56 -2 180 10", "burst move 1 -53 8 180 12", "farportal burst 1 -53 8 180 12", "farportal burst move 1 -53 8 180 12", "-11 -59 -10 180 5", "burst -11 -56 -3 180 10", "burst move -11 -56 -3 180 10", "burst move -11 -59 -9 180 4", "nobridge -11 -59 -10 180 5", "nobridge burst move -11 -56 -3 180 10", "27 -60 18.5 0 5", "night 27 -60 18.5 0 5", "34 -60 18.5 0 5", "27 -56 13 0 40", "29.5 -59 28 0 12", "night 29.5 -59 28 0 12", "burst 27 -60 19.5 0 5",
            "334 -58 -4 0 32", "333.5 -57.6 0.8 0 72", "335 -59.6 6.6 0 18", "331.5 -59.8 7.7 0 24", "334.5 -59.8 7.7 0 24", "343.5 -59.2 -2.2 0 38",
            "night 343.5 -59.2 -2.2 0 38", "338.8 -59.6 1.4 0 18", "346.5 -59.5 6.4 0 10",
            "catwalk 338.8 -59.6 1.4 0 18", "catwalk 340.6 -59.7 3.2 90 12", "holdphoto 333.5 -60 -3 0 8", "holdcamera 333.5 -60 -3 0 8", "356.5 -59.4 4.5 0 8", "night 356.5 -59.4 4.5 0 8", "334 -59.5 10.2 0 22", "331 -59.7 10.9 0 25", 
            "376 -58.3 8.8 180 22", "373.5 -59.35 5.4 180 12", "376.5 -59.35 5.4 180 15", "379.5 -59.1 4.4 180 32", "382.5 -57.6 5.6 180 12",
            "370.5 -59.2 4.6 180 30", "374.5 -59.45 7.0 180 4", "372 -59.6 6.2 200 18", "387.5 -59.2 4.2 180 8", "night 397.5 -58.5 3.3 180 25", "397 -58.2 3.3 160 10", "405.5 -58.6 3.4 180 18", "405.5 -59.2 3.6 180 28", "411.5 -58.6 3.4 180 18", 
            "watch 7 open 270 -60 0 270.5 -58.6 -7 0 3", "watch 7 open 270 -60 0 270.5 -59.3 -1.1 0 52", "watch 7 open 270 -60 0 night 270.5 -58.6 -7 0 3", "418 -59.1 3.9 180 10", "416.5 -58.7 2.2 180 14", "419.5 -58.7 2.2 180 14", "418 -59.1 -2.9 0 10", "worn open 422 -60 0 422.5 -60 -1.6 0 15", "wornflat open 422 -60 0 422.5 -60 -1.6 0 15", "open 422 -60 0 422.5 -60 -1.6 0 15", "426.5 -59 2.6 180 24", "431.5 -58.8 2.9 180 20", "437.5 -59 2.4 180 22", "444.8 -59.3 2.8 180 24", "449.5 -59 2.6 180 38", "456.5 -59.2 3.4 180 5", "night 456.5 -59.2 3.4 180 5", "456.5 -59.2 3.4 180 -32", "464.5 -58.5 2.6 180 12", "464.5 -58.6 -3.4 0 8", "470 -59 2.6 160 32", "474 -59.2 1.7 180 38", "478.5 -58.6 1.5 180 0", "night 478.5 -58.6 1.5 180 0", "482.5 -58.3 2.6 180 42", "486.7 -59.4 2.7 180 6", "489.5 -59.4 2.7 180 6", "492.3 -59.4 2.7 180 6", "495.1 -59.4 2.7 180 6", "486.7 -59.3 6.7 180 6", "489.5 -59.3 6.7 180 6", "491.6 -59.3 6.3 180 6", "501.5 -59 3.5 180 55", "501.5 -59.4 3.0 180 25", "507.5 -59.3 3.0 180 5", "night 507.5 -59.3 3.0 180 5", "night 504.5 -59.3 2.0 135 5", "513.5 -59.5 1.4 180 30", "night 513.5 -59.5 1.4 180 30", "518.5 -58 10 180 -12", "night 518.5 -58 10 180 -12", "518.5 -54 24 180 -10", "524.5 -58.6 3.2 180 22", "530.5 -58.8 4.5 180 5", "night 530.5 -58.8 4.5 180 5", "537.5 -59.0 2.2 180 35", "night 513.5 -59 1.4 180 -89", "nomoon night 513.5 -59 1.4 180 -89", "544.5 -59.2 3.0 180 12", "550.5 -58.6 3.2 180 22", "557 -59.2 2.6 180 5", "560 -59.2 2.6 180 5", "563 -59.2 2.6 180 5", "566 -59.2 2.6 180 5", "569 -59.2 2.6 180 5", "572 -59.2 2.6 180 5", "575 -59.2 2.6 180 5", "578 -59.2 2.6 180 5", "581 -59.2 2.6 180 5", "584 -59.2 2.6 180 5", "587 -59.2 2.6 180 5", "590 -59.2 2.6 180 5", "593 -59.2 2.6 180 5", "584 -59.2 1.4 180 5", "569.3 -59.2 0.4 160 5", "557 -59 15.2 180 5", "560 -59 15.2 180 5", "563 -59 15.2 180 5", "566 -59 15.2 180 5", "569 -59 15.2 180 5", "572 -59 15.2 180 5", "575 -59 15.2 180 5", "579 -59 15.2 180 5", "582 -59 15.2 180 5", "585 -59 15.2 180 5", "592 -58.3 13 0 18", "night 592 -58.3 13 0 18", "590.5 -59.4 -6.2 180 12", "585 -59.2 -7.4 180 3", "nosun 590.5 -59 -8 180 -89", "590.5 -59 -8 180 -89", "595.5 -59.3 -4.6 180 12", "holdwand 595.5 -59.3 -4.6 180 12", "night 590.5 -58.8 -5.2 180 30", "605 -59.4 2.3 180 8", "609 -59.4 2.3 180 8", "night 607 -59.2 3.2 180 10", "618.5 -56.5 8.5 180 8", "night 618.5 -56.5 8.5 180 8", "630.5 -57.5 6.5 180 8", "night 630.5 -57.5 6.5 180 8", "638.5 -57.5 6.5 180 8", "coreui 618.5 -56.5 8.5 180 8", "616.5 -57.2 -1.5 315 5", "605.2 -59.3 1.3 200 15", "609.2 -59.3 1.3 200 15", "603 -57.5 -5 180 25", "padui 605.5 -58.4 -9.6 180 40", "655.5 -58.3 8.5 180 15", "655.5 -59.1 2.6 180 25", "668.5 -59.1 2.4 180 15", "680.5 -55 16 180 18", "night 680.5 -55 16 180 18", "680.5 -59.3 4.5 180 -55", "timeui 655.5 -59 4.2 180 22", "685.5 -57.2 2.5 180 40", "706.5 -57.5 6.5 135 12", "716.5 -57.5 6.5 135 12", "726.5 -57.5 6.5 135 12", "736.5 -57.5 6.5 135 12", "746.5 -57.5 6.5 135 12", "756.5 -57.5 6.5 135 12", "elevride 3 730.5 -60 0.5 180 25", "700.5 -60 1.3 180 18", "elevpress 700.76 -60 0.6 180 23.6", "elevjump 4 744 -59 4 135 20", "elevcall 721 -51 9 150 8", "elevui 706.5 -59 3.5 135 10", "766 -60.4 1.9 180 2", "790.5 -56.5 3.2 180 62", "800.5 -55.5 5.0 180 58", "night 790.5 -56.5 3.2 180 62", "765.5 -60.6 1.3 180 0", "482.5 -59.3 1.7 180 22", "night 832.5 -58.5 4.5 180 25", "night 842.5 -58 5.5 180 20", "night 842.5 -59.2 1.6 180 15", "832.5 -58.5 4.5 180 25", "night 856.5 -58.3 5.5 180 18", "night 860.2 -59.6 4.2 150 12", "856.5 -58.3 5.5 180 18", "morning 832.5 -57.5 5.5 180 25", "872.5 -58.5 3.5 180 15", "burn 879 -60 -3 879.5 -58.5 3.5 180 15", "night 879.5 -58.5 3.5 180 15", "echo 896 -57.5 10 180 22", "sonar night 911 -58 9 180 15", "night 730.5 -58.2 0.9 180 75", "night 700.5 -58.2 0.9 180 75", "947.5 -56.5 11 180 18", "940.5 -57 0.5 180 85", "1124.5 -58.5 -7 0 18", "night 1124.5 -58.5 -7 0 18", "1120.5 -59.2 -2.2 0 22", "1143.5 -58.4 -6 0 4", "night 1143.5 -58.4 -6 0 4", "1166 -57.5 -4.5 0 30", "night 1166 -57.5 -4.5 0 30", "1167.5 -59 -1.5 0 40", "1176.5 -58.4 3.5 0 12", "night 1176.5 -58.4 3.5 0 12", "1192 -57 -4 0 8", "night 1192 -57 -4 0 8", "1187 -59 1.2 0 25", "1219 -57.5 -5 0 15", "night 1219 -57.5 -5 0 15", "open 1212 -60 -2 1212.5 -60 -4.5 0 30", "holdsky 1219 -57.5 -5 0 15", "1212.5 -58.9 -3.7 0 32", "night 1213.6 -59.2 -3.4 30 25", "1226.5 -59.2 -5.5 0 8", "night 1226.5 -59.2 -5.5 20 8", "1222.5 -59.5 -7.5 0 -40", "night 1222.5 -59.5 -7.5 0 -25", "night rain 1224 -58 -9 0 -20", "1217 -58.6 2.5 0 0", "night rain 1217 -58.6 2.5 0 0", "1199.5 -58.6 -5.5 0 25", "1198.5 -58.4 -3.4 0 45", "1205.5 -59.3 -4.3 0 10", "night 1201.5 -58.6 -3.5 15 0", "1205 -59.2 3.5 -35 15", "1207.5 -59 -0.2 0 5", "1197.5 -57.3 3.3 0 40", "1202 -57.8 2.6 0 35", "arrows 1201 -58.4 -9 0 0", "1200 -59.3 7.7 0 12", "1204 -59.3 7.7 0 12", "1208 -59.3 7.7 0 12", "night 1204 -59.3 7.7 0 12", "1197.3 -60 13.3 -45 -20", "1205.3 -60 13.3 -45 -20", "1213.3 -60 13.3 -45 -20", "1222.5 -59.6 10.4 0 0", "-2.5 -59.3 10.4 0 30", "2.5 -59.6 12.3 0 23", "night 2.5 -59.6 12.3 0 23", "41.5 -59 -42.5 18 -42", "62.5 -59 -16 180 8", "fabulous 72.5 -57 -17.9 180 -5", "605 -59.4 2.3 180 8", "609 -59.4 2.3 180 8", "618.5 -56.5 8.5 180 8", "605.2 -59.3 1.3 200 15", "609.2 -59.3 1.3 200 15", "1243.5 -57 11 180 5", "1244.8 -59.4 5.2 112 -30", "1252.5 -57.5 9.5 180 5", "1259.5 -57.5 9 180 5", "1266.5 -57.5 10 180 8", "1275.5 -57.6 7.5 180 22", "1275.5 -58.8 4.6 180 38", "1278.5 -58.8 4.6 180 38", "1272.5 -58.6 5.2 180 25", "night 1275.5 -57 8 180 12", "night 1252.5 -57.5 9.5 180 5", "1295.5 -55 12 180 22", "night 1295.5 -55 12 180 22", "1302.5 -58 17 180 -8", "1312.5 -57.5 9.5 180 5", "1320.5 -57.5 9.5 180 5", "night 1316.5 -57 11 180 5", "1299.2 -57.6 6.8 135 32", "1305.5 -56 7 139 -12", "1299.2 -57.6 6.8 135 32", "1299.2 -57.6 6.8 135 22", "1299.2 -57.6 6.8 135 32", "1299.2 -57.6 6.8 135 32", "1299.2 -57.6 6.8 135 32", "open 1243 -60 6 1243.5 -60 8.5 180 30", "open 1252 -60 4 1252.5 -60 6.5 180 30", "open 1266 -60 4 1266.5 -60 6.5 180 30", "open 1295 -60 3 1295.5 -60 7.5 180 30", "open 1302 -60 3 1302.5 -60 5.5 180 30", "open 1312 -60 4 1312.5 -60 6.5 180 30", "open 1252 -60 4 1252.5 -60 6.5 180 30", "1266.5 -57.6 8.2 180 8", "1306.5 -57 9 150 -38", "1306.5 -57 9 150 -38", "1312.5 -57.5 9.5 180 5", "1254.5 -58.5 10 165 8", "1301.5 -59.5 18.5 180 5", "1317.5 -59.5 18.5 180 5", "open 1300 -60 14 1301.5 -59.5 18.5 180 5", "1306.5 -58.8 20.6 180 12", "holdtablet 1290.5 -59.4 18.5 180 5", "1289.5 -58.6 35.5 215 8", "1308.5 -58.4 40.5 180 6", "1321.5 -58.4 40.5 180 8", "1340.5 -58.3 39.2 180 14", "1345.8 -59.0 38.2 145 18", "1340.5 -57.5 36.4 180 62", "1308.9 -59.3 35.2 20 22", "1354.5 -58.4 37.0 180 18", "1354.5 -58.2 37.6 180 18", "1354.5 -58.4 37.0 180 18", "1355.5 -58.6 39.6 160 12", "1354.5 -58.2 38.6 180 10", "1362.5 -57.7 36.4 180 52", "1366.5 -58.9 36.9 180 30", "1360.5 -58.7 36.3 180 15", "1370.5 -57.7 36.5 180 48", "1371.6 -58.0 36.8 150 38", "1369.6 -58.3 36.6 205 25", "1384.5 -60 37.5 180 0", "1384.5 -60 37.5 180 0", "1384.5 -60 37.5 180 0", "1384.5 -60 37.5 180 0", "1386.5 -60 35.0 180 4", "1384.5 -60 37.5 180 -4", "1384.5 -60 37.5 180 0", "1384.5 -60 37.5 180 0", "1384.5 -60 37.5 180 0", "1384.5 -60 37.5 180 0", "1384.5 -60 37.5 180 0", "1384.5 -60 37.5 180 0", "1384.5 -60 37.5 180 0", "1384.5 -60 37.5 180 0", "1384.5 -60 37.5 180 0", "1285.6 -59.2 27.6 -40 8", "1286.0 -59.4 35.0 -140 6", "1340.5 -58.9 31.6 0 12", "1336.6 -58.9 32.0 -45 10", "1508.0 -56.5 14.5 180 8", "1521.0 -56.0 15.5 180 6", "night 1508.0 -56.5 14.5 180 8", "1515.5 -59.2 9.5 180 -28", "1503.5 -58.6 3.2 180 8", "1506.0 -59.0 2.2 200 15", "1540.5 -54.0 15.0 180 28", "1555.5 -54.0 15.0 180 28", "1570.5 -54.0 15.0 180 28", "1585.5 -54.0 15.0 180 28", "1555.5 -56.5 8.0 180 20", "elevcall 721 -51 9 150 -14", "night 592 -58.3 13 0 18", "night 592 -58.3 13 75 20", "1211.5 -58.7 8.6 0 40", "1213.5 -58.7 8.6 0 40", "1213.5 -59.3 9.0 0 25", "quarryui 1540.5 -59 -2.5 180 30", "burst 1540.5 -53.0 14.5 180 28", "burst 1570.5 -56.0 9.0 180 25", "burst 1555.5 -54.0 13.0 180 22", "burst 1585.5 -56.0 9.0 180 25", "burst 1600.5 -55.5 12.5 180 12", "burst 1615.5 -58.4 -7.2 0 30", "burst 1612.5 -59.0 -2.0 -45 20", "burst 1614.0 -58.7 -5.6 -15 38", "burst 1617.5 -59.2 -2.5 60 25", "burst 1633.3 -59.4 -4.4 90 12", "1631.5 -59.3 -2.4 180 15", "1629.6 -58.6 -2.9 -135 35", "burst 1540.5 -55.2 13.5 180 12", "1531.2 -58.8 -6.8 -45 12", "1656.5 -56.5 -3.5 0 35", "burst 1663.8 -58.6 -1.2 40 22", "1675.9 -59.0 -1.2 0 3", "1675.9 -59.3 1.6 0 0", "waveui 1656.5 -58.5 -3.0 0 30", "pulse minecraft:pigstep 40 0 1 open 270 -60 0 270.5 -60 -1.6 0 15", "pulse minecraft:otherside 70 1 1 open 270 -60 0 270.5 -60 -1.6 0 15", "pulse minecraft:creator 90 0 2 burst open 270 -60 0 270.5 -60 -1.6 0 15", "play 8 open 270 -60 0 270.5 -60 -1.6 0 15", "nf 5 0 open 270 -60 0 270.5 -60 -1.6 0 15", "nf 150 0 open 270 -60 0 270.5 -60 -1.6 0 15", "nf 200 1 open 270 -60 0 270.5 -60 -1.6 0 15", "nf 290 0 open 270 -60 0 270.5 -60 -1.6 0 15", "rr 1 0 open 270 -60 0 270.5 -60 -1.6 0 15", "rr 2 1 open 270 -60 0 270.5 -60 -1.6 0 15", "rr 14 0 open 270 -60 0 270.5 -60 -1.6 0 15", "rr 30 1 open 270 -60 0 270.5 -60 -1.6 0 15", "rr 0 2 open 270 -60 0 270.5 -60 -1.6 0 15", "pulse minecraft:cat -1 1 0 open 270 -60 0 270.5 -60 -1.6 0 15", "play 0 open 270 -60 0 270.5 -60 -1.6 0 15", "play 1 open 270 -60 0 270.5 -60 -1.6 0 15", "play 2 open 270 -60 0 270.5 -60 -1.6 0 15", "play 3 open 270 -60 0 270.5 -60 -1.6 0 15", "play 4 open 270 -60 0 270.5 -60 -1.6 0 15", "play 5 open 270 -60 0 270.5 -60 -1.6 0 15", "play 6 open 270 -60 0 270.5 -60 -1.6 0 15", "night 1702.5 -58.6 6.0 180 8", "1702.5 -58.6 6.0 180 8", "aqplain night 1702.5 -58.6 6.0 180 8", "aqplain 1702.5 -58.6 6.0 180 8", "1698.6 -58.7 4.6 -145 6", "aqplain 1698.6 -58.7 4.6 -145 6", "1702.5 -59.75 2.3 180 -55", "aqplain 1702.5 -59.75 2.3 180 -55", "aqfeed 1702.5 -57.9 4.2 180 -2", "aqtap 1702.5 -58.4 4.0 180 14", "night 1714.5 -58.6 6.0 180 8", "1702.5 -56.5 3.4 180 50", "1727.5 -58.3 10.5 180 6", "aqplain 1727.5 -58.3 10.5 180 6", "1730.6 -58.6 5.5 140 4", "1727.5 -59.2 5.8 180 12", "1745.5 -58.3 10.5 180 6", "aqplain 1745.5 -58.3 10.5 180 6", "1748.6 -58.6 5.5 140 4", "night 1745.5 -58.3 10.5 180 6", "1763.5 -58.3 10.5 180 6", "aqplain 1763.5 -58.3 10.5 180 6", "1763.5 -58.3 10.5 0 6", "1763.5 -58.3 10.5 180 6", "1781.5 -58.3 10.5 180 6", "aqplain 1781.5 -58.3 10.5 180 6", "1784.6 -58.6 5.5 140 4", "1745.5 -58.7 5.7 180 2", "aqplain 1745.5 -58.7 5.7 180 2", "1745.5 -58.3 20 180 6", "1755.5 -58.3 18.5 150 6", "1763.5 -58.3 20 180 6", "1777 -58.3 18 150 6", "1725 -59.5 18.8 180 -75", "aqplain 1725 -59.5 18.8 180 -75", "1729 -57.5 24.5 180 -20", "aqplain 1729 -57.5 24.5 180 -20", "1733 -59.5 18.8 180 -75", "-3 -59.4 47.2 0 6", "mirrorui -3 -59.4 47.2 0 6", "portalsky 1794.5 -58.6 -3.2 180 4", "1794.5 -58.6 -3.2 200 4", 
            // the photo things (PhotoTest): a tripod and an album on a lectern; the tripod's timer (its photo written out);
            // the viewfinder (vintage, noir zoomed in); a photo by hand (vintage, written out); the album open, a photo big;
            // the lectern's album opened by right-clicking it; the tripod's screen
            "1900.5 -60 4.5 180 10", "tripodshot 1900.5 -60 4.5 180 10", "viewfinder 3 1 1900.5 -60 12 180 5", "viewfinder 5 2 1900.5 -60 12 180 5",
            "handshot 3 1900.5 -60 12 180 5", "album 1900.5 -60 4.5 180 10", "albumbig 1900.5 -60 4.5 180 10", "lecternview 1902.5 -60 2.2 180 35",
            "tripodui 1900.5 -60 1.8 180 40",
            // the elevator's floors named, its top one private (ElevatorTest): from inside its cabin, the call panel's display;
            // looking at its buttons; its floor list at a call panel; sent up and asked for the middle floor on its way
            "elevnames 706.5 -57.5 6.5 135 12", "elevnames 700.6 -60 1.2 -90 22", "elevnames 700.76 -60 0.6 180 23.6", "elevlist 703.5 -60 1.5 90 10", "elevway 706.5 -57.5 6.5 135 12", "elevui 706.5 -59 3.5 135 10",
            // two power cores linked (they even out) and a core monitor showing the first (PowerTest): the cores and the monitor;
            // the first one's graph; its network page (charging on); the monitor's screen
            "coreview 1953.5 -60 3.5 180 12", "coregraph 1953.5 -60 3.5 180 12", "corenet 1953.5 -60 3.5 180 12", "monitorui 1953.5 -60 0 180 15",
            // a time crystal farm (TimeTest): range, harvest and quiet shards, the wheat sparkling and picked into a chest; its
            // screen (its shard slots), its area outlined
            "timefarm 2000.5 -57.5 8 180 32", "timefarmui 2000.5 -59.5 3.5 180 35",
            // the galaxy projector's new skies (GalaxyTest): the real night sky, a meteor shower, aurora waves, a spiral galaxy,
            // a nebula drift; a constellation looked at; its screen
            "galaxy 3 11.5 -59 3.5 -45 -25", "galaxy 4 11.5 -59 3.5 -45 -25", "galaxy 5 11.5 -59 3.5 -45 -25", "galaxy 6 11.5 -59 3.5 -45 -25",
            "galaxy 7 11.5 -59 3.5 -45 -25", "galaxyhover 12.5 -59 4.5 -45 0", "galaxyui 11.5 -59 3.5 -45 -25",
            // the water and tanks upgrades (GroupOneTest)
            "g1jelly 2.5 -59 -2.2 0 10", "g1tanks 0.5 -59 40.3 0 -12", "g1koi -4 -58 18.3 0 55", "g1ducks 4.5 -58 18.3 0 55",
            "g1frog night 4.5 -58 18.3 0 55", "g1warm 343.5 -60.6 0.5 0 40", "g1fountain 1199.5 -58.6 -5.5 0 25",
            "g1fountain night 1197.5 -57.3 3.3 0 40", "g1fountain night 1202 -57.8 2.6 0 35", "g1coin 1198.5 -59 -4.5 0 30",
            "g1dark 511.5 -59.5 0.5 -90 -28", "g1darkoff 511.5 -59.5 0.5 -90 -28", "g1falls 2104 -55 -9 0 8", "g1pour 58.5 -59 -11.5 180 40",
            "g1pour 62.5 -59 -16 180 8", "g1bamboo 2110.5 -58.5 3.5 180 30", "g1caustic 2121 -59.4 -2.8 0 -8", "g1bridge 2132 -58.5 -3 0 25",
            "g1bridge night 2132 -58.5 -3 0 25", "g1settings 1199.5 -58.6 -5.5 0 25",
            "g1bowl -3 -59.3 40.9 0 32",
            // the weather and sky upgrades (GroupTwoTest)
            "g2rain 1515.5 -58 10.5 180 32", "g2snow 1521.5 -58 9.5 180 30", "g2glass 2143.5 -59.5 -3.2 0 5", "g2clock 478.5 -58.6 1.5 180 0",
            "g2aurora night 1204.5 -59.5 7.5 180 -5", "g2auroraday 1204.5 -59.5 7.5 180 -5",
            "g2puddle 2151.5 -58.4 -2.8 0 38",
            // the space upgrades (GroupThreeTest)
            "g3feed -2.5 -59.3 10.4 0 30", "g3pull 4.5 -58 8.5 0 25", "g3vacuum 2200.5 -59 -1 0 15", "g3orrery 2214.5 -58.4 1 0 30",
            "g3holo 2239.5 -57 -9 0 10", "g3holoclose 2236.5 -58.6 3.4 0 12", "g3globe 2261 -59.3 2.6 0 10", "g3cube night 2273 -59 0.5 0 12",
            "g3moon night 513.5 -59.5 1.4 180 30", "g3sun 2285.5 -58.6 -3 0 20", "g3flare 1312.5 -57.5 9.5 180 5",
            // the lights and party upgrades (GroupFourTest)
            "g4lava 2314.5 -59.3 1.6 0 12", "g4tesla 2323.5 -58.8 0.5 0 20", "g4beat 2330.5 -59 1.5 0 20", "g4neon night 2339.5 -56 3 0 0",
            "g4spot night 2352.5 -58 -1 0 5", "g4stage 2364 -58.6 -0.5 0 25", "g4fog 2373.5 -58.6 -2.5 0 18", "g4laser night 2382 -57.5 -3 0 5",
            "g4shader 2392.5 -58.6 0.5 0 25", "g4lantern 2399.5 -59 1.4 0 5", "g4fly 2396.5 -59 1.5 0 -35",
            // the fire and lava upgrades (GroupFiveTest)
            "g5tornado 2413.5 -58.5 -0.5 0 15", "g5hearth 2422.5 -59 8.2 180 15", "g5basin 2433 -57.6 2.2 0 55", "g5pillar 2445.5 -58.5 0.2 0 8",
            // the music upgrades (GroupSixTest)
            "g6lathe 2468 -58 9.6 180 22", "g6chimes 2482.5 -58.3 7.6 180 0", "g6musicbox 2490.5 -59.3 5.9 180 25",
            "g6speaker open 2496 -60 4 2496.5 -59.6 6.5 180 15",
            // the screens and games upgrades (GroupSevenTest)
            "g7tv night 2513.5 -58.4 0.5 0 5", "g7proj 2525.5 -57 6 0 -10", "g7big 2543 -58.5 0.5 0 5", "g7arcade 2553.5 -58.2 3.3 0 6",
            "g7arcade 2559 -59.2 4.3 0 22",
            "g7holo 2567 -59 9.8 180 8", "g7chair 2576 -58.6 3.2 0 30",
            // the cats and cosy corner upgrades (GroupEightTest)
            "g8cat 2594.5 -59 2.8 0 15", "g8terr 2606.5 -58.6 3.6 0 35", "g8night night 2606.5 -58.6 3.6 0 35", "g8cosy 2617.5 -58.3 1.5 0 25",
            "g8cosy 2625 -58.5 1.6 0 40", "g8box 2620.5 -59.3 3.4 0 25",
            // the mirrors, windows and filters upgrades (GroupNineTest)
            "g9inf night 2645 -58.5 2.5 0 5", "g9room night 2656.5 -59 2.5 0 5", "g9glass 2666.5 -59.2 0.6 0 8", "g9portal 2683.5 -59.2 3.5 0 5",
            // the movement and travel upgrades (GroupTenTest)
            "g10bridge 2714.5 -60 1.5 0 10", "2703.5 -56 6.5 -40 18", "g10pad 2730 -60 1.0 0 20", "g10phase 2743.5 -60 4.4 0 5", "g10echo1 echo 2755 -60 -2 0 10",
            "g10echo2 echo 2769 -60 -2 0 10", "g10echo3 echo 2783 -60 -2 0 10", "g10pit 2797.5 -60 6.4 180 72",
            // the machines and energy upgrades (GroupElevenTest)
            "g11ferro 2811.5 -57.8 3.2 0 45", "g11accel 2830.5 -55 12.5 180 25", "g11accel 2830.5 -55 22.5 180 25", "g11altar 2846.5 -59 4.4 0 22",
            "g11time 2865 -58 0 0 15", "g11quarry 2895 -58 0 0 15",
            // the islands and photos upgrades (GroupTwelveTest)
            "g12frames 2919.5 -59.6 4.5 0 2", "g12frames night 2919.5 -59.6 4.5 0 2", "g12circle 2940.5 -60 5.5 0 30", "g12circle 2952.5 -56 1 0 45",
            "g12scan 2970.5 -53 -4 0 22",
            // the second round's water upgrades (WaterTwoTest), and the bridge's fireflies at night
            "w2jelly 2997.5 -60 -1.6 0 8", "w2jelly night 2997.5 -60 -1.6 0 8", "w2lotus 3010.5 -59 -2.5 0 30", "w2lotus night 3010.5 -59 -2.5 0 30",
            "w2lotus 3007.5 -60 -0.6 0 35", "w2fish 3021.5 -60 -1.5 0 30", "w2duck 3031 -60 -0.6 0 50", "w2duckspin 3031 -60 -0.6 0 50",
            "night 2128.5 -60 -1 -39 15",
            // the second round's weather and sky upgrades (WeatherTwoTest)
            "3053 -59.5 -3 0 -15", "night 3053 -59.5 -3 0 -15", "w3lava 3063 -59 -2 0 35", "w3patter 2143.5 -59.5 -3.2 0 5",
            "w3nether 478.5 -58.6 1.5 180 0", "w3end 478.5 -58.6 1.5 180 0", "3071 -59.5 -3 0 -5", "night 3071 -59.5 -3 0 -5",
            "3080.5 -59.5 -5 0 -35", "night 3080.5 -59.5 -5 0 -35",
            // the second round's space upgrades (SpaceTwoTest)
            "s2eclipse 3100 -60 0.3 0 28", "s2eclipse night 3100 -60 0.3 0 28", "s2eclipse 3098.5 -60.4 1.2 0 33",
            "s2blood night 3108.5 -60.4 1.2 0 33", "night 3108.5 -60.4 1.2 0 33",
            // the second round's lights and party upgrades (LightsTwoTest)
            "3128 -59.8 -1.3 0 18", "night 3128 -59.8 -1.3 0 18", "3126.5 -60.3 0.9 0 25", "l2touch night 3136.5 -60 0.9 0 38",
            "night 3136.5 -59.5 -1.5 0 25", "l2wish 3133.5 -60 0 0 -10", "l2steps 3143.5 -59 -2.5 0 40", "l2steps night 3143.5 -59 -2.5 0 40",
            // the second round's fire upgrades (FireTwoTest)
            "f2pull 3156.5 -59 -2.5 0 20", "night 3156.5 -59 -2.5 0 20", "f2flare 3163 -59 6.4 180 15", "f2flare night 3163 -59 6.4 180 15",
            "f2fed night 3169 -59 6.4 180 15", "f2hopper 3174.5 -58.8 0.3 0 45", "f2erupt 3178.5 -58.5 -2.5 0 15", "f2erupt night 3178.5 -58.5 -2.5 0 15",
            "3185 -59 -1.2 0 10", "night 3185 -59 -1.2 0 10",
            // the second round's music upgrades (MusicTwoTest)
            "m2changer 3201 -59 4.4 180 35", "m2picture 3207.5 -59 4.4 180 30", "m2picture 3211.5 -58.6 3.7 180 10",
            "m2box 3215.5 -59.3 3.9 180 30", "m2box 3219.5 -59.3 3.9 180 30", "m2box night 3219.5 -59.3 3.9 180 30",
            "m2chimes 3227.5 -58 5.5 180 0", "m2speaker 3234.5 -60 4.4 180 28", "m2speaker night 3234.5 -60 4.4 180 28",
            // the second round's screens and games (ScreensTwoTest)
            "s2scores 3252 -59.6 2.6 0 8", "s2holo 3262.5 -59.4 3.9 0 18", "s2holo night 3262.5 -59.4 3.9 0 18", "s2trophy 3267.5 -59.8 4.0 0 10",
            "s2keys 3272.5 -60 5.0 0 60", "s2wall1 3280 -59.9 2.6 0 0", "s2wall2 3280 -59.9 2.6 0 0", "s2wall3 3280 -59.9 2.6 0 0",
            "s2wall4 3280 -59.9 2.6 0 0",
            // the second round's cats and cosy corner (CatsTwoTest)
            "c2coats 3302.5 -59.2 2.2 0 15", "c2pets 3313.5 -59.2 2.4 0 16", "c2pets 3312.5 -59.6 4.4 0 5", "c2knead 3325.5 -59.3 3.8 0 18", "c2terr 3336.5 -58.9 1.8 0 25",
            "c2mist 3333 -59.45 4.3 0 12", "c2climb 3336.5 -59.55 4.6 0 8", "c2skins 3346.5 -59.0 3.2 0 22", "c2bowls 3354 -58.6 4.1 0 22",
            "c2bowls night 3354 -58.6 4.1 0 22", "c2flap 3361 -59.4 4.0 0 8",
            // the upgraded cat (CatsTwoTest): its new poses, and its face close up (day: slit pupils; night: wide)
            "c2anim 3305 -59.15 10.6 0 14", "c2anim 3316 -59.15 10.6 0 14", "c2anim 3325.5 -59.15 10.6 0 14", "c2anim 3312.5 -60.08 13.25 0 0",
            "c2anim 3315.5 -60.08 13.25 0 0", "c2anim 3324.5 -60.08 13.25 0 0", "c2anim 3327.5 -60.08 13.25 0 0", "c2anim night 3312.5 -60.08 13.25 0 0",
            "c2anim 3300.5 -59.45 12.6 0 6", "c2anim 3303.5 -59.45 12.6 0 12", "c2anim 3309.5 -59.4 12.7 0 22",
            "c2anim 3312.5 -60.08 13.85 0 16", "c2anim 3315.5 -60.08 13.85 0 16", "c2anim 3324.5 -60.08 13.85 0 16",
            // the second round's mirrors, windows and filters (MirrorsTwoTest)
            "mw2prism night 3391.5 -59.0 9.6 180 18", "mw2prism night 3393.5 -59.7 6.7 160 12", "mw2frames 3405.5 -59.6 2.2 0 4",
            "mw2filters 3415.5 -59.4 1.2 0 6", "mw2win rain 3425.5 -59.7 4.6 0 2", "mw2win night 3434.5 -59.7 4.6 0 2", "mw2ripple 3443.5 -59.6 3.2 0 2",
            // the second round's movement and travel (MoveTwoTest)
            "mv2pads night 3466.5 -59.3 2.6 0 28", "mv2launch 3474.5 -60 0.5 0 -20", "mv2vent night 3486 -60 -4 0 -22",
            "mv2stairs 3502.5 -59 0.5 0 8", "mv2stairs 3496 -56.5 3 -60 25", "mv2phase 3515.5 -60 2.6 0 5", "mv2phase 3523.5 -60 2.6 0 5",
            "mv2far 3534 -59.5 2 0 15", "mv2farmenu 3534 -59.5 2 0 15",
            // the second round's machines and energy (EnergyTwoTest)
            "en2solar 3558.5 -59.5 2.5 0 25", "en2solar 3557.6 -59.9 4.7 -20 24", "en2solar night 3558.5 -59.5 2.5 0 25", "en2tesla night 3583 -59 0.5 0 15",
            "en2slow 3600.5 -59 0.5 0 5", "en2tracks 3620.5 -56 3.5 0 55", "en2quarry 3640.5 -59.4 3.8 0 2", "en2plan 3652.5 -60 3.8 0 20",
            // the second round's islands and photos (PhotoTwoTest)
            "ph2frames 3677.5 -58.6 3.5 0 0", "ph2frames 3685.5 -58.6 4.5 0 0", "ph2flash 3703.5 -60 0.5 0 8", "ph2focus 3690.5 -59.3 -1.5 180 3",
            "ph2show 3718.5 -58.6 4.0 0 0", "ph2booth 3730.5 -60 3.6 0 -8", "ph2booth2 3730.5 -60 3.6 0 -8", "ph2booth3 3731 -60 3.2 0 -6", "ph2lapse 3745.5 -59.5 1.5 0 15",
            // the second round's gardens and pets (GardenTwoTest)
            "gd2lantern 3786.5 -59.4 1.2 0 8", "gd2lantern night 3786.5 -59.4 1.2 0 8", "gd2lantern night 3784.5 -59.3 2.7 0 14",
            "gd2sand 3797.5 -57.5 -0.5 0 48", "gd2spring 3807.5 -56.5 -3.5 0 38", "gd2cat 3820.5 -59.3 0.6 0 16",
            "gd2gecko 3831 -59.5 2.2 0 12", "gd2gecko2 3831 -59.5 2.2 0 12", "gd2bird 3842.5 -59.2 1.0 0 14", "gd2koi 3853.5 -58.9 1.4 0 42",
            // the cat in every mood and animation, close, from the side and in front (CatCheckTest)
            "ck0 3872.50 -60 3.00 0 14", "ck0 3871.40 -60 3.40 -45 14", "ck0 3874.10 -60 3.00 0 14", "ck0 3873.00 -60 3.40 -45 14", "ck0 3875.70 -60 3.00 0 14", "ck0 3874.60 -60 3.40 -45 14",
            "ck0 3877.30 -60 3.00 0 14", "ck0 3876.20 -60 3.40 -45 14", "ck0 3878.90 -60 3.00 0 14", "ck0 3877.80 -60 3.40 -45 14", "ck0 3880.50 -60 3.00 0 14", "ck0 3879.40 -60 3.40 -45 14",
            "ck0 3882.10 -60 3.00 0 14", "ck0 3881.00 -60 3.40 -45 14", "ck0 3883.70 -60 3.00 0 14", "ck0 3882.60 -60 3.40 -45 14", "ck0 3885.30 -60 3.00 0 14", "ck0 3884.20 -60 3.40 -45 14",
            "ck0 3886.90 -60 3.00 0 14", "ck0 3885.80 -60 3.40 -45 14", "ck0 3888.50 -60 3.00 0 14", "ck0 3887.40 -60 3.40 -45 14", "ck1 3872.50 -60 9.00 0 14", "ck1 3871.40 -60 9.40 -45 14",
            "ck1 3874.10 -60 9.00 0 14", "ck1 3873.00 -60 9.40 -45 14", "ck1 3875.70 -60 9.00 0 14", "ck1 3874.60 -60 9.40 -45 14", "ck1 3877.30 -60 9.00 0 14", "ck1 3876.20 -60 9.40 -45 14",
            "ck1 3878.90 -60 9.00 0 14", "ck1 3877.80 -60 9.40 -45 14", "ck1 3880.50 -60 9.00 0 14", "ck1 3879.40 -60 9.40 -45 14", "ck1 3882.10 -60 9.00 0 14", "ck1 3881.00 -60 9.40 -45 14",
            "ck1 3883.70 -60 9.00 0 14", "ck1 3882.60 -60 9.40 -45 14", "ck1 3885.30 -60 9.00 0 14", "ck1 3884.20 -60 9.40 -45 14", "ck1 3886.90 -60 9.00 0 14", "ck1 3885.80 -60 9.40 -45 14",
            "ck2 3872.50 -60 15.00 0 14", "ck2 3871.40 -60 15.40 -45 14", "ck2 3874.10 -60 15.00 0 14", "ck2 3873.00 -60 15.40 -45 14", "ck2 3875.70 -60 15.00 0 14", "ck2 3874.60 -60 15.40 -45 14",
            "ck2 3877.30 -60 15.00 0 14", "ck2 3876.20 -60 15.40 -45 14", "ck2 3878.90 -60 15.00 0 14", "ck2 3877.80 -60 15.40 -45 14", "ck2 3880.50 -60 15.00 0 14", "ck2 3879.40 -60 15.40 -45 14",
            "ck2 3882.10 -60 15.00 0 14", "ck2 3881.00 -60 15.40 -45 14", "ck2 3883.70 -60 15.00 0 14", "ck2 3882.60 -60 15.40 -45 14", "ck2 3885.30 -60 15.00 0 14", "ck2 3884.20 -60 15.40 -45 14",
            "ck2 3886.90 -60 15.00 0 14", "ck2 3885.80 -60 15.40 -45 14", "ck2 3888.50 -60 15.00 0 14", "ck2 3887.40 -60 15.40 -45 14", "ck2 3890.10 -60 15.00 0 14", "ck2 3889.00 -60 15.40 -45 14",
            "ck2 3891.70 -60 15.00 0 14", "ck2 3890.60 -60 15.40 -45 14", "ck2 3893.30 -60 15.00 0 14", "ck2 3892.20 -60 15.40 -45 14", "ck2 3894.90 -60 15.00 0 14", "ck2 3893.80 -60 15.40 -45 14",
            "ck2 3896.50 -60 15.00 0 14", "ck2 3895.40 -60 15.40 -45 14",
            // (sat up in its moods, lying on its side and back)
            "ck3 3872.50 -60 21.00 0 14", "ck3 3871.40 -60 21.40 -45 14", "ck3 3874.10 -60 21.00 0 14", "ck3 3873.00 -60 21.40 -45 14", "ck3 3875.70 -60 21.00 0 14", "ck3 3874.60 -60 21.40 -45 14",
            "ck3 3877.30 -60 21.00 0 14", "ck3 3876.20 -60 21.40 -45 14", "ck3 3878.90 -60 21.00 0 14", "ck3 3877.80 -60 21.40 -45 14", "ck3 3880.50 -60 21.00 0 14", "ck3 3879.40 -60 21.40 -45 14",
            "ck3 3882.10 -60 21.00 0 14", "ck3 3881.00 -60 21.40 -45 14", "ck3 3883.70 -60 21.00 0 14", "ck3 3882.60 -60 21.40 -45 14", "ck3 3885.30 -60 21.00 0 14", "ck3 3884.20 -60 21.40 -45 14",
            // the second round's illusions and time (IllusionTwoTest)
            "il2glass 3968 -59.55 1.9 0 6", "il2runes 3984 -57.2 -3 0 32", "il2runes night 3984 -57.2 -3 0 32", "il2moon night 3998.5 -59.2 0.6 0 16", "il2wand 4010.2 -59.2 0.2 0 -4",
            "il2pit night 4021.5 -58.0 1.4 0 62", "il2phase 4029.5 -60 2.6 0 5", "il2rift 4040 -59.6 -0.4 0 2", "il2beam 4054.5 -59.4 -7 0 -38",
            // the second round's toys (ToysTwoTest)
            "t2plush 4077 -59.6 2.2 0 36", "t2row 4079.5 -58 4.6 0 32", "t2trophy 4076.5 -60 16.3 0 14", "t2trophy 4074.5 -60 17.2 0 26",
            "t2trophy 4077.5 -60 16.7 0 20", "t2spin 4084.5 -60 16.5 0 14",
            "t2altar open 4094 -60 4 4094.5 -60 2.4 0 15", "t2glow night 4103 -60 16.2 0 0",
            // the second round's decorative lights (DecorTwoTest)
            "l2geode night 4126 -60 0.8 0 -28", "l2geode night 4126 -60 0.8 0 -28", "l2moon 4124.5 -59.6 3.4 0 38", "l2fog 4140.5 -58.5 -3 0 22",
            "l2fogui 4140.5 -58.5 -3 0 22", "l2lava 4152.5 -59.4 1.6 0 10", "l2kal 4152 -59.6 6 0 5", "l2cube 4167 -59.4 1.2 0 8",
            "l2beat 4167 -59.4 1.2 0 8",
            // the second round's stage show (ShowTwoTest)
            "s2disco 4184.5 -60 0.2 0 -8", "s2closed 4198.5 -59.6 0 0 6", "s2half 4198.5 -59.6 0 0 6", "s2open 4198.5 -59.6 0 0 6",
            "s2confetti 4198.5 -59.6 -1.5 0 -6", "s2spot 4198.5 -58.5 9 0 20", "s2laser night 4212.5 -59.4 5.5 180 -4", "s2jelly night 4227.5 -59.6 1.2 0 12",
            // the second round's water and small wonders (WondersTwoTest)
            "w2salmon 4254.5 -58.6 0.6 0 -18", "w2frozen 4254.5 -59 -2.5 0 -10", "w2globe night 4270.5 -59.9 2.9 0 18", "w2yarn 4287 -55.5 -1.5 0 40", "w2thread 4287.5 -57.5 2 0 40",
            "w2bottle night 4300.5 -59.6 1.6 0 -6", "w2beams night 4313 -59 7.5 180 -8",
            // the second round's pools and parties (PoolsTwoTest)
            "p2fire night 4336 -60.6 2.2 0 0", "p2still 4373 -58.6 -2.5 0 28", "p2wave 4355 -58 17.5 180 28",
            "p2tank 4392 -60.1 0.2 0 0", "p2feed 4392 -60.1 0.2 0 0", "p2tap 4392 -60.1 0.2 0 0",
            // the second round at the beach (BeachTwoTest)
            "b2board 4419.5 -60 0.5 72 9", "b2jump 4413.5 -59 1.5 0 -30", "b2beach 4438 -59.2 -2.5 0 14", "b2ring 4355.5 -61.3 9.5 180 10",
            "b2ball 4444.5 -59.4 -2 0 8", "b2cats 4458 -55.5 -1.5 0 40", "b2under 4438.5 -60.5 4.2 0 -55", "b2above 4438.5 -55 1.5 0 30",
            // the second round of splashing about (SplashTwoTest)
            "d2slide 4488 -57 9.5 148 12", "d2ride 4479.5 -55.85 0.5 -90 20", "d2lights night 4481 -56 18.5 180 30", "d2mat 4355.5 -60.5 12 180 20",
            "d2still 4373 -58.6 -2.5 0 28"
    };

    private static boolean burst, moving, burstOn;
    private static int burstFrame;

    /**
     * A burst spot: every frame (not every tick) for a while, the middle of the screen saved and what the mirrors did
     * written to the log - a picture that flickers shows up as one frame unlike the ones either side of it.
     */
    @SubscribeEvent
    public static void onRenderTestFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) {
        if (!ON || !burstOn) {
            if (!burstOn) {
                burstFrame = 0;
            }
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        int spot = stage - 2;
        try (com.mojang.blaze3d.platform.NativeImage full = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int cw = Math.min(full.getWidth(), 640), ch = Math.min(full.getHeight(), 400);
            int x0 = (full.getWidth() - cw) / 2, y0 = (full.getHeight() - ch) / 2;
            try (com.mojang.blaze3d.platform.NativeImage crop = new com.mojang.blaze3d.platform.NativeImage(cw, ch, false)) {
                full.resizeSubRectTo(x0, y0, cw, ch, crop);
                java.io.File dir = new java.io.File(mc.gameDirectory, "screenshots");
                dir.mkdirs();
                crop.writeToFile(new java.io.File(dir, String.format(java.util.Locale.ROOT, "rendertest_%s_%d_f%02d.png", TAG, spot, burstFrame)));
            }
        } catch (Exception ex) {
            SkyBlocksMod.LOGGER.warn("Shadered+ render test: burst frame failed", ex);
        }
        SkyBlocksMod.LOGGER.info("Shadered+ render test: burst {} frame {}: {}", spot, burstFrame, MirrorRenderer.lastFrameInfo);
        burstFrame++;
    }

    static void run(MinecraftServer server, String command) {
        server.execute(() -> {
            try {
                if (command.startsWith("#")) {
                    special(server, command.split(" "));
                    return;
                }
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
            } catch (Throwable t) {
                SkyBlocksMod.LOGGER.warn("Shadered+ render test: '{}' failed", command, t);
            }
        });
    }

    /**
     * Scene steps no command can do. "#photo x y z facing standing": a framed photo (a test picture).
     */
    private static void special(MinecraftServer server, String[] a) {
        net.minecraft.server.level.ServerLevel lvl = server.overworld();
        if (PhotoTest.special(server, lvl, a)) {
            return;
        }
        if (PowerTest.special(server, lvl, a)) {
            return;
        }
        if (TimeTest.special(server, lvl, a)) {
            return;
        }
        if (GroupOneTest.special(server, lvl, a)) {
            return;
        }
        if (GroupTwoTest.special(server, lvl, a)) {
            return;
        }
        if (a[0].equals("#chimes")) {
            // "#chimes x y z link": the chimes there given a song from a link, as their screen does (turned into notes here)
            net.minecraft.core.BlockPos at = new net.minecraft.core.BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
            net.minecraft.client.Minecraft.getInstance().execute(() -> WindChimesScreen.convertFor(at, a[4]));
            return;
        }
        if (a[0].equals("#paint")) {
            // "#paint x0 y0 z0 x1 y1 z1 face SKY": sky paint (the brush's) on that face of every block in the box
            com.noodlegamer76.shadered.client.util.SkyblockType sky = null;
            for (com.noodlegamer76.shadered.client.util.SkyblockType t : com.noodlegamer76.shadered.client.util.SkyblockType.values()) {
                if (t.name().equalsIgnoreCase(a[8])) {
                    sky = t;
                }
            }
            net.minecraft.core.Direction face = net.minecraft.core.Direction.byName(a[7]);
            for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]),
                    Integer.parseInt(a[4]), Integer.parseInt(a[5]), Integer.parseInt(a[6]))) {
                com.example.skyblocks.SkyPaint.get(lvl).paint(lvl, p.immutable(), face, sky);
            }
            return;
        }
        if (a[0].equals("#island")) {
            // "#island x y z size above depth  x y z ...": scans an island (as a scanner standing at x y z would) and puts
            // it in the Sky Islands / island paintings at each x y z after
            net.minecraft.core.BlockPos at = new net.minecraft.core.BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
            com.example.skyblocks.island.IslandData data = com.example.skyblocks.island.IslandScan.scan(lvl, at, Integer.parseInt(a[4]),
                    Integer.parseInt(a[5]), Integer.parseInt(a[6]));
            for (int i = 7; i + 2 < a.length; i += 3) {
                net.minecraft.core.BlockPos p = new net.minecraft.core.BlockPos(Integer.parseInt(a[i]), Integer.parseInt(a[i + 1]), Integer.parseInt(a[i + 2]));
                if (lvl.getBlockEntity(p) instanceof com.example.skyblocks.island.SkyIslandBlockEntity be) {
                    be.setIsland(data, net.minecraft.network.chat.Component.literal("Test Island"));
                }
            }
            SkyBlocksMod.LOGGER.info("Shadered+ render test: island scanned ({} blocks)", data == null ? -1 : data.size());
            return;
        }
        if (a[0].equals("#photo")) {
            int w = com.example.skyblocks.PhotoStore.W, h = com.example.skyblocks.PhotoStore.H;
            int[] rgb = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    // (a test picture: a sunset sky, a sun, hills, a lake - drawn at 160 x 120, scaled up)
                    int ox = x, oy = y;
                    x = x * 160 / w;
                    y = y * 120 / h;
                    float t = y / 120.0F;
                    int r = (int) (255 * (0.35F + 0.6F * t)), g = (int) (255 * (0.3F + 0.35F * t)), b = (int) (255 * (0.7F - 0.4F * t));
                    double sun = Math.hypot(x - 110, y - 52);
                    if (sun < 14) { r = 255; g = 220; b = 120; }
                    double hill = 78 + 10 * Math.sin(x * 0.05) + 6 * Math.sin(x * 0.13 + 1);
                    if (y > hill) { r = 50 + (int) (20 * Math.sin(x * 0.3)); g = 110 + (y - (int) hill); b = 60; }
                    if (y > 100) { r = 60; g = 110 + (int) (12 * Math.sin(x * 0.4 + y)); b = 170; }
                    rgb[oy * w + ox] = Math.min(255, Math.max(0, r)) << 16 | Math.min(255, Math.max(0, g)) << 8 | Math.min(255, Math.max(0, b));
                    x = ox;
                    y = oy;
                }
            }
            int id = com.example.skyblocks.PhotoStore.get(server).add(PhotoCodec.encodeFull(rgb, w, h));
            net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
            lvl.setBlock(pos, com.example.skyblocks.ModBlocks.PHOTO_FRAME.get().defaultBlockState()
                    .setValue(com.example.skyblocks.PhotoFrameBlock.FACING, net.minecraft.core.Direction.byName(a[4]))
                    .setValue(com.example.skyblocks.PhotoFrameBlock.STANDING, Boolean.parseBoolean(a[5]))
                    .setValue(com.example.skyblocks.PhotoFrameBlock.SIZE, a.length > 6 ? com.example.skyblocks.PhotoFrameBlock.Size.valueOf(a[6].toUpperCase())
                            : com.example.skyblocks.PhotoFrameBlock.Size.SMALL), 3);
            if (lvl.getBlockEntity(pos) instanceof com.example.skyblocks.PhotoFrameBlockEntity be) {
                be.setPhoto(new com.example.skyblocks.ModComponents.Photo(id, "Test", 1));
            }
        }
    }

    @SubscribeEvent
    public static void onRenderTestTick(ClientTickEvent.Post event) {
        if (!ON) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        try {
            switch (stage) {
                case 0 -> {
                    if (mc.getOverlay() == null && ((mc.screen instanceof TitleScreen && ticks > 40) || ticks > 600)) {
                        mc.options.pauseOnLostFocus = false;
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: making a world");
                        mc.createWorldOpenFlows().createFreshLevel("rendertest" + System.currentTimeMillis(),
                                new LevelSettings("Render test", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                                new WorldOptions(1L, false, false),
                                access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                                mc.screen);
                        stage = 1;
                        ticks = 0;
                    }
                }
                case 1 -> {
                    if (mc.level != null && mc.player != null && mc.getSingleplayerServer() != null) {
                        if (ticks > 40) {
                            MinecraftServer server = mc.getSingleplayerServer();
                            mc.setScreen(null);
                            mc.options.hideGui = true;
                            run(server, "gamerule doDaylightCycle false");
                            run(server, "gamerule doWeatherCycle false");
                            run(server, "gamerule doMobSpawning false");
                            run(server, "time set 6000");
                            for (String c : NEW ? NEW_SCENE : SCENE) {
                                run(server, c);
                            }
                            if (!NEW) {
                                for (String c : GroupThreeTest.SCENE) { // (the space upgrades' corner)
                                    run(server, c);
                                }
                                for (String c : GroupFourTest.SCENE) { // (the lights and party upgrades' corner)
                                    run(server, c);
                                }
                                for (String c : GroupFiveTest.SCENE) { // (the fire and lava upgrades' corner)
                                    run(server, c);
                                }
                                for (String c : GroupSixTest.SCENE) { // (the music upgrades' corner)
                                    run(server, c);
                                }
                                for (String c : GroupSevenTest.SCENE) { // (the screens and games upgrades' corner)
                                    run(server, c);
                                }
                                for (String c : GroupEightTest.SCENE) { // (the cats and cosy corner's)
                                    run(server, c);
                                }
                                for (String c : GroupNineTest.SCENE) { // (the mirrors, windows and filters')
                                    run(server, c);
                                }
                                for (String c : GroupTenTest.SCENE) { // (the movement and travel upgrades')
                                    run(server, c);
                                }
                                for (String c : GroupElevenTest.SCENE) { // (the machines and energy upgrades')
                                    run(server, c);
                                }
                                for (String c : GroupTwelveTest.SCENE) { // (the islands and photos upgrades')
                                    run(server, c);
                                }
                                for (String c : WaterTwoTest.SCENE) { // (the second round's water upgrades')
                                    run(server, c);
                                }
                                for (String c : WeatherTwoTest.SCENE) { // (the second round's weather and sky upgrades')
                                    run(server, c);
                                }
                                for (String c : SpaceTwoTest.SCENE) { // (the second round's space upgrades')
                                    run(server, c);
                                }
                                for (String c : LightsTwoTest.SCENE) { // (the second round's lights and party upgrades')
                                    run(server, c);
                                }
                                for (String c : FireTwoTest.SCENE) { // (the second round's fire upgrades')
                                    run(server, c);
                                }
                                for (String c : MusicTwoTest.SCENE) { // (the second round's music upgrades')
                                    run(server, c);
                                }
                                for (String c : ScreensTwoTest.SCENE) { // (the second round's screens and games')
                                    run(server, c);
                                }
                                for (String c : CatsTwoTest.SCENE) { // (the second round's cats and cosy corner's)
                                    run(server, c);
                                }
                                for (String c : MirrorsTwoTest.SCENE) { // (the second round's mirrors, windows and filters')
                                    run(server, c);
                                }
                                for (String c : MoveTwoTest.SCENE) { // (the second round's movement and travel')
                                    run(server, c);
                                }
                                for (String c : EnergyTwoTest.SCENE) { // (the second round's machines and energy)
                                    run(server, c);
                                }
                                for (String c : PhotoTwoTest.SCENE) { // (the second round's islands and photos)
                                    run(server, c);
                                }
                                for (String c : GardenTwoTest.SCENE) { // (the second round's gardens and pets)
                                    run(server, c);
                                }
                                for (String c : CatCheckTest.SCENE) { // (the cat in every mood and animation)
                                    run(server, c);
                                }
                                for (String c : IllusionTwoTest.SCENE) { // (the second round's illusions and time)
                                    run(server, c);
                                }
                                for (String c : ToysTwoTest.SCENE) { // (the second round's toys)
                                    run(server, c);
                                }
                                for (String c : DecorTwoTest.SCENE) { // (the second round's decorative lights)
                                    run(server, c);
                                }
                                for (String c : ShowTwoTest.SCENE) { // (the second round's stage show)
                                    run(server, c);
                                }
                                for (String c : WondersTwoTest.SCENE) { // (the second round's water and small wonders)
                                    run(server, c);
                                }
                                for (String c : PoolsTwoTest.SCENE) { // (the second round's pools and parties)
                                    run(server, c);
                                }
                                for (String c : BeachTwoTest.SCENE) { // (the second round at the beach)
                                    run(server, c);
                                }
                                for (String c : SplashTwoTest.SCENE) { // (the second round of splashing about)
                                    run(server, c);
                                }
                            }
                            stage = 2 + FROM;
                            ticks = 0;
                        }
                    } else if (ticks > 2400) {
                        SkyBlocksMod.LOGGER.warn("Shadered+ render test: no world after 2 minutes");
                        stage = 99;
                        ticks = 0;
                    }
                }
                default -> {
                    if (stage >= 2 && stage < 2 + end()) {
                        int spot = stage - 2;
                        if (ticks == 1 && "shaders".equals(TAG) && (spots()[spot].contains("burst ") || spots()[spot].startsWith("nobridge "))) {
                            stage++; // (with a shader pack the frames come slowly: no frame-by-frame spots)
                            ticks = 0;
                            return;
                        }
                        if (ticks == 20 && quarryUi && mc.player != null && mc.gameMode != null && mc.level != null) {
                            // (right-clicking the laser quarry: its screen)
                            mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
                                    new net.minecraft.world.phys.Vec3(1540.5, -59.0, -4.5), net.minecraft.core.Direction.UP, new net.minecraft.core.BlockPos(1540, -60, -5), false));
                        }
                        if (ticks == 20 && mirrorUi && mc.player != null && mc.gameMode != null && mc.level != null) {
                            // (crouching and right-clicking the vanity mirror with an empty hand: its menu, the real way)
                            boolean was = mc.player.input.shiftKeyDown;
                            boolean crouched = mc.player.isShiftKeyDown();
                            mc.player.input.shiftKeyDown = true;
                            mc.player.setShiftKeyDown(true);
                            boolean crouchSeen = mc.player.isSecondaryUseActive();
                            var useResult = mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
                                    new net.minecraft.world.phys.Vec3(-2.5, -59.5, 50.0), net.minecraft.core.Direction.NORTH, new net.minecraft.core.BlockPos(-3, -59, 50), false));
                            mc.player.input.shiftKeyDown = was;
                            mc.player.setShiftKeyDown(crouched);
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: mirror menu {} (crouching {}, hand {}, block {}, result {})",
                                    mc.screen instanceof MirrorModeScreen ? "opened" : "NOT opened", crouchSeen, mc.player.getMainHandItem(),
                                    mc.level.getBlockState(new net.minecraft.core.BlockPos(-3, -59, 50)), useResult);
                        }
                        if (ticks == 20 && waveUi && mc.player != null) {
                            // (the wave machine's screen)
                            mc.setScreen(new WaveMachineScreen(new net.minecraft.core.BlockPos(1656, -61, 0)));
                        }
                        if (ticks == 20 && padUi && mc.player != null && mc.gameMode != null && mc.level != null) {
                            // (right-clicking the big spin pad: its screen)
                            mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
                                    new net.minecraft.world.phys.Vec3(605.5, -59.75, -12.5), net.minecraft.core.Direction.UP, new net.minecraft.core.BlockPos(605, -60, -13), false));
                        }
                        if (ticks == 40 && elevCall != -2 && mc.getSingleplayerServer() != null) {
                            final int which = elevCall;
                            mc.getSingleplayerServer().execute(() -> {
                                for (int i = 0; i < 6; i++) {
                                    if ((which == -1 || which == i) && mc.getSingleplayerServer().overworld().getBlockEntity(
                                            new net.minecraft.core.BlockPos(700 + 10 * i, -61, 0)) instanceof com.example.skyblocks.ElevatorBaseBlockEntity e) {
                                        e.call(2);
                                    }
                                }
                            });
                        }
                        if (ticks == 30 && elevPress && mc.player != null && mc.level != null) {
                            // (pressing the button looked at, as a click does - the block behind it in the crosshair)
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: elevator button pressed: {} (crosshair on {})",
                                    ElevatorButtons.press(mc.player), mc.hitResult == null ? null : mc.hitResult.getType());
                        }
                        if (elevJump && ticks == 55 && mc.player != null && mc.level != null) {
                            // (dropped onto the cabin while it rises)
                            for (com.example.skyblocks.ElevatorCabinEntity c : mc.level.getEntitiesOfClass(com.example.skyblocks.ElevatorCabinEntity.class,
                                    new net.minecraft.world.phys.AABB(735, -64, -5, 746, -40, 5))) {
                                run(mc.getSingleplayerServer(), String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f", c.getX() + 0.4, c.landing() + 1.3, c.getZ() + 0.4));
                                SkyBlocksMod.LOGGER.info("Shadered+ render test: elevator jump: cabin at {}", c.landing());
                            }
                        }
                        if (elevCall >= 0 && !elevJump && ticks >= 60 && ticks < 80 && mc.player != null) {
                            // (walking about in the cabin as it rises)
                            mc.player.setDeltaMovement(mc.player.getDeltaMovement().add(ticks < 70 ? 0.03 : -0.03, 0.0, 0.0));
                        }
                        if (elevCall >= 0 && ticks > 45 && ticks < 100 && mc.player != null) {
                            // (each tick: never a step down while it rises)
                            if (mc.player.getY() < elevLastY - 0.005) {
                                elevDrops++;
                                SkyBlocksMod.LOGGER.info("Shadered+ render test: elevator step down at tick {}: {} -> {}", ticks,
                                        String.format(java.util.Locale.ROOT, "%.3f", elevLastY), String.format(java.util.Locale.ROOT, "%.3f", mc.player.getY()));
                            }
                            elevLastY = mc.player.getY();
                        } else if (elevCall >= 0 && ticks == 45 && mc.player != null) {
                            elevLastY = mc.player.getY();
                            elevDrops = 0;
                        }
                        if (elevCall >= 0 && ticks == 99) {
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: elevator steps down while rising: {}", elevDrops);
                        }
                        if (elevJump && ticks == 99 && mc.player != null) {
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: elevator jump: player y {}, riding {}",
                                    String.format(java.util.Locale.ROOT, "%.2f", mc.player.getY()), mc.player.getVehicle());
                        }
                        if (elevPress && ticks == 99 && mc.player != null) {
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: elevator button ride: player y {}", String.format(java.util.Locale.ROOT, "%.2f", mc.player.getY()));
                        }
                        if (ticks == 20 && elevUi && !(mc.screen instanceof ElevatorScreen)) {
                            ElevatorScreen.open(new net.minecraft.core.BlockPos(700, -61, 0));
                        }
                        if (ticks == 20 && timeUi && !(mc.screen instanceof TimeCrystalScreen) && mc.player != null && mc.gameMode != null) {
                            // (right-clicking it: its screen, the real way - a menu, with its shard slots)
                            net.minecraft.core.BlockPos crystal = new net.minecraft.core.BlockPos(655, -60, 0);
                            mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
                                    net.minecraft.world.phys.Vec3.atCenterOf(crystal), net.minecraft.core.Direction.UP, crystal, false));
                        }
                        if (ticks == 20 && coreUi && !(mc.screen instanceof PowerCoreScreen)) {
                            PowerCoreScreen.open(new net.minecraft.core.BlockPos(618, -57, 0));
                        }
                        if (ticks == 1) {
                            String where = spots()[spot];
                            // (the moon in a jar: the sky drawn without it)
                            com.example.skyblocks.MoonJar.clientCaught = where.startsWith("nomoon ");
                            if (where.startsWith("nomoon ")) {
                                where = where.substring(7);
                            }
                            com.example.skyblocks.SunJar.clientCaught = where.startsWith("nosun ");
                            if (where.startsWith("nosun ")) {
                                where = where.substring(6);
                            }
                            playGame = -1;
                            pickOnly = controls = moveList = watch = false;
                            // (holding a photo and the camera, the hand and HUD shown; or the cats walking on the spot)
                            boolean holdPhoto = where.startsWith("holdphoto "), holdCamera = where.startsWith("holdcamera ");
                            // (holding the sky wand and the rift knife, the HUD shown: their 3D models in the hands and the hotbar)
                            boolean holdWand = where.startsWith("holdwand ") || where.startsWith("holdtablet ");
                            // (sky things in the hotbar: a studio sky's and a built-in sky's, side by side)
                            boolean holdSky = where.startsWith("holdsky ");
                            if (holdSky) {
                                where = where.substring(8);
                                String[] items = {"studio_1_sky_block", "studio_1_liquid_bucket", "studio_1_stairs", "studio_1_wall", "studio_1_pane",
                                        "aurora_sky_block", "aurora_liquid_bucket", "aurora_stairs", "sky_studio"};
                                for (int k = 0; k < items.length; k++) {
                                    run(mc.getSingleplayerServer(), "item replace entity @a hotbar." + k + " with skyblocks:" + items[k]);
                                }
                            }
                            OiiaCatEntityRenderer.testWalk = where.startsWith("catwalk ");
                            if (holdPhoto || holdCamera || holdWand || OiiaCatEntityRenderer.testWalk) {
                                where = where.substring(where.indexOf(' ') + 1);
                            }
                            mc.options.hideGui = !(holdPhoto || holdCamera || holdWand || holdSky);
                            // (the power core's screen open, over the 7 chamber's star)
                            padUi = where.startsWith("padui ");
                            if (padUi) {
                                where = where.substring(6);
                                mc.options.hideGui = false;
                            }
                            if (where.startsWith("portalsky ")) {
                                where = where.substring(10);
                                if (mc.getSingleplayerServer() != null) { // (the portal given a sky, as a sky bucket would)
                                    var server = mc.getSingleplayerServer();
                                    server.execute(() -> {
                                        var level = server.overworld();
                                        var portal = com.example.skyblocks.portal.PortalSkies.wholePortal(level, new net.minecraft.core.BlockPos(1794, -59, -7));
                                        boolean set = com.example.skyblocks.portal.PortalSkies.get(level).set(level, portal,
                                                com.example.skyblocks.SkyTypes.type(0));
                                        SkyBlocksMod.LOGGER.info("Shadered+ render test: portal sky set on {} blocks: {}", portal.size(), set);
                                    });
                                }
                            }
                            where = PhotoTest.setup(mc, where);
                            where = ElevatorTest.setup(mc, where);
                            where = PowerTest.setup(mc, where);
                            where = TimeTest.setup(mc, where);
                            where = GalaxyTest.setup(mc, where);
                            where = GroupOneTest.setup(mc, where);
                            where = GroupTwoTest.setup(mc, where);
                            where = GroupThreeTest.setup(mc, where);
                            where = GroupFourTest.setup(mc, where);
                            where = GroupFiveTest.setup(mc, where);
                            where = GroupSixTest.setup(mc, where);
                            where = GroupSevenTest.setup(mc, where);
                            where = GroupEightTest.setup(mc, where);
                            where = GroupNineTest.setup(mc, where);
                            where = GroupTenTest.setup(mc, where);
                            where = GroupElevenTest.setup(mc, where);
                            where = GroupTwelveTest.setup(mc, where);
                            where = WaterTwoTest.setup(mc, where);
                            where = WeatherTwoTest.setup(mc, where);
                            where = SpaceTwoTest.setup(mc, where);
                            where = LightsTwoTest.setup(mc, where);
                            where = FireTwoTest.setup(mc, where);
                            where = MusicTwoTest.setup(mc, where);
                            where = ScreensTwoTest.setup(mc, where);
                            where = CatsTwoTest.setup(mc, where);
                            where = MirrorsTwoTest.setup(mc, where);
                            where = MoveTwoTest.setup(mc, where);
                            where = EnergyTwoTest.setup(mc, where);
                            where = PhotoTwoTest.setup(mc, where);
                            where = GardenTwoTest.setup(mc, where);
                            where = CatCheckTest.setup(mc, where);
                            where = IllusionTwoTest.setup(mc, where);
                            where = ToysTwoTest.setup(mc, where);
                            where = DecorTwoTest.setup(mc, where);
                            where = ShowTwoTest.setup(mc, where);
                            where = WondersTwoTest.setup(mc, where);
                            where = PoolsTwoTest.setup(mc, where);
                            where = BeachTwoTest.setup(mc, where);
                            where = SplashTwoTest.setup(mc, where);
                            mirrorUi = where.startsWith("mirrorui ");
                            if (mirrorUi) {
                                where = where.substring(9);
                                mc.options.hideGui = false;
                                if (mc.getSingleplayerServer() != null) { // (an empty hand: what opens the menu)
                                    var server = mc.getSingleplayerServer();
                                    server.execute(() -> server.getPlayerList().getPlayers().get(0)
                                            .setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY));
                                }
                            } else if (mc.screen instanceof MirrorModeScreen) {
                                mc.setScreen(null);
                            }
                            waveUi = where.startsWith("waveui ");
                            if (waveUi) {
                                where = where.substring(7);
                                mc.options.hideGui = false;
                            }
                            quarryUi = where.startsWith("quarryui ");
                            if (quarryUi) {
                                where = where.substring(9);
                                mc.options.hideGui = false;
                            }
                            elevCall = -2;
                            elevJump = false;
                            if (where.startsWith("elevcall ")) {
                                elevCall = -1;
                                where = where.substring(9);
                            } else if (where.startsWith("elevride ") || where.startsWith("elevjump ")) {
                                elevJump = where.startsWith("elevjump ");
                                String[] w = where.split(" ", 3);
                                elevCall = Integer.parseInt(w[1]);
                                where = w[2];
                            }
                            elevPress = where.startsWith("elevpress ");
                            if (elevPress) {
                                where = where.substring(10);
                            }
                            elevUi = where.startsWith("elevui ");
                            if (elevUi) {
                                where = where.substring(7);
                                mc.options.hideGui = false;
                            } else if (mc.screen instanceof ElevatorScreen) {
                                mc.setScreen(null);
                            }
                            timeUi = where.startsWith("timeui ");
                            if (timeUi) {
                                where = where.substring(7);
                                mc.options.hideGui = false;
                            } else if (mc.screen instanceof TimeCrystalScreen) {
                                mc.setScreen(null);
                            }
                            coreUi = where.startsWith("coreui ");
                            if (coreUi) {
                                where = where.substring(7);
                                mc.options.hideGui = false; // (opened once the player's there: see coreUi)
                            } else if (mc.screen instanceof PowerCoreScreen) {
                                mc.setScreen(null);
                            }
                            if (!waveUi && mc.screen instanceof WaveMachineScreen) {
                                mc.setScreen(null);
                            }
                            if (!quarryUi && mc.screen instanceof QuarryScreen) {
                                mc.player.closeContainer();
                            }
                            if (!padUi && mc.screen instanceof SpinPadScreen) {
                                mc.player.closeContainer();
                            }
                            if (holdWand) {
                                run(mc.getSingleplayerServer(), "item replace entity @a weapon.mainhand with skyblocks:sky_wand");
                                run(mc.getSingleplayerServer(), "item replace entity @a weapon.offhand with skyblocks:rift_knife");
                                run(mc.getSingleplayerServer(), "item replace entity @a hotbar.1 with skyblocks:rift_knife");
                                run(mc.getSingleplayerServer(), "item replace entity @a hotbar.2 with skyblocks:sun_jar[minecraft:block_state={sun:\"true\"}]");
                                run(mc.getSingleplayerServer(), "item replace entity @a hotbar.3 with skyblocks:sun_jar");
                                run(mc.getSingleplayerServer(), "item replace entity @a hotbar.4 with skyblocks:game_boy_filter");
                            }
                            if (holdPhoto || holdCamera) {
                                String photo = "skyblocks:photo[skyblocks:photo={id:1,by:\"Test\",day:1}]";
                                run(mc.getSingleplayerServer(), "item replace entity @a weapon.mainhand with " + (holdPhoto ? photo : "skyblocks:camera"));
                                run(mc.getSingleplayerServer(), "item replace entity @a weapon.offhand with " + (holdPhoto ? "skyblocks:camera" : photo));
                                run(mc.getSingleplayerServer(), "item replace entity @a hotbar.1 with " + photo);
                                run(mc.getSingleplayerServer(), "item replace entity @a hotbar.2 with skyblocks:camera");
                            }
                            if (where.startsWith("play ") || where.startsWith("playpick ") || where.startsWith("playmoves ") || where.startsWith("watch ")) { // (an arcade game, playing)
                                pickOnly = where.startsWith("playpick ");
                                watch = where.startsWith("watch ");
                                moveList = where.startsWith("playmoves ");
                                String[] w = where.split(" ", 3);
                                playGame = Integer.parseInt(w[1]);
                                where = w[2];
                            }
                            if (where.startsWith("pulse ")) { // (Pulse Rider: a disc ridden from some way in, a mode, a level)
                                String[] w = where.split(" ", 6);
                                com.example.skyblocks.client.arcade.PulseRider.testSource = "disc:" + w[1];
                                com.example.skyblocks.client.arcade.PulseRider.testSeek = Float.parseFloat(w[2]);
                                com.example.skyblocks.client.arcade.PulseRider.testMode = Integer.parseInt(w[3]);
                                com.example.skyblocks.client.arcade.PulseRider.testLevel = Integer.parseInt(w[4]);
                                playGame = 8;
                                where = w[5];
                            }
                            if (where.startsWith("nf ") || where.startsWith("rr ")) { // (Nightfall some way in / Royal Rush some moves in)
                                String[] w = where.split(" ", 4);
                                testGameKind = where.startsWith("nf ") ? 1 : 2;
                                testGameA = Float.parseFloat(w[1]);
                                testGameB = Integer.parseInt(w[2]);
                                playGame = testGameKind == 1 ? 9 : 10;
                                where = w[3];
                            }
                            if (where.startsWith("aqfeed ") || where.startsWith("aqtap ") || where.startsWith("aqplain ")) {
                                aqTest = where.startsWith("aqfeed ") ? 1 : where.startsWith("aqtap ") ? 2 : 3;
                                where = where.substring(where.indexOf(' ') + 1);
                                for (int k = 0; k < AquariumSettings.LOOKS.length; k++) AquariumSettings.setLook(k, aqTest != 3);
                            } else if (aqTest == 3) {
                                for (int k = 0; k < AquariumSettings.LOOKS.length; k++) AquariumSettings.setLook(k, true);
                                aqTest = 0;
                            } else {
                                aqTest = 0;
                            }
                            if (where.startsWith("controls ")) {
                                controls = true;
                                where = where.substring("controls ".length());
                            }
                            com.example.skyblocks.client.SkyUsage.itemParts = !where.startsWith("itemswhole ");
                            boolean farPortal = where.startsWith("farportal ");
                            if (farPortal != MirrorRenderer.forceFarPortals) {
                                MirrorRenderer.forceFarPortals = farPortal; // (portals drawn from their last pictures, as if the other end were far)
                                MirrorRenderer.portalsChanged();
                            }
                            if (farPortal) {
                                where = where.substring("farportal ".length());
                            }
                            MirrorCulling.noBridges = where.startsWith("nobridge ");
                            if (MirrorCulling.noBridges) {
                                where = where.substring("nobridge ".length());
                            }
                            burst = where.startsWith("burst ");
                            if (burst) {
                                where = where.substring("burst ".length());
                            }
                            moving = where.startsWith("move ");
                            if (moving) {
                                where = where.substring("move ".length());
                            }
                            if (where.startsWith("itemswhole ")) {
                                where = where.substring("itemswhole ".length());
                            }
                            // (Fabulous graphics for this one: its see-through things drawn into pictures of their own, mixed by depth)
                            boolean fabulous = where.startsWith("fabulous ");
                            if (fabulous) {
                                where = where.substring("fabulous ".length());
                            }
                            net.minecraft.client.GraphicsStatus graphics = fabulous ? net.minecraft.client.GraphicsStatus.FABULOUS : net.minecraft.client.GraphicsStatus.FANCY;
                            if (mc.options.graphicsMode().get() != graphics) {
                                mc.options.graphicsMode().set(graphics);
                                mc.levelRenderer.allChanged();
                            }
                            BlackHoleRenderer.noDepth = where.startsWith("nodepth "); // (as if the depth couldn't be copied)
                            if (BlackHoleRenderer.noDepth) {
                                where = where.substring("nodepth ".length());
                            }
                            ShaderPaintScreen.testStart = 0; // (the altar's editor opened as worn armour: 1 in 3D, 2 flat)
                            if (where.startsWith("worn ")) {
                                ShaderPaintScreen.testStart = 1;
                                where = where.substring("worn ".length());
                            } else if (where.startsWith("wornflat ")) {
                                ShaderPaintScreen.testStart = 2;
                                where = where.substring("wornflat ".length());
                            }
                            burnAt = null;
                            if (where.startsWith("burn ")) {
                                String[] w = where.split(" ");
                                burnAt = new net.minecraft.core.BlockPos(Integer.parseInt(w[1]), Integer.parseInt(w[2]), Integer.parseInt(w[3]));
                                where = String.join(" ", java.util.Arrays.copyOfRange(w, 4, w.length));
                            }
                            sonarTest = where.startsWith("sonar ");
                            if (sonarTest) {
                                where = where.substring(6);
                            }
                            echoTest = where.startsWith("echo ");
                            if (echoTest) {
                                where = where.substring(5);
                            }
                            arrowTest = where.startsWith("arrows ");
                            if (arrowTest) {
                                where = where.substring(7);
                            }
                            boolean open = where.startsWith("open ");
                            if (open) { // (right-click a block with an empty hand: its menu, in the picture)
                                where = "click " + where.substring(5);
                            }
                            if (where.startsWith("click ")) { // (then: right-click a block with glass, as a player would)
                                String[] w = where.split(" ");
                                clickAt = new net.minecraft.core.BlockPos(Integer.parseInt(w[1]), Integer.parseInt(w[2]), Integer.parseInt(w[3]));
                                where = String.join(" ", java.util.Arrays.copyOfRange(w, 4, w.length));
                                run(mc.getSingleplayerServer(), open ? "item replace entity @a weapon.mainhand with minecraft:air"
                                        : "item replace entity @a weapon.mainhand with minecraft:glass");
                            } else {
                                clickAt = null;
                            }
                            if (where.startsWith("night ")) {
                                run(mc.getSingleplayerServer(), "time set 18000");
                                where = where.substring(6);
                            } else if (where.startsWith("morning ")) {
                                run(mc.getSingleplayerServer(), "time set 1500"); // (the sun low in the east)
                                where = where.substring(8);
                            } else {
                                run(mc.getSingleplayerServer(), "time set 6000");
                            }
                            if (where.startsWith("rain ")) {
                                run(mc.getSingleplayerServer(), "weather rain");
                                where = where.substring(5);
                            } else {
                                run(mc.getSingleplayerServer(), "weather clear");
                            }
                            run(mc.getSingleplayerServer(), "tp @a " + where);
                            mc.setScreen(null);
                        }
                        if (ticks == 90 && burnAt != null) {
                            run(mc.getSingleplayerServer(), "setblock " + burnAt.getX() + " " + burnAt.getY() + " " + burnAt.getZ() + " minecraft:redstone_block");
                        }
                        if (ticks == 75 && sonarTest && mc.player != null) {
                            com.example.skyblocks.client.SonarPulse.start(mc.player, com.example.skyblocks.SonarItem.entries(new net.minecraft.world.item.ItemStack(com.example.skyblocks.ModItems.SONAR.get())));
                        }
                        if (echoTest && ticks >= 40 && ticks < 98 && ticks % 3 == 0) {
                            run(mc.getSingleplayerServer(), "execute as @e[tag=echo] at @s run tp @s ~0.3 ~ ~0.12 ~9 ~");
                        }
                        if (ticks == 97 && sonarTest) {
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: sonar - {}", com.example.skyblocks.client.SonarPulse.debug());
                        }
                        if (ticks == 72 && arrowTest) { // (glowing arrows and a trident, across the view)
                            String glow = "components:{\"skyblocks:sky_glow\":\"SKYBLOCKS_GOLDEN_HOUR\"}";
                            run(mc.getSingleplayerServer(), "summon minecraft:arrow 1205 -58.3 -4 {NoGravity:1b,Motion:[-0.35d,0.0d,0.0d],item:{id:\"minecraft:arrow\",count:1," + glow + "}}");
                            run(mc.getSingleplayerServer(), "summon minecraft:arrow 1206 -57.6 -3 {NoGravity:1b,Motion:[-0.4d,0.0d,0.0d],item:{id:\"minecraft:arrow\",count:1," + glow + "}}");
                            run(mc.getSingleplayerServer(), "summon minecraft:trident 1206 -58.9 -3.5 {NoGravity:1b,Motion:[-0.3d,0.0d,0.0d],item:{id:\"minecraft:trident\",count:1," + glow + "}}");
                            // (and one flying straight away from the camera, as one just shot)
                            run(mc.getSingleplayerServer(), "summon minecraft:arrow 1200.2 -56.9 -7.6 {NoGravity:1b,Motion:[0.0d,0.0d,0.45d],item:{id:\"minecraft:arrow\",count:1," + glow + "}}");
                        }
                        if (ticks == 97 && arrowTest) {
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: glow trails - {}", com.example.skyblocks.client.GlowTrails.debug());
                        }
                        if (ticks == 97 && echoTest) {
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: echo - {}", com.example.skyblocks.client.EchoField.debug());
                        }
                        if (ticks == 30 && clickAt != null && mc.player != null && mc.gameMode != null) {
                            net.minecraft.world.phys.BlockHitResult hit = new net.minecraft.world.phys.BlockHitResult(
                                    net.minecraft.world.phys.Vec3.atCenterOf(clickAt).add(0.0, 0.4, 0.0), net.minecraft.core.Direction.UP, clickAt, false);
                            var r = mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: clicked {} with {}: {}", clickAt, mc.player.getMainHandItem(), r);
                        }
                        if (ticks == 45 && mc.screen instanceof ArcadeScreen arcade) {
                            if (controls) {
                                arcade.testControls();
                            } else if (playGame >= 0) {
                                arcade.testPlay(playGame, playGame == 7 && !pickOnly ? new int[] {org.lwjgl.glfw.GLFW.GLFW_KEY_U, org.lwjgl.glfw.GLFW.GLFW_KEY_U} : new int[0]);
                                if (testGameKind == 1 && arcade.testGame() instanceof com.example.skyblocks.client.arcade.Nightfall nf) {
                                    nf.skip(testGameA);
                                    com.example.skyblocks.client.arcade.Nightfall.autopilot = testGameB != 1;
                                    if (testGameB == 1) nf.testLevelUp();
                                } else if (testGameKind == 2 && arcade.testGame() instanceof com.example.skyblocks.client.arcade.RoyalRush rr) {
                                    rr.testRun((int) testGameA, testGameB == 1, testGameB == 2);
                                }
                                testGameKind = 0;
                            }
                        }
                        if (watch && ticks == 70 && mc.screen instanceof ArcadeScreen arcade) {
                            arcade.testKey(org.lwjgl.glfw.GLFW.GLFW_KEY_D); // (the stick pushed, a button held: seen on the cabinet)
                        }
                        if (watch && ticks == 92) {
                            mc.setScreen(null); // (looking at it from the room, the game's picture still on)
                        }
                        if (ticks == 94 && playGame == 7 && !pickOnly && mc.screen instanceof ArcadeScreen arcade) {
                            arcade.testKey(moveList ? org.lwjgl.glfw.GLFW.GLFW_KEY_H : org.lwjgl.glfw.GLFW.GLFW_KEY_J); // (a kick, mid-fight; or the move list)
                        }
                        if (ticks == 80 && clickAt != null) {
                            var sbe = mc.getSingleplayerServer().overworld().getBlockEntity(clickAt);
                            var cbe = mc.level.getBlockEntity(clickAt);
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: after the click - server {} dome {} speed {}, client {} dome {} speed {}",
                                    sbe, sbe instanceof com.example.skyblocks.SolarSystemBlockEntity a ? a.dome() : null,
                                    sbe instanceof com.example.skyblocks.SolarSystemBlockEntity a2 ? a2.speed() : null,
                                    cbe, cbe instanceof com.example.skyblocks.SolarSystemBlockEntity b ? b.dome() : null,
                                    cbe instanceof com.example.skyblocks.SolarSystemBlockEntity b2 ? b2.speed() : null);
                        }
                        if (burst && ticks == 2 && mc.player != null) { // (flying: standing still in the air)
                            mc.player.getAbilities().flying = true;
                            mc.player.onUpdateAbilities();
                        }
                        if (moving && ticks >= 50 && ticks < 100 && mc.player != null) {
                            // (walking sideways, as a player would: the camera between ticks follows smoothly)
                            mc.player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                            mc.player.setPos(mc.player.getX() + 0.12, mc.player.getY(), mc.player.getZ());
                        }
                        burstOn = burst && ticks >= 70 && ticks < 100;
                        if (aqTest == 1 && ticks == 70) { // (food sprinkled into the big tank)
                            ClientAccess.aquariumEvent(new net.minecraft.core.BlockPos(1702, -58, 1), 1, 0.5F, 1.0F, 0.5F, 7);
                            ClientAccess.aquariumEvent(new net.minecraft.core.BlockPos(1701, -58, 0), 1, 0.5F, 1.0F, 0.5F, 11);
                        }
                        if (aqTest == 2 && ticks == 92) { // (a knock on its glass)
                            ClientAccess.aquariumEvent(new net.minecraft.core.BlockPos(1702, -59, 1), 0, 0.5F, 0.5F, 1.0F, 0);
                        }
                        if (ticks == 60) {
                            WorldTiming.force = true;
                            timedFrames = WorldTiming.frames;
                            timedFrom = System.nanoTime();
                        }
                        if (ticks == 99) { // (how long its frames took: the whole frame, and by part)
                            long n = WorldTiming.frames - timedFrames;
                            double ms = n > 0 ? (System.nanoTime() - timedFrom) / 1.0e6 / n : -1.0;
                            java.util.List<String> lines = new java.util.ArrayList<>();
                            WorldTiming.report(lines);
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: timing spot {} ({}): {} frames, {} ms a frame\n  {}", spot, spots()[spot],
                                    n, String.format(java.util.Locale.ROOT, "%.1f", ms), String.join("\n  ", lines));
                        }
                        if (elevCall >= 0 && (ticks == 39 || ticks == 99) && mc.player != null) {
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: elevator ride, tick {}: player y {}, riding {}, its floor drawn at {}", ticks,
                                    String.format(java.util.Locale.ROOT, "%.3f", mc.player.getY()), mc.player.getVehicle(),
                                    mc.player.getVehicle() instanceof com.example.skyblocks.ElevatorCabinEntity c
                                            ? String.format(java.util.Locale.ROOT, "%.3f", c.shownLanding(1.0F)) : "-");
                        }
                        if (ticks == 2) {
                            if (ticks == 2 && mc.getSingleplayerServer() != null) {
                            // the pig put in the dark fountain: carried up it, then thrown out over the top to float down
                            // (it used to be held at the top for as long as the column stood)
                            var server = mc.getSingleplayerServer();
                            server.execute(() -> {
                                var lvl = server.overworld();
                                for (var e : lvl.getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class,
                                        new net.minecraft.world.phys.AABB(498, -64, -20, 540, 0, 20), p -> p.hasCustomName() && "fountain_rider".equals(p.getCustomName().getString()))) {
                                    SkyBlocksMod.LOGGER.info("Shadered+ render test: fountain rider at y {} , {} from the middle", String.format("%.1f", e.getY()),
                                            String.format("%.2f", Math.hypot(e.getX() - 518.5, e.getZ() - 0.5)));
                                }
                            });
                        }
                        MachineRenderers.Weather.testCloud = spot == 364 ? 2 : spot == 365 ? 3 : -1;
                            PowerCoreRenderer.testArcs = spot == 367;
                        }
                        if (spot == 366 && ticks == 97 && mc.level != null
                                && mc.level.getBlockEntity(new net.minecraft.core.BlockPos(1312, -58, 2)) instanceof com.example.skyblocks.StarForgeBlockEntity sf) {
                            sf.hotItem = new net.minecraft.world.item.ItemStack(com.example.skyblocks.ModItems.STAR_GOLD_INGOT.get());
                            sf.hotAt = System.currentTimeMillis() - 400;
                        }
                        if ((spot == 368 || spot == 369) && ticks % 20 == 0) {
                            var tvp = com.example.skyblocks.client.tv.TvPlayers.existing(new net.minecraft.core.BlockPos(spot == 368 ? 1300 : 1316, -60, 14));
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: television spot {}, tick {}: {}", spot, ticks, tvp == null ? "no player"
                                    : tvp.state() + " '" + tvp.title() + "' " + tvp.position() + "/" + tvp.duration() + " ms, picture " + tvp.pictureWidth() + "x"
                                    + tvp.pictureHeight() + (tvp.error().isEmpty() ? "" : ", error: " + tvp.error()));
                        }
                        if (spot == 373 && com.example.skyblocks.client.tv.VideoPlayer.testMusic == null) {
                            com.example.skyblocks.client.tv.VideoPlayer.testMusic = com.example.skyblocks.client.tv.Music.sample();
                        } else if (spot != 373) {
                            com.example.skyblocks.client.tv.VideoPlayer.testMusic = null;
                        }
                        com.example.skyblocks.client.GamingGearRenderer.testMusic = spot >= 376 && spot <= 378;
                        if (spot == 386 && ticks == 60 && mc.getSingleplayerServer() != null) {
                            var srv = mc.getSingleplayerServer();
                            srv.execute(() -> {
                                if (srv.overworld().getBlockEntity(new net.minecraft.core.BlockPos(1366, -60, 35)) instanceof com.example.skyblocks.RecordCrateBlockEntity c) c.flip();
                            });
                        }
                        com.example.skyblocks.client.RecordLatheRenderer.testProgress = spot == 389 || spot == 390 ? 0.45F : -1;
                        // (the gaming desk: its desktop; the keyboard's search; a game on the monitor; the chairs; sitting)
                        net.minecraft.core.BlockPos deskMonitor = new net.minecraft.core.BlockPos(1354, -59, 34);
                        if (spot == 381 && ticks == 60) {
                            mc.setScreen(new com.example.skyblocks.client.tv.SearchScreen(deskMonitor, false));
                        }
                        if (spot == 382 && ticks == 50) {
                            mc.setScreen(new ArcadeScreen(deskMonitor, true));
                        }
                        if (spot == 382 && ticks == 56 && mc.screen instanceof ArcadeScreen as) {
                            as.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0);
                        }
                        if (spot == 384 && ticks == 40 && mc.getSingleplayerServer() != null) {
                            var srv = mc.getSingleplayerServer();
                            srv.execute(() -> {
                                var sp = srv.getPlayerList().getPlayers().get(0);
                                com.example.skyblocks.ChairSeatEntity.sit(sp.serverLevel(), new net.minecraft.core.BlockPos(1354, -60, 36), net.minecraft.core.Direction.NORTH, sp);
                            });
                        }
                        if (ticks == 2) {
                            mc.options.setCameraType(spot == 384 ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT : net.minecraft.client.CameraType.FIRST_PERSON);
                        }
                        com.example.skyblocks.client.BeatRenderers.testBeat = spot == 375 ? (float) (0.5 + 0.5 * Math.sin(ticks * 0.6))
                                : GroupFourTest.holdsBeat() ? com.example.skyblocks.client.BeatRenderers.testBeat : -1; // (GroupFourTest's beat lamp spot: its own beat)
                        if (spot >= 391 && spot <= 405) {
                            // (pocket players: its words round you, in each style; the settings; dyed ones in frames)
                            LyricsWorld.testAt = spot == 395 ? -1 : 2300;
                            if (ticks == 2) {
                                LyricsSettings.get().letters = spot == 398 ? LyricsSettings.Letters.ROUNDED : spot == 399 ? LyricsSettings.Letters.ELEGANT
                                        : spot == 400 ? LyricsSettings.Letters.TYPEWRITER : spot == 401 ? LyricsSettings.Letters.SPORTY : LyricsSettings.Letters.PIXEL;
                                if (spot == 402) LyricsSettings.get().letters = LyricsSettings.Letters.SCRIPT;
                                LyricsSettings.get().secondColour = spot == 392 || spot == 401 ? 0x7FE0FF : 0xFFFFFF;
                                if (spot == 403) LyricsSettings.get().letters = LyricsSettings.Letters.BUBBLY;
                                LyricsSettings.get().style = spot == 402 ? LyricsSettings.Style.WORLD : spot == 403 ? LyricsSettings.Style.SPIRAL : spot == 392 ? LyricsSettings.Style.KARAOKE : spot == 393 ? LyricsSettings.Style.SPIRAL
                                        : LyricsSettings.Style.FLOATING;
                                mc.options.setCameraType(spot == 396 || spot == 395 || spot == 403 ? net.minecraft.client.CameraType.FIRST_PERSON
                                        : spot == 397 ? net.minecraft.client.CameraType.THIRD_PERSON_BACK : net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                                if (spot == 396) mc.options.hideGui = false;
                                if (mc.getSingleplayerServer() != null && spot != 395) {
                                    var server = mc.getSingleplayerServer();
                                    server.execute(() -> {
                                        var sp = server.getPlayerList().getPlayers().get(0);
                                        net.minecraft.world.item.ItemStack pp = new net.minecraft.world.item.ItemStack(com.example.skyblocks.ModItems.POCKET_PLAYER.get());
                                        pp.set(com.example.skyblocks.ModComponents.TABLET.get(), new com.example.skyblocks.TabletState(new java.util.UUID(7, 8),
                                                "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_1MB.mp4", "", 0, false, 0, 70, true, 0, false, 0, 0));
                                        sp.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, pp);
                                    });
                                }
                            }
                            if (spot == 402) {
                                LyricsWorld.testAt = ticks * 60L % 14000;
                                mc.player.setYRot(180 + ticks * 0.6F);
                            }
                            if (spot == 404 && ticks == 60) mc.setScreen(new LettersScreen(null, LyricsSettings.get()));
                            if (spot == 405 && ticks == 60) {
                                LyricsSettings.get().style = LyricsSettings.Style.KARAOKE;
                                LyricsSettings.get().letters = LyricsSettings.Letters.BUBBLY;
                                mc.setScreen(new ColourScreen(null, LyricsSettings.get(), "Colour", 0xFF7AD9, c -> { }));
                            }
                            if ((spot == 394 || spot == 401) && ticks == 60) mc.setScreen(new LyricsSettingsScreen(null));
                        }
                        if (spot == 372 && TV_STRESS > 0 && ticks % 20 == 0 && ticks >= 20 && mc.getSingleplayerServer() != null) {
                            // (the TV stress test: the tablet's video switched over and over - each time its decoders stopped
                            // and new ones started, as when the game crashed - the spot held till it's done)
                            int n = ++tvSwitches;
                            var server = mc.getSingleplayerServer();
                            server.execute(() -> {
                                var sp = server.getPlayerList().getPlayers().get(0);
                                net.minecraft.world.item.ItemStack tab = new net.minecraft.world.item.ItemStack(com.example.skyblocks.ModItems.TABLET.get());
                                tab.set(com.example.skyblocks.ModComponents.TABLET.get(), new com.example.skyblocks.TabletState(new java.util.UUID(5, 6),
                                        "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_1MB.mp4" + (n % 2 == 0 ? "" : "?switch=" + n),
                                        "", 0, false, 0, 70, true, 0, false, 0, 0));
                                sp.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tab);
                            });
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: TV stress switch {} of {}", n, TV_STRESS);
                            if (n < TV_STRESS && ticks >= 80) {
                                ticks = 19; // (held at this spot: switched again)
                            }
                        }
                        if (spot == 372 && ticks == 2 && mc.getSingleplayerServer() != null) {
                            var server = mc.getSingleplayerServer();
                            server.execute(() -> {
                                var sp = server.getPlayerList().getPlayers().get(0);
                                net.minecraft.world.item.ItemStack tab = new net.minecraft.world.item.ItemStack(com.example.skyblocks.ModItems.TABLET.get());
                                tab.set(com.example.skyblocks.ModComponents.TABLET.get(), new com.example.skyblocks.TabletState(new java.util.UUID(5, 6),
                                        "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_1MB.mp4", "", 0, false, 0, 70, true, 0, false, 0, 0));
                                sp.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tab);
                            });
                        }
                        if (spot == 363 && ticks >= 60 && mc.level != null
                                && mc.level.getBlockEntity(new net.minecraft.core.BlockPos(1266, -58, 2)) instanceof com.example.skyblocks.WhirlpoolBlockEntity wp) {
                            // (the plain tank: two fluids being poured in)
                            for (int k = 0; k < Math.min(2, wp.entries().size()); k++) {
                                wp.pouredAt.put(wp.entries().get(k).fluid.getFluid(), System.currentTimeMillis());
                            }
                        }
                        if (spot == 362 && ticks == 90 && mc.screen instanceof PowerCoreScreen ps) {
                            ps.showLinks();
                        }
                        if (spot >= 353 && spot <= 355 && ticks == 80) { // (the guide: a machine's page; a structure; searching)
                            mc.setScreen(spot == 353 ? GuideScreen.at("machines", 2, "") : spot == 354 ? GuideScreen.at("structures", 0, "")
                                    : GuideScreen.at("machines", 0, "core"));
                        }
                        if ((spot == 351 || spot == 352) && ticks == 99 && mc.level != null
                                && mc.level.getBlockEntity(new net.minecraft.core.BlockPos(1295, -60, 3)) instanceof com.example.skyblocks.ParticleAcceleratorBlockEntity pa) {
                            // (a collision, caught mid-crash and as what it made rises)
                            pa.flashAt = System.currentTimeMillis();
                            MachineRenderers.Accelerator.testAge = spot == 351 ? 0.26F : 0.95F;
                            pa.flashKind = 1;
                            pa.clientSparked = false;
                            pa.clientSmashed = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL_BLOCK);
                            pa.clientMade = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND);
                        }
                        if (ticks == 99 && com.example.skyblocks.client.arcade.PulseRider.testSource != null && pulseWait++ < 400
                                && !com.example.skyblocks.client.arcade.PulseRider.testRiding()) {
                            ticks = 98; // (Pulse Rider: the song read and its track built first - then a moment of the ride)
                        } else if (ticks == 99 && com.example.skyblocks.client.arcade.PulseRider.testSource != null && pulseRode++ < 30) {
                            ticks = 98;
                        }
                        PhotoTest.tick(mc, ticks, spot, TAG);
                        ElevatorTest.tick(mc, ticks, spot);
                        PowerTest.tick(mc, ticks, spot);
                        TimeTest.tick(mc, ticks, spot);
                        GalaxyTest.tick(mc, ticks, spot);
                        GroupOneTest.tick(mc, ticks, spot);
                        GroupTwoTest.tick(mc, ticks, spot);
                        GroupThreeTest.tick(mc, ticks, spot);
                        GroupFourTest.tick(mc, ticks, spot);
                        GroupFiveTest.tick(mc, ticks, spot);
                        GroupSixTest.tick(mc, ticks, spot);
                        GroupSevenTest.tick(mc, ticks, spot);
                        GroupEightTest.tick(mc, ticks, spot);
                        GroupNineTest.tick(mc, ticks, spot);
                        GroupTenTest.tick(mc, ticks, spot);
                        GroupElevenTest.tick(mc, ticks, spot);
                        GroupTwelveTest.tick(mc, ticks, spot);
                        WaterTwoTest.tick(mc, ticks, spot);
                        WeatherTwoTest.tick(mc, ticks, spot);
                        SpaceTwoTest.tick(mc, ticks, spot);
                        LightsTwoTest.tick(mc, ticks, spot);
                        FireTwoTest.tick(mc, ticks, spot);
                        MusicTwoTest.tick(mc, ticks, spot);
                        ScreensTwoTest.tick(mc, ticks, spot);
                        CatsTwoTest.tick(mc, ticks, spot);
                        MirrorsTwoTest.tick(mc, ticks, spot);
                        MoveTwoTest.tick(mc, ticks, spot);
                        EnergyTwoTest.tick(mc, ticks, spot);
                        PhotoTwoTest.tick(mc, ticks, spot);
                        GardenTwoTest.tick(mc, ticks, spot);
                        IllusionTwoTest.tick(mc, ticks, spot);
                        ToysTwoTest.tick(mc, ticks, spot);
                        DecorTwoTest.tick(mc, ticks, spot);
                        ShowTwoTest.tick(mc, ticks, spot);
                        WondersTwoTest.tick(mc, ticks, spot);
                        PoolsTwoTest.tick(mc, ticks, spot);
                        BeachTwoTest.tick(mc, ticks, spot);
                        SplashTwoTest.tick(mc, ticks, spot);
                        if (PhotoTest.hold(ticks)) {
                            ticks = 98; // (its photo not in yet)
                        }
                        if (ticks == 100) { // (the chunks built, the shaders warmed up)
                            com.example.skyblocks.client.arcade.PulseRider.testSource = null;
                            pulseWait = pulseRode = 0;
                            String name = "rendertest_" + TAG + "_" + spot + ".png";
                            Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), msg -> {});
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: took {}", name);
                            for (var t : TIMES.entrySet()) {
                                SkyBlocksMod.LOGGER.info("Shadered+ render test: timing {} at {}: {} calls, {} us each", t.getKey(), spot, t.getValue()[0],
                                        String.format("%.1f", t.getValue()[1] / 1000.0 / Math.max(1, t.getValue()[0])));
                            }
                            TIMES.clear();
                            stage++;
                            ticks = 0;
                        }
                    } else if (stage == 2 + end() || stage == 99) {
                        if (ticks == 60) {
                            SkyBlocksMod.LOGGER.info("Shadered+ render test done");
                            mc.stop();
                        }
                    }
                }
            }
        } catch (Throwable t) {
            SkyBlocksMod.LOGGER.error("Shadered+ render test failed", t);
            stage = 99;
            ticks = 0;
        }
    }
}
