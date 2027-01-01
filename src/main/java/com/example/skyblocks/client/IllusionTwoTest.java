package com.example.skyblocks.client;

import com.example.skyblocks.HourglassBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SkyHolderBlockEntity;
import com.example.skyblocks.SkyTrailEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * The render test's second round of illusions and time (RenderTest): hourglasses of coloured sands, ember and fortune
 * chalk circles, moonlit flowers round a moon jar, sky wand lines of each brush and a straight one, a torch falling
 * down a bottomless pit lighting its walls, a phase wall glitching open in a ripple, sky rifts of each size (one fixed),
 * and sky beacons' beams - straight, spiral, searchlight - one flaring at a redstone pulse.
 */
final class IllusionTwoTest {
    private IllusionTwoTest() {}

    private static final String[] MODES = {"il2glass", "il2runes", "il2moon", "il2wand", "il2pit", "il2phase", "il2rift", "il2beam"};
    private static String mode = "";
    private static final int[] SANDS = {-1, 0xEDD9A0, 0xC8652A, 0x80C71F, 0xE01810};

    static final String[] SCENE = {
            "forceload add 3958 -12 4062 24",
            "fill 3958 -61 -12 4062 -61 24 minecraft:smooth_stone", "fill 3958 -60 -12 4062 -40 24 minecraft:air",
            // hourglasses: gold, sand, red sand, lime concrete powder, redstone
            "setblock 3964 -60 4 skyblocks:hourglass", "setblock 3966 -60 4 skyblocks:hourglass", "setblock 3968 -60 4 skyblocks:hourglass",
            "setblock 3970 -60 4 skyblocks:hourglass", "setblock 3972 -60 4 skyblocks:hourglass",
            // two chalk circles (5 x 5 rings): ember, fortune
            "fill 3978 -60 2 3982 -60 6 skyblocks:chalk_mark", "fill 3979 -60 3 3981 -60 5 minecraft:air", "setblock 3980 -60 4 skyblocks:chalk_rune[rune=9]",
            "fill 3986 -60 2 3990 -60 6 skyblocks:chalk_mark", "fill 3987 -60 3 3989 -60 5 minecraft:air", "setblock 3988 -60 4 skyblocks:chalk_rune[rune=10]",
            // a moon jar among flowers
            "fill 3995 -61 1 4001 -61 7 minecraft:grass_block", "setblock 3998 -60 4 skyblocks:moon_jar[moon=true]",
            "setblock 3996 -60 3 minecraft:poppy", "setblock 3997 -60 5 minecraft:cornflower", "setblock 3999 -60 3 minecraft:dandelion",
            "setblock 4000 -60 5 minecraft:allium", "setblock 3996 -60 5 minecraft:oxeye_daisy", "setblock 4000 -60 3 minecraft:pink_tulip",
            "setblock 3998 -60 2 minecraft:azure_bluet", "setblock 3998 -60 6 minecraft:lily_of_the_valley",
            // a void-bin bottomless pit in a stone floor
            "fill 4018 -61 1 4024 -61 7 minecraft:stone", "fill 4020 -61 3 4022 -61 5 skyblocks:bottomless_pit[bin=true]",
            // a glitching phase wall, something bright behind it
            "fill 4028 -60 6 4030 -58 6 skyblocks:phase_block{look:{Name:\"minecraft:stone_bricks\"},mode:7}",
            "fill 4027 -60 9 4031 -57 9 minecraft:sea_lantern",
            // sky rifts: small, medium, large, and one fixed facing
            "setblock 4036 -60 4 skyblocks:sky_rift", "setblock 4038 -60 4 skyblocks:sky_rift", "setblock 4041 -60 4 skyblocks:sky_rift",
            "setblock 4044 -60 4 skyblocks:sky_rift",
            // sky beacons: straight, spiral, searchlight
            "setblock 4050 -60 4 skyblocks:sky_beacon", "setblock 4054 -60 4 skyblocks:sky_beacon", "setblock 4058 -60 4 skyblocks:sky_beacon",
    };

