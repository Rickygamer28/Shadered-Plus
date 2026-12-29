package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The render test's second round of weather and sky upgrades (RenderTest): dyed clouds, a snow cloud cooling lava, the
 * rain glass's patter, the sky clock's Nether and End faces, a rainbow aurora and a sky beacon tinted by stained glass.
 */
final class WeatherTwoTest {
    private WeatherTwoTest() {}

    private static final String[] MODES = {"w3lava", "w3patter", "w3nether", "w3end"};
    private static String mode = "";

    static final String[] SCENE = {
            "forceload add 3044 -10 3092 20",
            "fill 3044 -61 -10 3092 -61 20 minecraft:smooth_stone", "fill 3044 -60 -10 3092 -45 20 minecraft:air",
            // clouds dyed pink, lime and light blue, and a plain one
            "fill 3048 -56 2 3049 -56 3 skyblocks:cloud[colour=7]", "fill 3051 -56 2 3052 -56 3 skyblocks:cloud[colour=6]",
            "fill 3054 -56 2 3055 -56 3 skyblocks:cloud[colour=4]", "fill 3057 -56 2 3058 -56 3 skyblocks:cloud",
            // a snow cloud over a pool of lava
            "fill 3062 -61 1 3064 -61 3 minecraft:lava", "fill 3062 -57 1 3064 -57 3 skyblocks:snow_cloud",
            // a rainbow aurora
            "fill 3069 -56 3 3072 -56 3 skyblocks:aurora_curtain[axis=x,rainbow=true]",
            // a sky beacon, red glass over it and blue higher up
            "setblock 3080 -60 2 skyblocks:sky_beacon{sky:\"SPACE\"}", "setblock 3080 -57 2 minecraft:red_stained_glass",
            "setblock 3080 -53 2 minecraft:blue_stained_glass",
    };

    static String setup(Minecraft mc, String where) {
        SkyClockRenderer.testDim = -1;
        mode = "";
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        if (mode.equals("w3nether")) SkyClockRenderer.testDim = 1;
        if (mode.equals("w3end")) SkyClockRenderer.testDim = 2;
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (mode.isEmpty() || server == null) {
            return;
        }
        if (mode.equals("w3patter") && ticks == 99) {
            SkyBlocksMod.LOGGER.info("Shadered+ render test: rain glass patter at {}: {} playing", spot, RainGlassPatter.playing());
        }
        if (!mode.equals("w3lava") || ticks != 30 && ticks != 99) {
            return;
        }
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            int obsidian = 0;
            for (int x = 3062; x <= 3064; x++) {
                for (int z = 1; z <= 3; z++) {
                    BlockPos cloud = new BlockPos(x, -57, z);
                    BlockState s = lvl.getBlockState(cloud);
                    if (ticks == 30) { // (its snow falling, many times over: as if it had been there a while)
                        for (int i = 0; i < 40; i++) {
                            s.randomTick(lvl, cloud, lvl.random);
                        }
                    } else if (lvl.getBlockState(new BlockPos(x, -61, z)).is(Blocks.OBSIDIAN)) {
                        obsidian++;
                    }
                }
            }
            if (ticks == 99) {
                SkyBlocksMod.LOGGER.info("Shadered+ render test: snow cloud over lava at {}: {} of 9 obsidian", spot, obsidian);
            }
        });
    }
}
