package com.example.skyblocks.client;

import com.example.skyblocks.AirMattressEntity;
import com.example.skyblocks.FloatingToy;
import com.example.skyblocks.ModEntities;
import com.example.skyblocks.SkyBlocksMod;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/**
 * The render test's second round of splashing about (RenderTest): a water slide down into a pool (a bend, slopes,
 * straights), the camera's own player going down it (their way and pose logged); the pool at night with its lights in
 * it, one changing colour; the player lying on an air mattress on a wave pool (logged); and a dyed one on still water.
 */
final class SplashTwoTest {
    private SplashTwoTest() {}

    private static final String[] MODES = {"d2slide", "d2ride", "d2lights", "d2mat", "d2still"};
    private static String mode = "";
    private static boolean riding;

    static final String[] SCENE = {
            "forceload add 4472 -6 4496 20",
            "fill 4472 -61 -6 4496 -61 20 minecraft:smooth_stone", "fill 4472 -60 -6 4496 -40 20 minecraft:air",
            "fill 4474 -63 5 4488 -61 16 minecraft:smooth_quartz", "fill 4475 -62 6 4487 -61 15 minecraft:water",
            // the slide: along east at the top, round a bend to the south, down three slopes, on over the pool's edge
            "fill 4479 -60 0 4480 -57 0 minecraft:white_concrete", "fill 4480 -60 1 4480 -58 1 minecraft:white_concrete",
            "fill 4480 -60 2 4480 -59 2 minecraft:white_concrete", "setblock 4480 -60 3 minecraft:white_concrete",
            "setblock 4480 -60 4 minecraft:white_concrete", "setblock 4480 -60 5 minecraft:white_concrete",
            "setblock 4479 -56 0 skyblocks:water_slide[facing=east,kind=straight]", "setblock 4480 -56 0 skyblocks:water_slide[facing=east,kind=right]",
            "setblock 4480 -57 1 skyblocks:water_slide[facing=south,kind=slope]", "setblock 4480 -58 2 skyblocks:water_slide[facing=south,kind=slope]",
            "setblock 4480 -59 3 skyblocks:water_slide[facing=south,kind=slope]", "setblock 4480 -59 4 skyblocks:water_slide[facing=south,kind=straight]",
            "setblock 4480 -59 5 skyblocks:water_slide[facing=south,kind=straight]",
            // its lights, under water: on its walls, its floor, one at its end changing colour
            "setblock 4475 -62 10 skyblocks:pool_light[facing=east,waterlogged=true,color=magenta]",
            "setblock 4487 -62 10 skyblocks:pool_light[facing=west,waterlogged=true,color=cyan]",
            "setblock 4481 -62 15 skyblocks:pool_light[facing=north,waterlogged=true,cycle=true]",
            "setblock 4483 -62 8 skyblocks:pool_light[facing=up,waterlogged=true,color=yellow]",
    };

    static String setup(Minecraft mc, String where) {
        mode = "";
        String[] w = where.split(" ");
        MinecraftServer server = mc.getSingleplayerServer();
        if (riding && server != null) { // (off the mattress again, for the next spots)
            riding = false;
            server.execute(() -> server.getPlayerList().getPlayers().forEach(Entity::stopRiding));
        }
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        if (server != null && (mode.equals("d2mat") || mode.equals("d2still"))) {
            boolean ride = !mode.equals("d2still");
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                AABB area = ride ? new AABB(4346, -64, -2, 4364, -50, 18) : new AABB(4366, -64, -2, 4380, -50, 12);
                lvl.getEntitiesOfClass(Entity.class, area, e -> e instanceof FloatingToy || e.getType() == net.minecraft.world.entity.EntityType.ARMOR_STAND
                        || e.getType() == net.minecraft.world.entity.EntityType.VILLAGER).forEach(Entity::discard);
                AirMattressEntity m = ModEntities.AIR_MATTRESS.get().create(lvl);
                if (m == null) return;
                if (ride) {
                    m.moveTo(4355.5, -61.1, 9.5, 180, 0);
                } else {
                    m.moveTo(4373.5, -61.1, 5.5, 30, 0);
                    m.setColour(net.minecraft.world.item.DyeColor.PINK.getTextureDiffuseColor());
                }
                lvl.addFreshEntity(m);
                if (ride) riding = true; // (got on once the camera's been put in its place: see tick)
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        if (mode.isEmpty() || mc.player == null) return;
        if (ticks == 3 && (mode.equals("d2ride") || mode.equals("d2mat"))) {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        }
        if (ticks == 5 && mode.equals("d2mat") && mc.getSingleplayerServer() != null) {
            MinecraftServer server = mc.getSingleplayerServer();
            AABB area = new AABB(4346, -64, -2, 4364, -50, 18);
            server.execute(() -> {
                var ms = server.overworld().getEntitiesOfClass(AirMattressEntity.class, area);
                if (!ms.isEmpty() && !server.getPlayerList().getPlayers().isEmpty()) server.getPlayerList().getPlayers().get(0).startRiding(ms.get(0), true);
            });
        }
        if (mode.equals("d2ride") && ticks == 90) {
            // (put in at its top late, so the picture's taken on the way down)
            mc.player.setDeltaMovement(0, 0, 0);
            mc.player.moveTo(4479.5, -55.85, 0.5, -90, 20);
        }
        if (mode.equals("d2still") && ticks % 30 == 29 && mc.getSingleplayerServer() != null) {
            StringBuilder out = new StringBuilder();
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof AirMattressEntity m) out.append(String.format(" client@%.1f,%.1f colour=%06x", m.getX(), m.getZ(), m.colour()));
            }
            for (AirMattressEntity m : mc.getSingleplayerServer().overworld().getEntitiesOfClass(AirMattressEntity.class, new AABB(4340, -64, -4, 4380, -50, 20))) {
                out.append(String.format(" server@%.1f,%.1f colour=%06x", m.getX(), m.getZ(), m.colour()));
            }
            SkyBlocksMod.LOGGER.info("Shadered+ render test: mattresses (spot {}, tick {}):{}", spot, ticks, out);
        }
        boolean log = mode.equals("d2ride") ? ticks >= 90 && ticks % 2 == 0 : (mode.equals("d2mat") && ticks % 20 == 19);
        if (log) {
            var p = mc.player;
            SkyBlocksMod.LOGGER.info("Shadered+ render test: splash (spot {}, tick {}): player@{},{},{} pose={} forced={} vehicle={} v={}", spot, ticks,
                    String.format("%.2f", p.getX()), String.format("%.3f", p.getY()), String.format("%.2f", p.getZ()), p.getPose(), p.getForcedPose(),
                    p.getVehicle() == null ? "-" : p.getVehicle().getType().toShortString(), p.getDeltaMovement()
                    + String.format(" body %.1f/%.1f yaw %.1f head %.1f", p.yBodyRotO, p.yBodyRot, p.getYRot(), p.getYHeadRot())
                    + (p.getVehicle() != null ? String.format(" vehicle yaw %.1f", p.getVehicle().getYRot()) : ""));
        }
    }
}
