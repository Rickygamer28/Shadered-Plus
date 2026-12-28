package com.example.skyblocks.client;

import com.example.skyblocks.PondFishing;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.mixin.FishingHookAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The render test's second round of water upgrades (RenderTest): the jellyfish tank's three kinds, lotus flowers on
 * both koi ponds (open by day, buds by night), fishing on a koi pond (the float settling, a bite), and the hot spring's
 * toy ducks (one set spinning by someone getting in). The bridge's fireflies are seen at the first round's bridge.
 */
final class WaterTwoTest {
    private WaterTwoTest() {}

    static final BlockPos DUCK = new BlockPos(3030, -61, 0);
    private static final String[] MODES = {"w2jelly", "w2lotus", "w2fish", "w2duck", "w2duckspin"};
    private static String mode = "", lastWhere = "";

    static final String[] SCENE = {
            "forceload add 2992 -10 3040 20",
            "fill 2992 -61 -10 3040 -61 20 minecraft:smooth_stone", "fill 2992 -60 -10 3040 -45 20 minecraft:air",
            // the three kinds of jellyfish, side by side
            "setblock 2995 -60 2 skyblocks:jellyfish_tank[kind=0]", "setblock 2997 -60 2 skyblocks:jellyfish_tank[kind=1]",
            "setblock 2999 -60 2 skyblocks:jellyfish_tank[kind=2]",
            // lotus on a koi pond and on a Minecraft-style one
            "fill 3006 -61 0 3008 -61 2 skyblocks:koi_pond[lotus=true]", "fill 3012 -61 0 3014 -61 2 skyblocks:vanilla_koi_pond[lotus=true]",
            // a koi pond to fish in
            "fill 3020 -61 0 3022 -61 2 skyblocks:koi_pond",
            // a hot spring, 2 x 2, two toy ducks
            "setblock 3030 -61 0 skyblocks:hot_spring[east=true,south=true,duck=true]", "setblock 3031 -61 0 skyblocks:hot_spring[west=true,south=true]",
            "setblock 3030 -61 1 skyblocks:hot_spring[east=true,north=true]", "setblock 3031 -61 1 skyblocks:hot_spring[west=true,north=true,duck=true]",
    };

    static String setup(Minecraft mc, String where) {
        String[] w = where.split(" ");
        if (where.equals(lastWhere) && java.util.Arrays.asList(MODES).contains(w[0])) {
            return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
        }
        lastWhere = where;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null && (mode.equals("w2fish") || mode.equals("w2duckspin"))) { // (put away: the rod and its float, the armour stand)
            String was = mode;
            server.execute(() -> {
                server.getPlayerList().getPlayers().forEach(p -> {
                    if (p.fishing != null) p.fishing.discard();
                    if (was.equals("w2fish")) p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                });
                RenderTest.run(server, "kill @e[type=minecraft:armor_stand,x=3025,y=-63,z=-5,dx=12,dy=6,dz=12]");
            });
        }
        mode = "";
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (mode.isEmpty() || server == null) {
            return;
        }
        String m = mode;
        if (m.equals("w2duckspin") && ticks == 99) {
            SkyBlocksMod.LOGGER.info("Shadered+ render test: toy duck at {}: spinning {} rad/s", spot, String.format("%.2f", HotSpringRenderer.spin(DUCK)));
        }
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            var players = server.getPlayerList().getPlayers();
            if (players.isEmpty()) {
                return;
            }
            var p = players.get(0);
            switch (m) {
                case "w2fish" -> {
                    if (ticks == 20) { // (a cast: the float dropped onto the pond)
                        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
                        if (p.fishing != null) p.fishing.discard();
                        FishingHook hook = new FishingHook(p, lvl, 0, 0);
                        hook.setPos(3021.5, -59.5, 1.5);
                        hook.setDeltaMovement(0.0, -0.1, 0.0);
                        lvl.addFreshEntity(hook);
                    }
                    if (ticks == 80) {
                        PondFishing.testBite();
                    }
                    if (ticks == 99) {
                        FishingHook hook = p.fishing;
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: pond fishing at {}: float {} on the pond {} at y {} biting {}", spot, hook != null,
                                hook != null && PondFishing.onPond(hook), hook == null ? 0 : String.format("%.3f", hook.getY()),
                                hook != null && ((FishingHookAccessor) hook).skyblocks$nibble() > 0);
                    }
                }
                case "w2duckspin" -> {
                    if (ticks == 90) { // (someone getting in)
                        RenderTest.run(server, "summon minecraft:armor_stand 3030.5 -60.7 0.5 {NoGravity:1b,Small:1b}");
                    }
                }
                case "w2jelly" -> {
                    if (ticks == 99) {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: jellyfish kinds at {}: {} {} {}", spot,
                                lvl.getBlockState(new BlockPos(2995, -60, 2)).getValue(com.example.skyblocks.JellyfishTankBlock.KIND),
                                lvl.getBlockState(new BlockPos(2997, -60, 2)).getValue(com.example.skyblocks.JellyfishTankBlock.KIND),
                                lvl.getBlockState(new BlockPos(2999, -60, 2)).getValue(com.example.skyblocks.JellyfishTankBlock.KIND));
                    }
                }
                default -> {}
            }
        });
    }
}
