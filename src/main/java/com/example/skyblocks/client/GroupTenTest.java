package com.example.skyblocks.client;

import com.example.skyblocks.LightBridgeEmitterBlockEntity;
import com.example.skyblocks.PhaseBlock;
import com.example.skyblocks.PhaseBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/**
 * The render test's movement and travel upgrades (RenderTest): a light bridge sweeping out as its redstone goes, a
 * teleport pad sending a pig on a pulse, a phase wall opening as the player comes near, echo fields' colours, trail
 * lengths and whose trails, and a bottomless pit's void bin and eyes.
 */
final class GroupTenTest {
    private GroupTenTest() {}

    static final BlockPos BRIDGE_A = new BlockPos(2708, -60, 6), BRIDGE_POWER = new BlockPos(2708, -60, 7), PAD_A = new BlockPos(2726, -60, 6),
            PAD_B = new BlockPos(2734, -60, 6), PAD_POWER = new BlockPos(2726, -60, 7), PHASE = new BlockPos(2743, -59, 6),
            PIT = new BlockPos(2797, -61, 5);
    private static final int[] ECHO_X = {2756, 2770, 2784};
    private static final String[] MODES = {"g10bridge", "g10pad", "g10phase", "g10echo1", "g10echo2", "g10echo3", "g10pit"};
    private static String mode = "", lastWhere = "";

    static final String[] SCENE = {
            "forceload add 2704 -10 2802 16",
            "fill 2704 -61 -10 2802 -61 16 minecraft:smooth_stone", "fill 2704 -60 -10 2802 -45 16 minecraft:air",
            // two light bridge emitters facing each other, one powered (no bridge yet)
            "setblock 2708 -60 6 skyblocks:light_bridge_emitter[facing=east]", "setblock 2720 -60 6 skyblocks:light_bridge_emitter[facing=west]",
            "setblock 2708 -60 7 minecraft:redstone_block",
            // (and its other looks, as they were: a wall, a tunnel, a wide walkway with rails)
            "setblock 2708 -60 11 skyblocks:light_bridge_emitter[facing=east]{mode:3}", "setblock 2720 -60 11 skyblocks:light_bridge_emitter[facing=west]{mode:3}",
            "setblock 2708 -60 15 skyblocks:light_bridge_emitter[facing=east]{mode:4,width:2}", "setblock 2720 -60 15 skyblocks:light_bridge_emitter[facing=west]{mode:4,width:2}",
            "setblock 2708 -60 20 skyblocks:light_bridge_emitter[facing=east]{width:3,rails:1b,pattern:2}", "setblock 2720 -60 20 skyblocks:light_bridge_emitter[facing=west]{width:3,rails:1b,pattern:2}",
            // two teleport pads of one colour, a pig on the first
            "setblock 2726 -60 6 skyblocks:teleport_pad", "setblock 2734 -60 6 skyblocks:teleport_pad",
            "summon minecraft:pig 2726.5 -59.8 6.5 {NoAI:1b,Tags:[\"g10pad\"],PersistenceRequired:1b}",
            // a phase wall (to be a sensor), something bright behind it
            "fill 2742 -60 6 2744 -58 6 skyblocks:phase_block{look:{Name:\"minecraft:stone_bricks\"},mode:0}",
            "fill 2741 -60 9 2745 -57 9 minecraft:lime_wool",
            // three echo fields - ghostly and long, red and short, players only - each with a pig to walk past it
            "setblock 2756 -60 6 skyblocks:echo_field[colour=1,length=2]", "setblock 2770 -60 6 skyblocks:echo_field[colour=16,length=0]",
            "setblock 2784 -60 6 skyblocks:echo_field[who=1]",
            "summon minecraft:pig 2752 -60 4 {NoAI:1b,Tags:[\"echo\",\"g10e1\"],PersistenceRequired:1b}",
            "summon minecraft:pig 2766 -60 4 {NoAI:1b,Tags:[\"echo\",\"g10e2\"],PersistenceRequired:1b}",
            "summon minecraft:pig 2780 -60 4 {NoAI:1b,Tags:[\"echo\",\"g10e3\"],PersistenceRequired:1b}",
            // a 3 x 3 bottomless pit, a void bin with eyes, in a stone floor
            "fill 2793 -61 1 2801 -61 9 minecraft:stone", "fill 2796 -61 4 2798 -61 6 skyblocks:bottomless_pit[bin=true,eyes=true]",
    };

