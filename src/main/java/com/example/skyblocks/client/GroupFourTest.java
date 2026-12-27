package com.example.skyblocks.client;

import com.example.skyblocks.BeatLampBlock;
import com.example.skyblocks.GlowColourBlockEntity;
import com.example.skyblocks.LavaLampBlock;
import com.example.skyblocks.ModEntities;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SkyLanternEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The render test's lights and party upgrades (RenderTest): the lava lamp warming up, the tesla coil striking lightning
 * rods, the beat lamp's redstone, neon tube glows, spotlight patterns, stage pyro, tinted fog bursts, the new laser
 * patterns, the shader light's colour cycle, and the paper sky lantern - standing, hanging and flying away. Its own
 * corner of the world is built by the scene's lines (SCENE).
 */
final class GroupFourTest {
    private GroupFourTest() {}

    static final BlockPos COLD_LAMP = new BlockPos(2316, -60, 4), COIL = new BlockPos(2322, -60, 4), BEAT = new BlockPos(2330, -60, 4);
    static final BlockPos FOG = new BlockPos(2372, -60, 2);
    static final BlockPos[] RODS = {new BlockPos(2325, -60, 4), new BlockPos(2322, -60, 7)};
    private static final String[] MODES = {"g4lava", "g4tesla", "g4beat", "g4neon", "g4spot", "g4stage", "g4fog", "g4laser", "g4shader", "g4lantern", "g4fly"};
    private static String mode = "";
    private static int strikes, maxSignal;
    private static boolean[] rodWas = new boolean[2];

    static final String[] SCENE = {
            "forceload add 2304 -10 2404 18",
            "fill 2304 -61 -10 2404 -61 18 minecraft:smooth_stone", "fill 2304 -60 -10 2404 -45 18 minecraft:air",
            "fill 2304 -60 10 2404 -52 10 minecraft:stone_bricks",
            // lava lamps: steady, lively, and one just switched on (warming up)
            "setblock 2312 -60 4 skyblocks:lava_lamp", "setblock 2314 -60 4 skyblocks:lava_lamp{colour:4062976,speed:2}",
            "setblock 2316 -60 4 skyblocks:lava_lamp[lit=false]{colour:3847130}",
            // a tesla coil and two lightning rods within its reach
            "setblock 2322 -60 4 skyblocks:tesla_coil", "setblock 2325 -60 4 minecraft:lightning_rod", "setblock 2322 -60 7 minecraft:lightning_rod",
            // a beat lamp and a redstone lamp by it
            "setblock 2330 -60 4 skyblocks:beat_lamp", "setblock 2331 -60 4 minecraft:redstone_lamp",
            // neon tubes on the wall: chasing, flickering, pulsing
            "fill 2336 -58 9 2343 -58 9 skyblocks:neon_tube[down=false,south=true,color=lime]{mode:3}",
            "fill 2336 -56 9 2343 -56 9 skyblocks:neon_tube[down=false,south=true,color=pink]{mode:1}",
            "fill 2336 -54 9 2343 -54 9 skyblocks:neon_tube[down=false,south=true,color=cyan]{mode:2}",
            // spotlights aimed at the wall: stars, wide dots, leaves
            "setblock 2348 -60 4 skyblocks:spotlight[facing=up]{aim_yaw:0.0f,aim_pitch:0.12f,pattern:1}",
            "setblock 2352 -60 4 skyblocks:spotlight[facing=up]{aim_yaw:0.0f,aim_pitch:0.12f,pattern:2,width:2,colour:16733695}",
            "setblock 2356 -60 4 skyblocks:spotlight[facing=up]{aim_yaw:0.0f,aim_pitch:0.12f,pattern:4,colour:8453888}",
            // a stage, red bulbs, pyro on
            "fill 2362 -60 3 2365 -60 5 skyblocks:stage[bulbs=14,pyro=true]",
            // a fog machine, purple fog, set to bursts
            "setblock 2372 -60 2 skyblocks:fog_machine[facing=south]{tint:8991416,bursts:1b,front:6,left:2,right:2,height:2}",
            // lasers: a starburst, green waves
            "setblock 2380 -57 3 skyblocks:laser_projector[facing=south]{pattern:6}",
            "setblock 2384 -57 3 skyblocks:laser_projector[facing=south]{pattern:5,colour:65280}",
            // a shader light cycling colours
            "setblock 2392 -60 4 skyblocks:shader_light[level=6]{colour:16711680,mode:3}",
            // sky lanterns: standing, and hanging from a beam
            "setblock 2398 -60 4 skyblocks:sky_lantern{sky:\"SKYBLOCKS_GOLDEN_HOUR\",pass:\"NORMAL\"}",
            "setblock 2401 -57 4 minecraft:spruce_planks", "setblock 2401 -58 4 skyblocks:sky_lantern[hanging=true]{sky:\"SPACE\",pass:\"NORMAL\"}",
    };

