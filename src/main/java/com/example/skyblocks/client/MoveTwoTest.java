package com.example.skyblocks.client;

import com.example.skyblocks.LightBridgeEmitterBlockEntity;
import com.example.skyblocks.SimpleRenderedBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.TeleportPadBlockEntity;
import com.example.skyblocks.TeleportPads;
import com.example.skyblocks.UpdraftVentBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * The render test's second round of movement and travel (RenderTest): jump pads at each strength (and one off), one
 * throwing an armour stand; updraft vents blowing a stand and an item up, one under a ceiling, one off; a stairway of
 * light; phase walls caught shattering and melting; a teleport pad sending a pig to the Nether, and its menu.
 */
final class MoveTwoTest {
    private MoveTwoTest() {}

    private static final String[] MODES = {"mv2pads", "mv2launch", "mv2vent", "mv2stairs", "mv2phase", "mv2far", "mv2farmenu"};
    private static String mode = "";
    static final BlockPos PAD4 = new BlockPos(3468, -60, 6), STAND_PAD = new BlockPos(3474, -60, 6), STAIRS = new BlockPos(3498, -60, 6),
            FAR_PAD = new BlockPos(3532, -60, 6), NETHER_PAD = new BlockPos(0, 101, 0);
    private static final BlockPos[] VENTS = {new BlockPos(3480, -60, 6), new BlockPos(3484, -60, 6), new BlockPos(3488, -60, 6), new BlockPos(3492, -60, 6)};
    private static final AABB AREA = new AABB(3456, -64, -10, 3544, -30, 20);
    private static final StringBuilder heights = new StringBuilder();

    static final String[] SCENE = {
            "forceload add 3456 -10 3544 20",
            "fill 3456 -61 -10 3544 -61 20 minecraft:smooth_stone", "fill 3456 -60 -10 3544 -30 20 minecraft:air",
            // jump pads: the four strengths, one turned off by redstone; one more with an armour stand on it
            "setblock 3462 -60 6 skyblocks:jump_pad[strength=1]", "setblock 3464 -60 6 skyblocks:jump_pad[strength=2]",
            "setblock 3466 -60 6 skyblocks:jump_pad[strength=3]", "setblock 3468 -60 6 skyblocks:jump_pad[strength=4]",
            "setblock 3470 -60 6 skyblocks:jump_pad[strength=2]", "setblock 3470 -60 7 minecraft:redstone_block",
            "setblock 3474 -60 6 skyblocks:jump_pad[strength=3]",
            // updraft vents: 8 high, 16 high, off, and 16 under a glass ceiling 5 up
            "setblock 3480 -60 6 skyblocks:updraft_vent[height=1]", "setblock 3484 -60 6 skyblocks:updraft_vent[height=3]",
            "setblock 3488 -60 6 skyblocks:updraft_vent[height=3]", "setblock 3489 -60 6 minecraft:redstone_block",
            "setblock 3492 -60 6 skyblocks:updraft_vent[height=3]", "fill 3491 -55 5 3493 -55 7 minecraft:glass",
            // a stairway of light, up onto a pillar
            "setblock 3498 -60 6 skyblocks:light_bridge_emitter[facing=east]{mode:5}", "fill 3506 -61 6 3506 -57 6 minecraft:stone_bricks",
            "setblock 3506 -56 6 skyblocks:light_bridge_emitter[facing=west]{mode:5}",
            // two phase walls, shattering and melting (opened by redstone at tick 90), something bright behind each
            "fill 3514 -60 6 3516 -58 6 skyblocks:phase_block{look:{Name:\"minecraft:stone_bricks\"},mode:5}",
            "fill 3522 -60 6 3524 -58 6 skyblocks:phase_block{look:{Name:\"minecraft:oak_planks\"},mode:6}",
            "fill 3513 -60 9 3517 -57 9 minecraft:light_blue_wool", "fill 3521 -60 9 3525 -57 9 minecraft:orange_wool",
            // a teleport pad reaching the Nether (its partner made there in setup), set to go there, with a pig on it
            "setblock 3532 -60 6 skyblocks:teleport_pad[color=10]{name:\"Overworld gate\",far:1b,target:" + NETHER_PAD.asLong() + "L,target_dim:\"minecraft:the_nether\"}",
            "setblock 3536 -60 6 skyblocks:teleport_pad[color=10]{name:\"Garden\"}",
    };

