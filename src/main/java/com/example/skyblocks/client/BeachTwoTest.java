package com.example.skyblocks.client;

import com.example.skyblocks.BeachBallEntity;
import com.example.skyblocks.FloatingToy;
import com.example.skyblocks.ModEntities;
import com.example.skyblocks.ModItems;
import com.example.skyblocks.OiiaCatEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SurfboardEntity;
import com.example.skyblocks.SwimRingItem;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * The render test's second round at the beach (RenderTest): a diving board flexing, an armour stand dropped on it
 * (thrown up: logged); the camera's own player dropped on it, seen from the front (their bounces logged); a beach with
 * an umbrella, deck chairs, a beach ball and a dyed surfboard; the player floating in a swim ring on a wave pool (their
 * height against the water's logged); a beach ball hit; and two cats with a rubber duck and a beach ball.
 */
final class BeachTwoTest {
    private BeachTwoTest() {}

    private static final String[] MODES = {"b2board", "b2jump", "b2beach", "b2ring", "b2ball", "b2cats", "b2under", "b2above"};
    private static String mode = "";
    private static boolean ringOn;
    private static final AABB AREA = new AABB(4402, -64, -14, 4472, -40, 26);

    static final String[] SCENE = {
            "forceload add 4402 -14 4472 26",
            "fill 4402 -61 -14 4472 -61 26 minecraft:smooth_stone", "fill 4402 -60 -14 4472 -40 26 minecraft:air",
            // a pool with a diving board at its edge, out over the water
            "fill 4408 -63 2 4418 -61 14 minecraft:smooth_quartz", "fill 4409 -62 3 4417 -61 13 minecraft:water",
            "setblock 4413 -60 2 skyblocks:diving_board[facing=south,part=foot]", "setblock 4413 -60 3 skyblocks:diving_board[facing=south,part=head]",
            // a beach: an umbrella, two deck chairs
            "fill 4428 -61 0 4448 -61 12 minecraft:sand",
            "setblock 4438 -60 6 skyblocks:beach_umbrella[half=lower,color=red]", "setblock 4438 -59 6 skyblocks:beach_umbrella[half=upper,color=red]",
            "setblock 4436 -60 5 skyblocks:deck_chair[facing=north,color=light_blue]", "setblock 4440 -60 5 skyblocks:deck_chair[facing=north,color=yellow]",
            "setblock 4432 -60 9 skyblocks:beach_umbrella[half=lower,color=cyan]", "setblock 4432 -59 9 skyblocks:beach_umbrella[half=upper,color=cyan]",
    };

    static String setup(Minecraft mc, String where) {
        mode = "";
        DivingBoardRenderer.testFlexAge = -1.0F;
        String[] w = where.split(" ");
        MinecraftServer server = mc.getSingleplayerServer();
        if (ringOn && server != null) { // (the swim ring off again, for the next spots)
            ringOn = false;
            server.execute(() -> server.getPlayerList().getPlayers().forEach(p -> p.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY)));
        }
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        if (mode.equals("b2board")) DivingBoardRenderer.testFlexAge = 4.0F; // (pressed down, as just landed on)
        if (server != null) {
            String m = mode;
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                lvl.getEntitiesOfClass(Entity.class, AREA, e -> e instanceof FloatingToy || e instanceof OiiaCatEntity
                        || e.getType() == EntityType.ARMOR_STAND).forEach(Entity::discard);
                switch (m) {
                    case "b2board" -> {
                        var stand = EntityType.ARMOR_STAND.create(lvl);
                        if (stand != null) {
                            stand.moveTo(4413.5, -56.0, 3.55, 0, 0);
                            lvl.addFreshEntity(stand);
                        }
                    }
                    case "b2beach" -> {
                        BeachBallEntity ball = ModEntities.BEACH_BALL.get().create(lvl);
                        if (ball != null) {
                            ball.moveTo(4437.2, -60, 8.2, 0, 0);
                            lvl.addFreshEntity(ball);
                        }
                        SurfboardEntity board = ModEntities.SURFBOARD.get().create(lvl);
                        if (board != null) {
                            board.moveTo(4443.5, -60, 7.5, 70, 0);
                            board.setColour(net.minecraft.world.item.DyeColor.MAGENTA.getTextureDiffuseColor());
                            lvl.addFreshEntity(board);
                        }
                    }
                    case "b2ring" -> {
                        ringOn = true;
                        server.getPlayerList().getPlayers().forEach(p -> p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.SWIM_RING.get())));
                    }
                    case "b2ball" -> {
                        BeachBallEntity ball = ModEntities.BEACH_BALL.get().create(lvl);
                        if (ball != null) {
                            ball.moveTo(4444.5, -60, 3.5, 0, 0);
                            lvl.addFreshEntity(ball);
                        }
                    }
                    case "b2cats" -> {
                        ServerPlayer me = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
                        OiiaCatEntity.passes = 0;
                        for (int i = 0; i < 2; i++) {
                            OiiaCatEntity cat = ModEntities.OIIA_CAT.get().create(lvl);
                            if (cat == null) continue;
                            cat.moveTo(4455.5 + i * 5, -60, 5.5, i == 0 ? -90 : 90, 0);
                            if (me != null) cat.tame(me);
                            lvl.addFreshEntity(cat);
                        }
                        var duck = ModEntities.RUBBER_DUCK.get().create(lvl);
                        if (duck != null) {
                            duck.moveTo(4457.0, -60, 5.5, 0, 0);
                            lvl.addFreshEntity(duck);
                        }
                        BeachBallEntity ball = ModEntities.BEACH_BALL.get().create(lvl);
                        if (ball != null) {
                            ball.moveTo(4459.0, -60, 4.0, 0, 0);
                            lvl.addFreshEntity(ball);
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
        if (ticks == 3 && (mode.equals("b2jump") || mode.equals("b2ring"))) {
            mc.options.setCameraType(mode.equals("b2jump") ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT : net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (mode.equals("b2jump") && ticks == 78 && mc.player != null) {
            // (dropped onto the board's end late, so the picture's taken as they're thrown up - not after, in the pool)
            mc.player.setDeltaMovement(0, 0, 0);
            mc.player.setPos(4413.5, -56.0, 3.55);
        }
        if (mode.equals("b2ball") && ticks == 40 && server != null) {
            server.execute(() -> { // (hit, as a player's punch does)
                ServerPlayer me = server.getPlayerList().getPlayers().get(0);
                server.overworld().getEntitiesOfClass(BeachBallEntity.class, AREA).forEach(b -> b.hurt(server.overworld().damageSources().playerAttack(me), 1.0F));
            });
        }
        if (ticks % 10 != 9 || server == null) return;
        StringBuilder out = new StringBuilder();
        ServerLevel lvl = server.overworld();
        if ((mode.equals("b2jump") || mode.equals("b2ring")) && mc.player != null) {
            var p = mc.player;
            double top = com.example.skyblocks.WaveMachineBlockEntity.waveTopAt(p.level(), p.getX(), p.getZ(), p.level().getGameTime());
            out.append(String.format(" player@%.2f,%.3f,%.2f v=%.3f ring=%s wave=%.3f inWater=%s", p.getX(), p.getY(), p.getZ(), p.getDeltaMovement().y,
                    SwimRingItem.wearing(p), top, p.isInWater()));
        }
        for (Entity e : lvl.getEntitiesOfClass(Entity.class, AREA, e -> e instanceof FloatingToy || e instanceof OiiaCatEntity || e.getType() == EntityType.ARMOR_STAND)) {
            out.append(String.format(" %s@%.2f,%.3f,%.2f", e.getType().toShortString(), e.getX(), e.getY(), e.getZ()));
        }
        if (mode.equals("b2cats")) out.append(" passes=").append(OiiaCatEntity.passes);
        SkyBlocksMod.LOGGER.info("Shadered+ render test: beach (spot {}, tick {}):{}", spot, ticks, out);
    }
}