    static String setup(Minecraft mc, String where) {
        mode = "";
        PitSinks.testHold = false;
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        PitSinks.testHold = mode.equals("il2pit");
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            String m = mode;
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                switch (m) {
                    case "il2glass" -> {
                        for (int i = 0; i < SANDS.length; i++) {
                            if (lvl.getBlockEntity(new BlockPos(3964 + 2 * i, -60, 4)) instanceof HourglassBlockEntity h) {
                                h.setSand(SANDS[i]);
                                h.turn();
                            }
                        }
                    }
                    case "il2wand" -> {
                        lvl.getEntitiesOfClass(SkyTrailEntity.class, new net.minecraft.world.phys.AABB(4004, -62, 0, 4018, -54, 10)).forEach(e -> e.discard());
                        float[] widths = {0.5F, 1.0F, 2.0F, 3.5F};
                        for (int k = 0; k < widths.length; k++) { // (a wavy line of each brush)
                            double x0 = 4006.5 + k * 2.2;
                            SkyTrailEntity line = SkyTrailEntity.start(lvl, new Vec3(x0, -59.6, 5), "SPACE", "NORMAL", true, null).width(widths[k]);
                            for (int i = 1; i <= 24; i++) {
                                line.add(new Vec3(x0 + 0.3 * Math.sin(i * 0.4), -59.6 + i * 0.06, 5));
                            }
                            line.finish();
                            lvl.addFreshEntity(line);
                        }
                        // and a straight one, across above them
                        SkyTrailEntity straight = SkyTrailEntity.start(lvl, new Vec3(4006, -57.6, 5), "SPACE", "NORMAL", true, null);
                        straight.straight(1, new Vec3(4014.5, -57.9, 5), 0.16);
                        straight.finish();
                        lvl.addFreshEntity(straight);
                    }
                    case "il2pit" -> RenderTest.run(server, "kill @e[type=item,x=4018,y=-62,z=1,dx=7,dy=4,dz=7]");
                    case "il2phase" -> RenderTest.run(server, "setblock 4028 -60 7 minecraft:air");
                    case "il2rift" -> {
                        int[] xs = {4036, 4038, 4041, 4044};
                        for (int i = 0; i < xs.length; i++) {
                            if (lvl.getBlockEntity(new BlockPos(xs[i], -60, 4)) instanceof SkyHolderBlockEntity h) {
                                h.size = i < 3 ? i : 1;
                                h.fixedYaw = i == 3 ? 60.0F : Float.NaN;
                                h.changed();
                            }
                        }
                    }
                    case "il2beam" -> {
                        RenderTest.run(server, "setblock 4050 -61 5 minecraft:smooth_stone");
                        for (int i = 0; i < 3; i++) {
                            if (lvl.getBlockEntity(new BlockPos(4050 + 4 * i, -60, 4)) instanceof SkyHolderBlockEntity h) {
                                h.beam = i;
                                h.changed();
                            }
                        }
                    }
                    default -> {}
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        if (mode.isEmpty()) return;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) return;
        switch (mode) {
            case "il2pit" -> {
                if (ticks == 66) RenderTest.run(server, "summon minecraft:item 4021.5 -59.9 4.5 {Item:{id:\"minecraft:torch\",count:1}}");
                if (ticks == 99 && mc.level != null) {
                    float[] l = new float[8];
                    PitSinks.lights(mc.level.getGameTime(), mc.gameRenderer.getMainCamera().getPosition(), l);
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: pit lights at {}: {}", spot, java.util.Arrays.toString(l));
                }
            }
            case "il2phase" -> {
                if (ticks == 90) RenderTest.run(server, "setblock 4028 -60 7 minecraft:redstone_block"); // (set off at its corner: the ripple from there)
            }
            case "il2beam" -> {
                if (ticks == 92) RenderTest.run(server, "setblock 4050 -61 5 minecraft:redstone_block"); // (a pulse: the straight one flares)
            }
            case "il2runes" -> {
                if (ticks == 99) {
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: runes at {}: lit {} {}", spot,
                            mc.level.getBlockState(new BlockPos(3980, -60, 4)), mc.level.getBlockState(new BlockPos(3988, -60, 4)));
                }
            }
            default -> {}
        }
    }
}