    static String setup(Minecraft mc, String where) {
        if (mode.equals("mv2farmenu") && mc.screen instanceof TeleportPadScreen) {
            mc.setScreen(null);
        }
        if (!mode.isEmpty()) mc.options.hideGui = true;
        mode = "";
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        mc.options.hideGui = !mode.equals("mv2farmenu");
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            String m = mode;
            server.execute(() -> {
                switch (m) {
                    case "mv2pads" -> {
                        run(server, "kill @e[type=!player,x=3456,y=-64,z=-10,dx=88,dy=40,dz=30]");
                        run(server, "summon minecraft:armor_stand 3474.5 -59.7 6.5 {Tags:[\"mv2\"],ShowArms:1b}");
                        heights.setLength(0);
                    }
                    case "mv2vent" -> {
                        run(server, "kill @e[tag=mv2v]");
                        run(server, "summon minecraft:armor_stand 3480.5 -59 6.5 {Tags:[\"mv2v\",\"mv2vs\"]}");
                        run(server, "summon minecraft:item 3484.5 -59 6.5 {Tags:[\"mv2v\",\"mv2vi\"],Item:{id:\"minecraft:gold_block\",count:1},PickupDelay:32767,Age:-32768}");
                    }
                    case "mv2phase" -> { // (closed again, to be caught opening)
                        run(server, "setblock 3515 -60 7 minecraft:air");
                        run(server, "setblock 3523 -60 7 minecraft:air");
                    }
                    case "mv2far" -> {
                        ServerLevel nether = server.getLevel(Level.NETHER);
                        if (nether != null) {
                            nether.getChunk(0, 0); // (loaded now, for the commands)
                            nether.setChunkForced(0, 0, true);
                            run(server, "execute in minecraft:the_nether run fill -2 100 -2 2 104 2 minecraft:air");
                            run(server, "execute in minecraft:the_nether run fill -2 100 -2 2 100 2 minecraft:obsidian");
                            run(server, "execute in minecraft:the_nether run setblock 0 101 0 skyblocks:teleport_pad[color=10]{name:\"Nether gate\",far:1b}");
                        }
                        run(server, "kill @e[tag=mv2pig]");
                        run(server, "summon minecraft:pig 3532.5 -59.8 6.5 {NoAI:1b,Tags:[\"mv2pig\"],PersistenceRequired:1b}");
                    }
                    case "mv2farmenu" -> {
                        if (server.overworld().getBlockEntity(FAR_PAD) instanceof TeleportPadBlockEntity be && !server.getPlayerList().getPlayers().isEmpty()) {
                            be.openMenu(server.getPlayerList().getPlayers().get(0));
                        }
                    }
                    default -> {}
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    private static void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput().withPermission(4), command);
    }

    private static Entity tagged(ServerLevel lvl, String tag) {
        return lvl.getEntities((Entity) null, AREA, e -> e.getTags().contains(tag)).stream().findFirst().orElse(null);
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (mode.isEmpty() || server == null) {
            return;
        }
        String m = mode;
        if (m.equals("mv2pads") && ticks == 93 && mc.level != null && mc.level.getBlockEntity(PAD4) instanceof SimpleRenderedBlockEntity be) {
            be.clientB = mc.level.getGameTime() - 3; // (it's just thrown something up: its ring flares)
        }
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            switch (m) {
                case "mv2pads", "mv2launch" -> {
                    Entity stand = tagged(lvl, "mv2");
                    if (ticks % 10 == 0) heights.append(stand == null ? "-" : String.format("%.1f", stand.getY() + 60)).append(' ');
                    if (ticks == 99) SkyBlocksMod.LOGGER.info("Shadered+ render test: jump pad at {}: stand heights {}", spot, heights);
                }
                case "mv2vent" -> {
                    if (ticks == 99) {
                        Entity s = tagged(lvl, "mv2vs"), i = tagged(lvl, "mv2vi");
                        StringBuilder cols = new StringBuilder();
                        for (BlockPos v : VENTS) {
                            cols.append(lvl.getBlockEntity(v) instanceof UpdraftVentBlockEntity be ? be.column : -1).append(' ');
                        }
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: updraft vents at {}: stand {} item {} columns {}", spot,
                                s == null ? "-" : String.format("%.2f", s.getY() + 59), i == null ? "-" : String.format("%.2f", i.getY() + 59), cols);
                    }
                }
                case "mv2stairs" -> {
                    if (ticks == 99) {
                        var p = lvl.getBlockEntity(STAIRS) instanceof LightBridgeEmitterBlockEntity e ? e.path() : null;
                        if (p == null && lvl.getBlockEntity(STAIRS.offset(8, 4, 0)) instanceof LightBridgeEmitterBlockEntity e) p = e.path(); // (whichever end keeps it)
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: light stairs at {}: built {} walkable {}", spot, p != null, p != null && p.walkable);
                    }
                }
                case "mv2phase" -> {
                    if (ticks == 90) {
                        run(server, "setblock 3515 -60 7 minecraft:redstone_block");
                        run(server, "setblock 3523 -60 7 minecraft:redstone_block");
                    }
                }
                case "mv2far" -> {
                    if (ticks == 60) {
                        run(server, "setblock 3532 -60 7 minecraft:redstone_block"); // (a pulse: the pig's sent)
                    } else if (ticks == 99) {
                        String where = "-";
                        for (ServerLevel l : server.getAllLevels()) {
                            for (Entity e : l.getAllEntities()) {
                                if (e.getTags().contains("mv2pig")) where = l.dimension().location() + " " + e.blockPosition().toShortString();
                            }
                        }
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: far teleport at {}: pig in {}; pads elsewhere {}", spot, where,
                                TeleportPads.elsewhere(lvl, 10, null).size());
                        run(server, "setblock 3532 -60 7 minecraft:air");
                    }
                }
                default -> {}
            }
        });
    }
}