    static String setup(Minecraft mc, String where) {
        String[] w = where.split(" ");
        if (where.equals(lastWhere) && java.util.Arrays.asList(MODES).contains(w[0])) {
            return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
        }
        lastWhere = where;
        mode = "";
        BottomlessPitRenderer.testEyes = false;
        PitSinks.testHold = false;
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        BottomlessPitRenderer.testEyes = mode.equals("g10pit");
        PitSinks.testHold = mode.equals("g10pit");
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            String m = mode;
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                switch (m) {
                    case "g10phase" -> {
                        if (lvl.getBlockEntity(PHASE) instanceof PhaseBlockEntity be) {
                            for (int x = -1; x <= 1; x++) {
                                for (int y = -1; y <= 1; y++) {
                                    if (lvl.getBlockEntity(PHASE.offset(x, y, 0)) instanceof PhaseBlockEntity p) {
                                        p.set(be.disguise(), be.mode(), true);
                                    }
                                }
                            }
                        }
                    }
                    case "g10echo1", "g10echo2", "g10echo3" -> {
                        int k = m.charAt(m.length() - 1) - '1';
                        run(server, "tp @e[tag=g10e" + (k + 1) + "] " + (ECHO_X[k] - 4) + " -60 4");
                    }
                    case "g10pit" -> run(server, "kill @e[type=item,x=2793,y=-62,z=1,dx=9,dy=4,dz=9]");
                    default -> {}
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
                case "g10bridge" -> {
                    if (ticks == 90) {
                        run(server, "setblock 2708 -60 7 minecraft:air"); // (power gone: it sweeps out)
                    } else if (ticks == 99) {
                        LightBridgeEmitterBlockEntity a = lvl.getBlockEntity(BRIDGE_A) instanceof LightBridgeEmitterBlockEntity e ? e : null;
                        LightBridgeEmitterBlockEntity b = lvl.getBlockEntity(BRIDGE_A.east(12)) instanceof LightBridgeEmitterBlockEntity e ? e : null;
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: light bridge at {}: built {} {}", spot, a != null && a.path() != null, b != null && b.path() != null);
                    }
                }
                case "g10pad" -> {
                    if (ticks == 60) {
                        run(server, "setblock 2726 -60 7 minecraft:redstone_block"); // (a pulse: the pig's sent)
                    } else if (ticks == 99) {
                        Entity pig = lvl.getEntities((Entity) null, new AABB(2700, -64, -10, 2805, -40, 16), e -> e.getTags().contains("g10pad")).stream().findFirst().orElse(null);
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: teleport pad at {}: pig at {}", spot, pig == null ? "-" : pig.blockPosition());
                        run(server, "setblock 2726 -60 7 minecraft:air");
                    }
                }
                case "g10phase" -> {
                    if (ticks == 99) {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: phase sensor at {}: open {}", spot, lvl.getBlockState(PHASE).getValue(PhaseBlock.OPEN));
                    }
                }
                case "g10echo1", "g10echo2", "g10echo3" -> {
                    if (ticks == 97) {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: echo fields at {}: {}", spot, EchoField.debug());
                    }
                }
                case "g10pit" -> {
                    if (ticks == 4) { // (one dropped on it at once: sunk long before the picture)
                        run(server, "summon minecraft:item 2798.2 -59.9 4.5 {Item:{id:\"minecraft:diamond\",count:1}}");
                    } else if (ticks == 66) { // (and one caught going)
                        run(server, "summon minecraft:item 2796.8 -59.9 4.5 {Item:{id:\"minecraft:pumpkin\",count:1}}");
                    } else if (ticks == 99) {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: void bin at {}: items left {}", spot,
                                lvl.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(2793, -62, 1, 2802, -55, 10)).size());
                    }
                }
                default -> {}
            }
        });
    }
}
