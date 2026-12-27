package com.example.skyblocks.client;

import com.example.skyblocks.AuroraCurtainBlock;
import com.example.skyblocks.CloudBlock;
import com.example.skyblocks.ModBlocks;
import com.example.skyblocks.RainGlassBlock;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SkyClockBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The render test's weather and sky upgrades (RenderTest): a downpour's puddles, the snow cloud's ice and powder snow,
 * the rain glass's wetness, the sky clock's alarm and hour, the aurora curtain with music and by day.
 */
final class GroupTwoTest {
    private GroupTwoTest() {}

    static final BlockPos RAIN = new BlockPos(1515, -55, 5), SNOW_A = new BlockPos(1520, -55, 4), SNOW_B = new BlockPos(1522, -55, 6);
    static final BlockPos GLASS = new BlockPos(2140, -60, 0), CLOCK = new BlockPos(478, -59, 0), CURTAIN = new BlockPos(1204, -57, 3);
    private static final String[] MODES = {"g2rain", "g2snow", "g2glass", "g2clock", "g2aurora", "g2auroraday", "g2puddle"};
    private static String mode = "";

    /** Scene steps: "#g2glass" - four rain glass blocks (a few drops, rain, streaming, following the weather); "#g2puddles" - a rain cloud over stone. */
    static boolean special(MinecraftServer server, ServerLevel lvl, String[] a) {
        if (a[0].equals("#g2puddles")) {
            for (int x = 2148; x <= 2154; x++) {
                for (int z = -2; z <= 4; z++) {
                    lvl.setBlock(new BlockPos(x, -61, z), Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                }
            }
            for (int x = 2150; x <= 2152; x++) {
                for (int z = 0; z <= 2; z++) {
                    lvl.setBlock(new BlockPos(x, -56, z), ModBlocks.RAIN_CLOUD.get().defaultBlockState().setValue(CloudBlock.STRENGTH, 2), 3);
                }
            }
            return true;
        }
        if (!a[0].equals("#g2glass")) {
            return false;
        }
        for (int i = 0; i < 4; i++) {
            BlockState s = ModBlocks.RAIN_GLASS.get().defaultBlockState().setValue(RainGlassBlock.DROPS, Math.min(i, 2)).setValue(RainGlassBlock.WEATHER, i == 3);
            lvl.setBlock(GLASS.east(i * 2), s, 3);
        }
        return true;
    }

    static String setup(Minecraft mc, String where) {
        if (!mode.isEmpty()) {
            Puddles.testFull = false;
            AuroraCurtainRenderer.testBeat = -1.0F;
        }
        mode = "";
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        if (mode.equals("g2rain") || mode.equals("g2puddle")) Puddles.testFull = true;
        if (mode.equals("g2aurora")) AuroraCurtainRenderer.testBeat = 1.0F;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            String m = mode;
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                switch (m) {
                    case "g2rain" -> {
                        BlockState s = lvl.getBlockState(RAIN);
                        if (s.getBlock() instanceof CloudBlock c) c.applySetting(lvl, RAIN, s, s.setValue(CloudBlock.STRENGTH, 2));
                    }
                    case "g2snow" -> {
                        lvl.setBlock(SNOW_A.atY(-60), Blocks.CAULDRON.defaultBlockState(), 3);
                        lvl.setBlock(SNOW_B.atY(-61), Blocks.WATER.defaultBlockState(), 3);
                        for (BlockPos p : new BlockPos[] {SNOW_A, SNOW_B}) {
                            BlockState s = lvl.getBlockState(p);
                            for (int i = 0; i < 3; i++) s.randomTick(lvl, p, lvl.random);
                        }
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: snow cloud: cauldron {}, water {}", lvl.getBlockState(SNOW_A.atY(-60)).getBlock(),
                                lvl.getBlockState(SNOW_B.atY(-61)).getBlock());
                    }
                    case "g2clock" -> {
                        BlockState s = lvl.getBlockState(CLOCK);
                        if (s.getBlock() instanceof SkyClockBlock) lvl.setBlock(CLOCK, s.setValue(SkyClockBlock.ALARM, 2), 3);
                        // (the day moving for a moment, up to its noon)
                        lvl.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(true, server);
                        lvl.setDayTime(5995);
                    }
                    case "g2auroraday" -> {
                        BlockState s = lvl.getBlockState(CURTAIN);
                        if (s.getBlock() instanceof AuroraCurtainBlock a) a.applySetting(lvl, CURTAIN, s, s.setValue(AuroraCurtainBlock.NIGHT, true));
                    }
                    case "g2aurora" -> {
                        BlockState s = lvl.getBlockState(CURTAIN);
                        if (s.getBlock() instanceof AuroraCurtainBlock a) a.applySetting(lvl, CURTAIN, s, s.setValue(AuroraCurtainBlock.NIGHT, false));
                    }
                    default -> {}
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (mode.equals("g2clock") && ticks == 22 && server != null) {
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                BlockState s = lvl.getBlockState(CLOCK);
                SkyBlocksMod.LOGGER.info("Shadered+ render test: sky clock at {}: ringing {} (day {}), hour signal {}", spot,
                        s.getOptionalValue(SkyClockBlock.RINGING).orElse(null), lvl.getDayTime() % 24000, s.getAnalogOutputSignal(lvl, CLOCK));
                lvl.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, server);
            });
        }
        if (mode.isEmpty() || ticks != 99 || server == null) {
            return;
        }
        String m = mode;
        server.execute(() -> {
            ServerLevel lvl = server.overworld();

            if (m.equals("g2glass")) {
                SkyBlocksMod.LOGGER.info("Shadered+ render test: rain glass following the weather at {}: drops {}", spot,
                        lvl.getBlockState(GLASS.east(6)).getOptionalValue(RainGlassBlock.DROPS).orElse(null));
            }
        });
    }
}
