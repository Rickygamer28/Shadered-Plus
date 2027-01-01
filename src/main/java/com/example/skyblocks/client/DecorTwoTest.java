package com.example.skyblocks.client;

import com.example.skyblocks.FogMachineBlockEntity;
import com.example.skyblocks.GlowColourBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * The render test's second round of decorative lights (RenderTest): geode lamps (moonstone and amethyst) throwing
 * drifting spots round a dark room - twice, a moment apart, the spots moved on - and moonstone up close; a fog machine
 * on a timer and its screen; two-colour lava lamps, small and big; the view through a kaleidoscope; and an infinity cube
 * without music and on a beat.
 */
final class DecorTwoTest {
    private DecorTwoTest() {}

    private static final String[] MODES = {"l2geode", "l2moon", "l2fog", "l2fogui", "l2lava", "l2kal", "l2cube", "l2beat"};
    private static String mode = "";
    private static final BlockPos FOG = new BlockPos(4140, -60, 2), SMALL = new BlockPos(4150, -60, 4), SMALL2 = new BlockPos(4152, -60, 4),
            BIG = new BlockPos(4154, -60, 4);

    static final String[] SCENE = {
            "forceload add 4118 -12 4176 24",
            "fill 4118 -61 -12 4176 -61 24 minecraft:smooth_stone", "fill 4118 -60 -12 4176 -40 24 minecraft:air",
            // a dark room, two geode lamps in it: moonstone, amethyst
            "fill 4121 -61 -1 4131 -55 9 minecraft:deepslate_bricks", "fill 4122 -60 0 4130 -56 8 minecraft:air",
            "setblock 4124 -60 5 skyblocks:geode_lamp[crystal=5]", "setblock 4128 -60 5 skyblocks:geode_lamp[crystal=0]",
            // a fog machine on a timer
            "setblock 4140 -60 2 skyblocks:fog_machine[facing=south]",
            // lava lamps: two small, one big - two-colour wax
            "setblock 4150 -60 4 skyblocks:lava_lamp", "setblock 4152 -60 4 skyblocks:lava_lamp",
            "setblock 4154 -60 4 skyblocks:big_lava_lamp[half=lower]", "setblock 4154 -59 4 skyblocks:big_lava_lamp[half=upper]",
            // bright things to look at through the kaleidoscope
            "fill 4146 -60 14 4158 -56 14 minecraft:white_concrete", "fill 4147 -59 14 4149 -57 14 minecraft:red_concrete",
            "fill 4150 -60 14 4152 -58 14 minecraft:yellow_concrete", "fill 4153 -59 14 4155 -56 14 minecraft:blue_concrete",
            "setblock 4151 -57 13 minecraft:sea_lantern", "fill 4156 -60 13 4157 -59 13 minecraft:lime_concrete",
            "setblock 4148 -60 11 minecraft:orange_concrete", "setblock 4155 -60 11 minecraft:magenta_concrete",
            // an infinity cube, two blocks each way
            "fill 4166 -60 4 4167 -59 5 skyblocks:infinity_cube",
    };

    static String setup(Minecraft mc, String where) {
        mode = "";
        KaleidoscopeView.testLooking = false;
        InfinityCubeRenderer.testBeat = -1.0F;
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        KaleidoscopeView.testLooking = mode.equals("l2kal");
        InfinityCubeRenderer.testBeat = mode.equals("l2cube") ? 0.0F : mode.equals("l2beat") ? 1.0F : -1.0F;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            String m = mode;
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                if (m.startsWith("l2fog") && lvl.getBlockEntity(FOG) instanceof FogMachineBlockEntity f) {
                    f.setTimer(3);
                }
                if (m.equals("l2lava") || m.equals("l2kal")) {
                    int[][] lamps = {{0xF9801D, 3}, {0xC74EBD, 4}, {0x169C9C, 1}}; // (orange + light blue, magenta + yellow, cyan + orange)
                    BlockPos[] at = {SMALL, SMALL2, BIG};
                    for (int i = 0; i < 3; i++) {
                        if (lvl.getBlockEntity(at[i]) instanceof GlowColourBlockEntity lamp) {
                            lamp.setColour(lamps[i][0]);
                            lamp.setSecond(lamps[i][1]);
                        }
                    }
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        if (mode.equals("l2geode") && ticks == 99 && mc.level != null) {
            com.example.skyblocks.SkyBlocksMod.LOGGER.info("Shadered+ render test: geode lamps at {}: {} / {}", spot,
                    GeodeLampRenderer.describe(mc.level.getBlockEntity(new BlockPos(4124, -60, 5))),
                    GeodeLampRenderer.describe(mc.level.getBlockEntity(new BlockPos(4128, -60, 5))));
        }
        if (mode.equals("l2fogui") && ticks == 90 && mc.level != null && mc.level.getBlockEntity(FOG) instanceof FogMachineBlockEntity f) {
            mc.setScreen(new FogMachineScreen(FOG, f.front(), f.back(), f.left(), f.right(), f.height(), f.showArea(), f.bursts(), f.timer()));
        }
    }
}
