package com.example.skyblocks.client;

import com.example.skyblocks.ModEntities;
import com.example.skyblocks.OiiaCatEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.YarnBallEntity;
import com.noodlegamer76.shadered.client.util.SkyblockType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

/**
 * The render test's second round of water and small wonders (RenderTest): a waterfall with its salmon leaping, and the
 * same waterfall frozen; a weather globe's lanterns at night; two cats batting a dyed yarn ball back and forth, its
 * thread behind it (logged: how often they passed it); bottles of sky, standing and hanging; and a spotlight and a laser
 * projector with a shader pack, no fog.
 */
final class WondersTwoTest {
    private WondersTwoTest() {}

    private static final String[] MODES = {"w2salmon", "w2frozen", "w2globe", "w2yarn", "w2thread", "w2bottle", "w2beams"};
    private static String mode = "";

    static final String[] SCENE;

    static {
        SkyblockType[] skies = SkyblockType.values();
        String a = skies[0].name(), b = skies[Math.min(1, skies.length - 1)].name(), c = skies[Math.min(2, skies.length - 1)].name();
        SCENE = new String[] {
                "forceload add 4246 -12 4320 24",
                "fill 4246 -61 -12 4320 -61 24 minecraft:smooth_stone", "fill 4246 -60 -12 4320 -40 24 minecraft:air",
                // a wall, a waterfall off it into a pool
                "fill 4250 -60 6 4258 -52 6 minecraft:mossy_stone_bricks", "setblock 4254 -53 5 skyblocks:waterfall[facing=north]",
                "fill 4252 -61 2 4256 -61 5 minecraft:water",
                // a weather globe on a pedestal
                "setblock 4270 -60 4 minecraft:polished_andesite", "setblock 4270 -59 4 skyblocks:weather_globe",
                // bottles of sky: on the floor, and hanging from a beam
                "fill 4297 -57 4 4303 -57 4 minecraft:dark_oak_planks",
                "setblock 4298 -60 4 skyblocks:sky_bottle{sky:\"" + a + "\"}", "setblock 4300 -58 4 skyblocks:sky_bottle[hanging=true]{sky:\"" + b + "\"}",
                "setblock 4302 -58 4 skyblocks:sky_bottle[hanging=true]{sky:\"" + c + "\"}",
                // spotlights and a laser projector, no fog - for the shader pack
                "fill 4308 -60 -2 4318 -54 -2 minecraft:stone_bricks", "setblock 4311 -60 3 skyblocks:spotlight[facing=up]",
                "setblock 4315 -60 3 skyblocks:laser_projector[facing=north]{pattern:1}",
        };
    }

    static String setup(Minecraft mc, String where) {
        mode = "";
        WaterfallRenderer.testFrozen = -1;
        WaterfallRenderer.testLeap = -1.0F;
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        WaterfallRenderer.testFrozen = mode.equals("w2frozen") ? 1 : mode.equals("w2salmon") ? 0 : -1;
        WaterfallRenderer.testLeap = mode.equals("w2salmon") ? 0.42F : -1.0F;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null && mode.equals("w2beams")) {
            server.execute(() -> { // (the spotlight aimed at the wall, not following the camera)
                if (server.overworld().getBlockEntity(new net.minecraft.core.BlockPos(4311, -60, 3)) instanceof com.example.skyblocks.SpotlightBlockEntity s) {
                    s.aim((float) Math.PI, 0.25F);
                }
            });
        }
        if (server != null && mode.equals("w2thread")) {
            server.execute(() -> { // (a dyed ball rolled across on its own: the thread it leaves)
                ServerLevel lvl = server.overworld();
                lvl.getEntitiesOfClass(OiiaCatEntity.class, new AABB(4276, -62, -8, 4300, -50, 24)).forEach(net.minecraft.world.entity.Entity::discard);
                lvl.getEntitiesOfClass(YarnBallEntity.class, new AABB(4276, -62, -8, 4300, -50, 24)).forEach(net.minecraft.world.entity.Entity::discard);
                YarnBallEntity ball = ModEntities.YARN_BALL.get().create(lvl);
                if (ball != null) {
                    ball.moveTo(4290.5, -60, 5.0, 0, 0);
                    ball.setColour(0xC74EBD); // (dyed magenta)
                    ball.setDeltaMovement(-0.55, 0.0, 0.12);
                    lvl.addFreshEntity(ball);
                }
            });
        }
        if (server != null && mode.equals("w2yarn")) {
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                ServerPlayer me = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
                lvl.getEntitiesOfClass(OiiaCatEntity.class, new AABB(4280, -62, -2, 4294, -50, 12)).forEach(net.minecraft.world.entity.Entity::discard);
                lvl.getEntitiesOfClass(YarnBallEntity.class, new AABB(4280, -62, -2, 4294, -50, 12)).forEach(net.minecraft.world.entity.Entity::discard);
                OiiaCatEntity.passes = 0;
                for (int i = 0; i < 2; i++) {
                    OiiaCatEntity cat = ModEntities.OIIA_CAT.get().create(lvl);
                    if (cat == null) continue;
                    cat.moveTo(4284.5 + i * 5, -60, 5.5, i == 0 ? -90 : 90, 0);
                    if (me != null) cat.tame(me);
                    lvl.addFreshEntity(cat);
                }
                YarnBallEntity ball = ModEntities.YARN_BALL.get().create(lvl);
                if (ball != null) {
                    ball.moveTo(4286.5, -59.5, 5.5, 0, 0);
                    ball.setColour(0x3C44AA); // (dyed blue)
                    ball.setDeltaMovement(0.25, 0.05, 0.02);
                    lvl.addFreshEntity(ball);
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        if (mode.equals("w2yarn") && (ticks == 99 || ticks == 40) && mc.level != null) {
            StringBuilder where = new StringBuilder();
            for (var e : mc.level.entitiesForRendering()) {
                if (e instanceof OiiaCatEntity || e instanceof YarnBallEntity) where.append(String.format(" %s@%.1f,%.1f,%.1f", e.getClass().getSimpleName(), e.getX(), e.getY(), e.getZ()));
            }
            SkyBlocksMod.LOGGER.info("Shadered+ render test: cats passed the yarn ball {} times (spot {}, tick {}):{}", OiiaCatEntity.passes, spot, ticks, where);
        }
    }
}