    private static String lastWhere = "";

    /** (The beat lamp's spot: the beat it plays kept, not cleared by the render test each tick.) */
    static boolean holdsBeat() {
        return mode.equals("g4beat");
    }

    static String setup(Minecraft mc, String where) {
        String[] parts = where.split(" ");
        if (where.equals(lastWhere) && java.util.Arrays.asList(MODES).contains(parts[0])) {
            return String.join(" ", java.util.Arrays.copyOfRange(parts, 1, parts.length)); // (the same spot asked again: set up once)
        }
        lastWhere = where;
        if (!mode.isEmpty()) {
            BeatRenderers.testBeat = -1;
            StageRenderer.testBass = -1;
        }
        mode = "";
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        strikes = 0;
        maxSignal = 0;
        rodWas = new boolean[2];
        if (mode.equals("g4beat")) BeatRenderers.testBeat = 0;
        if (mode.equals("g4stage")) StageRenderer.testBass = 0;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            String m = mode;
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                switch (m) {
                    case "g4lava" -> {
                        BlockState s = lvl.getBlockState(COLD_LAMP);
                        if (s.getBlock() instanceof LavaLampBlock) lvl.setBlock(COLD_LAMP, s.setValue(LavaLampBlock.LIT, true), 3);
                    }
                    case "g4fly" -> {
                        SkyLanternEntity flying = new SkyLanternEntity(ModEntities.SKY_LANTERN.get(), lvl);
                        flying.setSky("SKYBLOCKS_GOLDEN_HOUR", "NORMAL");
                        flying.moveTo(2396.5, -60, 6.5, 30.0F, 0.0F);
                        lvl.addFreshEntity(flying);
                    }
                    default -> {}
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (mode.isEmpty() || server == null) {
            return;
        }
        String m = mode;
        if (m.equals("g4beat") && ticks == 30) BeatRenderers.testBeat = 1; // (a beat: the lamp's pulse, and loud music)
        if (m.equals("g4lava") && ticks == 40 && mc.level != null && mc.level.getBlockEntity(COLD_LAMP) instanceof GlowColourBlockEntity lamp) {
            lamp.warmth = 0.0F; // (seen cold, as if switched on before your eyes - once its chunk is here)
            lamp.warmthTime = System.nanoTime();
        }
        if (m.equals("g4stage") && ticks == 96) StageRenderer.testBass = 1; // (a hard beat: pyro in the shot)
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            switch (m) {
                case "g4tesla" -> {
                    for (int i = 0; i < RODS.length; i++) {
                        BlockState s = lvl.getBlockState(RODS[i]);
                        boolean on = s.getBlock() instanceof LightningRodBlock && s.getValue(LightningRodBlock.POWERED);
                        if (on && !rodWas[i]) strikes++;
                        rodWas[i] = on;
                    }
                }
                case "g4beat" -> {
                    BlockState s = lvl.getBlockState(BEAT);
                    maxSignal = Math.max(maxSignal, s.getSignal(lvl, BEAT, Direction.WEST));
                }
                case "g4fog" -> {
                    if (ticks == 50) lvl.setBlock(FOG.west(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3); // (a pulse: a burst)
                }
                default -> {}
            }
            if (ticks != 99) {
                return;
            }
            switch (m) {
                case "g4tesla" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: tesla coil at {}: lightning rods struck {} times", spot, strikes);
                case "g4beat" -> {
                    BlockState s = lvl.getBlockState(BEAT);
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: beat lamp at {}: pulse {} (strongest), comparator {}", spot, maxSignal,
                            s.getBlock() instanceof BeatLampBlock ? s.getAnalogOutputSignal(lvl, BEAT) : -1);
                }
                case "g4fly" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: sky lanterns flying at {}: {}", spot,
                        lvl.getEntities(ModEntities.SKY_LANTERN.get(), e -> true).size());
                default -> {}
            }
        });
    }
}
