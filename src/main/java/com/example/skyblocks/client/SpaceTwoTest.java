package com.example.skyblocks.client;

import com.example.skyblocks.MoonJarBlock;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SunJarBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/**
 * The render test's second round of space upgrades (RenderTest): a sun jar eclipsed by a moon jar beside it (and one
 * on its own), and a blood moon in a jar.
 */
final class SpaceTwoTest {
    private SpaceTwoTest() {}

    static final BlockPos ECLIPSED = new BlockPos(3098, -60, 2), ALONE = new BlockPos(3102, -60, 2);
    private static final String[] MODES = {"s2eclipse", "s2blood"};
    private static String mode = "";

    static final String[] SCENE = {
            "forceload add 3094 -10 3120 20",
            "fill 3094 -61 -10 3120 -61 20 minecraft:smooth_stone", "fill 3094 -60 -10 3120 -45 20 minecraft:air",
            "setblock 3098 -60 2 skyblocks:sun_jar[sun=true]", "setblock 3099 -60 2 skyblocks:moon_jar[moon=true]",
            "setblock 3102 -60 2 skyblocks:sun_jar[sun=true]",
            "setblock 3108 -60 2 skyblocks:moon_jar[moon=true]",
    };

    static String setup(Minecraft mc, String where) {
        MoonJarBlock.testBlood = false;
        mode = "";
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        MoonJarBlock.testBlood = mode.equals("s2blood");
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        if (mode.equals("s2eclipse") && ticks == 99 && mc.level != null) {
            var s = mc.level.getBlockState(ECLIPSED);
            SkyBlocksMod.LOGGER.info("Shadered+ render test: eclipse at {}: eclipsed {} light {}, alone eclipsed {} light {}", spot,
                    s.hasProperty(SunJarBlock.ECLIPSE) && s.getValue(SunJarBlock.ECLIPSE), s.getLightEmission(),
                    mc.level.getBlockState(ALONE).getValue(SunJarBlock.ECLIPSE), mc.level.getBlockState(ALONE).getLightEmission());
        }
        if (mode.equals("s2blood") && ticks == 99 && mc.level != null) {
            SkyBlocksMod.LOGGER.info("Shadered+ render test: blood moon at {}: {}", spot, MoonJarBlock.bloodMoon(mc.level));
        }
    }
}
