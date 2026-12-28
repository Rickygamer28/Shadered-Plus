package com.example.skyblocks.client;

import com.example.skyblocks.ParticleAcceleratorBlockEntity;
import com.example.skyblocks.PowerCoreBlockEntity;
import com.example.skyblocks.QuarryBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.TimeCrystalBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * The render test's machines and energy upgrades (RenderTest): the ferrofluid's four shapes, a particle accelerator's
 * beams in what it smashes and one held by redstone, the infusion altar's glow flaring, time crystals switched by
 * redstone and read by a comparator, a quarry held by redstone and a humming power core.
 */
final class GroupElevenTest {
    private GroupElevenTest() {}

    static final BlockPos ACCEL = new BlockPos(2830, -60, 6), ACCEL_HELD = new BlockPos(2830, -60, 16), ALTAR = new BlockPos(2846, -60, 6),
            CRYSTAL_ON = new BlockPos(2860, -60, 6), CRYSTAL_LATE = new BlockPos(2870, -60, 6), QUARRY = new BlockPos(2890, -60, 6),
            CORE = new BlockPos(2900, -60, 6);
    private static final String[] MODES = {"g11ferro", "g11accel", "g11altar", "g11time", "g11quarry"};
    private static String mode = "", lastWhere = "";

    /** A small accelerator ring round {@code c} (7 across), with what to give it. */
    private static String[] ring(BlockPos c, String nbt) {
        int[][] at = {{-3, -1}, {-3, 0}, {-3, 1}, {-2, -2}, {-2, 2}, {-1, -3}, {-1, 3}, {0, -3}, {0, 3}, {1, -3}, {1, 3}, {2, -2}, {2, 2}, {3, -1}, {3, 0}, {3, 1}};
        String[] out = new String[at.length + 1];
        for (int i = 0; i < at.length; i++) {
            out[i] = "setblock " + (c.getX() + at[i][0]) + " " + c.getY() + " " + (c.getZ() + at[i][1]) + " skyblocks:accelerator_frame";
        }
        out[at.length] = "setblock " + c.getX() + " " + c.getY() + " " + c.getZ() + " skyblocks:particle_accelerator" + nbt;
        return out;
    }

    static final String[] SCENE;

    static {
        java.util.List<String> s = new java.util.ArrayList<>(java.util.List.of(
                "forceload add 2804 -10 2910 24",
                "fill 2804 -61 -10 2910 -61 24 minecraft:smooth_stone", "fill 2804 -60 -10 2910 -45 24 minecraft:air",
                // four ferrofluid dishes, one of each shape, each on a redstone block
                "fill 2808 -61 6 2814 -61 6 minecraft:redstone_block",
                "setblock 2808 -60 6 skyblocks:ferrofluid[pattern=0]", "setblock 2810 -60 6 skyblocks:ferrofluid[pattern=1]",
                "setblock 2812 -60 6 skyblocks:ferrofluid[pattern=2]", "setblock 2814 -60 6 skyblocks:ferrofluid[pattern=3]",
                // an infusion altar with a sword on it
                "setblock 2846 -60 6 skyblocks:infusion_altar{item:{id:\"minecraft:diamond_sword\",count:1}}",
                // time crystals: one on a redstone block from the start, one switched off - its redstone comes later
                "setblock 2860 -60 6 skyblocks:time_crystal{speed:2,radius:0,off:1b}", "setblock 2860 -61 6 minecraft:redstone_block",
                "setblock 2870 -60 6 skyblocks:time_crystal{speed:3,radius:0,off:1b}",
                // a quarry set to be held by redstone, on a redstone block, running; a humming power core
                "setblock 2890 -60 6 skyblocks:quarry{running:1b,redstone:1,area:[I;4,4,2]}", "setblock 2890 -61 6 minecraft:redstone_block",
                "setblock 2900 -60 6 skyblocks:power_core{energy:800000000L,skin:2,hum:1b}"));
        s.addAll(java.util.List.of(ring(ACCEL, "{energy:4000000,speed:0.85f,items:{Size:10,Items:[{Slot:0,id:\"minecraft:amethyst_shard\",count:64}]}}")));
        s.addAll(java.util.List.of(ring(ACCEL_HELD, "{energy:4000000,speed:0.85f,items:{Size:10,Items:[{Slot:0,id:\"minecraft:blaze_rod\",count:64}]}}")));
        s.add("setblock 2830 -61 16 minecraft:redstone_block");
        SCENE = s.toArray(new String[0]);
    }

    static String setup(Minecraft mc, String where) {
        String[] w = where.split(" ");
        if (where.equals(lastWhere) && java.util.Arrays.asList(MODES).contains(w[0])) {
            return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
        }
        lastWhere = where;
        mode = "";
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null && mode.equals("g11accel")) {
            // (both accelerators afresh: running a long while since the scene was built, the first would have smashed all it had)
            String[] all = SCENE;
            server.execute(() -> {
                for (String c : all) {
                    if (c.contains("particle_accelerator")) {
                        String[] p = c.split(" ");
                        run(server, "setblock " + p[1] + " " + p[2] + " " + p[3] + " minecraft:air");
                        run(server, c);
                    }
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    private static void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput().withPermission(4), command);
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (mode.isEmpty() || server == null) {
            return;
        }
        String m = mode;
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            switch (m) {
                case "g11accel" -> {
                    if (ticks == 99) {
                        int a = lvl.getBlockEntity(ACCEL) instanceof ParticleAcceleratorBlockEntity e ? e.signal() : -1;
                        int h = lvl.getBlockEntity(ACCEL_HELD) instanceof ParticleAcceleratorBlockEntity e ? e.signal() : -1;
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: accelerators at {}: running reads {} (comparator {}), held reads {}", spot, a,
                                lvl.getBlockState(ACCEL).getAnalogOutputSignal(lvl, ACCEL), h);
                    }
                }
                case "g11altar" -> {
                    if (ticks == 92) {
                        lvl.blockEvent(ALTAR, lvl.getBlockState(ALTAR).getBlock(), 1, 0); // (as when it's infused: its flare)
                    }
                }
                case "g11time" -> {
                    if (ticks == 50) {
                        run(server, "setblock 2870 -61 6 minecraft:redstone_block");
                    } else if (ticks == 99) {
                        TimeCrystalBlockEntity a = lvl.getBlockEntity(CRYSTAL_ON) instanceof TimeCrystalBlockEntity e ? e : null;
                        TimeCrystalBlockEntity b = lvl.getBlockEntity(CRYSTAL_LATE) instanceof TimeCrystalBlockEntity e ? e : null;
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: time crystals at {}: on {} {}, comparators {} {}", spot, a != null && a.on(), b != null && b.on(),
                                lvl.getBlockState(CRYSTAL_ON).getAnalogOutputSignal(lvl, CRYSTAL_ON), lvl.getBlockState(CRYSTAL_LATE).getAnalogOutputSignal(lvl, CRYSTAL_LATE));
                        run(server, "setblock 2870 -61 6 minecraft:smooth_stone");
                    }
                }
                case "g11quarry" -> {
                    if (ticks == 99) {
                        QuarryBlockEntity q = lvl.getBlockEntity(QUARRY) instanceof QuarryBlockEntity e ? e : null;
                        PowerCoreBlockEntity c = lvl.getBlockEntity(CORE) instanceof PowerCoreBlockEntity e ? e : null;
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: quarry at {}: status {} (held {}), dug {}; core hum {}", spot, q == null ? -1 : q.status(),
                                QuarryBlockEntity.HELD, q == null ? -1 : q.mined(), c != null && c.hum());
                    }
                }
                default -> {}
            }
        });
    }
}
