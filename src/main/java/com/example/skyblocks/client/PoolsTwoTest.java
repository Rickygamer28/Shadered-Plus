package com.example.skyblocks.client;

import com.example.skyblocks.FloatingToy;
import com.example.skyblocks.ModEntities;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SurfboardEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;

/**
 * The render test's second round of pools and parties (RenderTest): a music visualizer's fireworks to a beat at night;
 * rubber ducks and a surfboard (a villager standing on it) on still water, and riding a wave machine's waves (where they
 * go logged); and a vanilla aquarium as it is, fed, and tapped.
 */
final class PoolsTwoTest {
    private PoolsTwoTest() {}

    private static final String[] MODES = {"p2fire", "p2still", "p2wave", "p2tank", "p2feed", "p2tap"};
    private static String mode = "";
    private static final BlockPos TANK = new BlockPos(4391, -59, 4);

    static final String[] SCENE = {
            "forceload add 4328 -12 4400 24",
            "fill 4328 -61 -12 4400 -61 24 minecraft:smooth_stone", "fill 4328 -60 -12 4400 -40 24 minecraft:air",
            // a music visualizer 4 x 2, on fireworks, on a wall
            "fill 4332 -61 7 4339 -56 7 minecraft:polished_deepslate",
            "fill 4334 -60 6 4337 -59 6 skyblocks:music_visualizer[facing=north,mode=5]",
            // a wave pool (its machine in the wall, facing in) and a still one
            "fill 4348 -63 0 4362 -61 16 minecraft:smooth_quartz", "fill 4349 -62 1 4361 -61 15 minecraft:water",
            "setblock 4355 -61 0 skyblocks:wave_machine[facing=south]",
            "fill 4368 -63 0 4378 -61 10 minecraft:smooth_quartz", "fill 4369 -62 1 4377 -61 9 minecraft:water",
            // a vanilla aquarium, lit
            "fill 4388 -61 2 4395 -61 7 minecraft:spruce_planks",
            "fill 4390 -60 4 4393 -58 5 skyblocks:vanilla_aquarium", "setblock 4391 -54 4 minecraft:sea_lantern",
    };

    static String setup(Minecraft mc, String where) {
        mode = "";
        MusicReactor.testBeat = false;
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        MusicReactor.testBeat = mode.equals("p2fire");
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null && (mode.equals("p2still") || mode.equals("p2wave"))) {
            boolean wave = mode.equals("p2wave");
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                AABB area = wave ? new AABB(4346, -64, -2, 4364, -50, 18) : new AABB(4366, -64, -2, 4380, -50, 12);
                lvl.getEntitiesOfClass(Entity.class, area, e -> e instanceof FloatingToy || e.getType() == EntityType.VILLAGER).forEach(Entity::discard);
                double y = -61.2;
                if (wave) {
                    board(lvl, 4352.5, y, 4.5, 30.0F);
                    duck(lvl, 4357.5, y, 3.5, 20.0F);
                    duck(lvl, 4359.0, y, 6.0, -70.0F);
                    duck(lvl, 4350.5, y, 8.0, 150.0F);
                } else {
                    board(lvl, 4372.5, y, 5.0, 60.0F);
                    duck(lvl, 4375.5, y, 3.0, 200.0F);
                    duck(lvl, 4376.0, y, 7.0, 120.0F);
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    /** Fed as right-clicking it with food does: sent to the players near. */
    private static void feed(MinecraftServer server) {
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            for (int i = 0; i < 2; i++) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingChunk(lvl, new net.minecraft.world.level.ChunkPos(TANK),
                        new com.example.skyblocks.AquariumEventPayload(TANK.above(), 1, 30 + i * 40, 95, 50, 1234 + i));
            }
        });
    }

    private static void board(ServerLevel lvl, double x, double y, double z, float yaw) {
        SurfboardEntity board = ModEntities.SURFBOARD.get().create(lvl);
        if (board == null) return;
        board.moveTo(x, y, z, yaw, 0);
        lvl.addFreshEntity(board);
        var rider = EntityType.VILLAGER.create(lvl);
        if (rider == null) return;
        rider.moveTo(x, y + 0.3, z, yaw, 0);
        rider.setNoAi(true);
        lvl.addFreshEntity(rider);
        rider.startRiding(board, true);
    }

    private static void duck(ServerLevel lvl, double x, double y, double z, float yaw) {
        var duck = ModEntities.RUBBER_DUCK.get().create(lvl);
        if (duck == null) return;
        duck.moveTo(x, y, z, yaw, 0);
        lvl.addFreshEntity(duck);
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        if (mode.equals("p2feed") && ticks == 55 && mc.getSingleplayerServer() != null) feed(mc.getSingleplayerServer());
        if ((mode.equals("p2feed") || mode.equals("p2tap") || mode.equals("p2tank")) && (ticks == 50 || ticks == 80 || ticks == 99)) {
            SkyBlocksMod.LOGGER.info("Shadered+ render test: the vanilla tank (spot {}, tick {}): {} (drawn {}, over a pack {})", spot, ticks,
                    AquariumRenderer.testLife(TANK), VanillaAquariumRenderer.testDrawn, VanillaAquariumRenderer.testPack);
        }
        if (mode.equals("p2tap") && (ticks == 88 || ticks == 94) && mc.level != null) {
            AquariumRenderer.event(TANK, 0, 0.5F, 0.5F, 0.02F, 0); // (the glass tapped, at the front)
        }
        if ((mode.equals("p2wave") || mode.equals("p2still")) && (ticks == 30 || ticks == 60 || ticks == 99) && mc.getSingleplayerServer() != null) {
            ServerLevel lvl = mc.getSingleplayerServer().overworld();
            StringBuilder where = new StringBuilder();
            for (FloatingToy t : lvl.getEntitiesOfClass(FloatingToy.class, new AABB(4346, -64, -2, 4380, -50, 18))) {
                where.append(String.format(" %s@%.2f,%.3f,%.2f%s", t.getClass().getSimpleName(), t.getX(), t.getY(), t.getZ(),
                        t.onWave() ? "(wave)" : "") + (t.isVehicle() ? "[ridden]" : ""));
            }
            SkyBlocksMod.LOGGER.info("Shadered+ render test: floating toys (spot {}, tick {}):{}", spot, ticks, where);
        }
    }
}
