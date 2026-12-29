package com.example.skyblocks.client;

import com.example.skyblocks.ModEntities;
import com.example.skyblocks.PlasmaBallBlock;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SkyLanternEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;

/**
 * The render test's second round of lights and party upgrades (RenderTest): glitter lamps, lamps' and plasma balls'
 * coloured glow, a plasma ball touched, a sky lantern's wish told, and footsteps on a dance floor.
 */
final class LightsTwoTest {
    private LightsTwoTest() {}

    static final BlockPos PLASMA = new BlockPos(3136, -60, 2);
    private static final String[] MODES = {"l2touch", "l2wish", "l2steps"};
    private static String mode = "", was = "";

    static final String[] SCENE = {
            "forceload add 3122 -10 3150 20",
            "fill 3122 -61 -10 3150 -61 20 minecraft:smooth_stone", "fill 3122 -60 -10 3150 -45 20 minecraft:air",
            // glitter lamps (a pink small one, a big blue one) and a wax one
            "setblock 3126 -60 2 skyblocks:lava_lamp{colour:15961002,glitter:1b}",
            "setblock 3128 -60 2 skyblocks:big_lava_lamp[half=lower]{colour:3847130,glitter:1b}", "setblock 3128 -59 2 skyblocks:big_lava_lamp[half=upper]",
            "setblock 3130 -60 2 skyblocks:lava_lamp{colour:16351261}",
            // a plasma ball to touch, a lamp by it to light
            "setblock 3136 -60 2 skyblocks:plasma_ball", "setblock 3137 -60 2 minecraft:redstone_lamp",
            // a dance floor
            "fill 3141 -61 0 3145 -61 4 skyblocks:dance_floor",
    };

    static String setup(Minecraft mc, String where) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null && was.equals("l2steps")) {
            server.execute(() -> RenderTest.run(server, "kill @e[type=minecraft:armor_stand,tag=dancer]"));
        }
        mode = "";
        String[] w = where.split(" ");
        if (java.util.Arrays.asList(MODES).contains(w[0])) {
            mode = w[0];
            where = String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
        }
        was = mode;
        return where;
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (mode.isEmpty() || server == null) {
            return;
        }
        String m = mode;
        server.execute(() -> {
            var lvl = server.overworld();
            var players = server.getPlayerList().getPlayers();
            switch (m) {
                case "l2touch" -> {
                    if (ticks == 99) {
                        var s = lvl.getBlockState(PLASMA);
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: plasma ball touched at {}: {} signal {}", spot, s.getValue(PlasmaBallBlock.TOUCHED),
                                lvl.getBestNeighborSignal(PLASMA.east()));
                    }
                }
                case "l2wish" -> {
                    if (ticks == 30 && !players.isEmpty()) { // (a lantern let go a while back, about to go out, carrying a wish)
                        SkyLanternEntity lantern = new SkyLanternEntity(ModEntities.SKY_LANTERN.get(), lvl);
                        lantern.moveTo(3133.5, -50.0, 6.5, 0.0F, 0.0F);
                        lantern.wish("a test wish", players.get(0).getUUID());
                        lantern.tickCount = SkyLanternEntity.LIFE - 10;
                        lvl.addFreshEntity(lantern);
                    }
                }
                case "l2steps" -> {
                    if (ticks == 20) {
                        RenderTest.run(server, "summon minecraft:armor_stand 3141.25 -60 0.75 {Tags:[\"dancer\"],Small:1b}");
                    }
                    if (ticks == 99) {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: dance floor steps at {}: {} so far", spot, DanceSteps.total);
                    }
                    if (ticks > 20 && ticks % 9 == 0) { // (stepping from tile to tile across the floor)
                        int k = (ticks - 20) / 9;
                        double x = 3141.25 + (k % 8) * 0.5, z = 0.75 + (k / 8) * 1.0;
                        RenderTest.run(server, String.format(java.util.Locale.ROOT, "tp @e[type=minecraft:armor_stand,tag=dancer] %.2f -60 %.2f", x, z));
                    }
                }
                default -> {}
            }
        });
    }
}
