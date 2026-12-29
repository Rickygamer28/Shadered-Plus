package com.example.skyblocks.client;

import com.example.skyblocks.BrickHearthBlock;
import com.example.skyblocks.BrickHearthBlockEntity;
import com.example.skyblocks.MagmaBasinBlock;
import com.example.skyblocks.ModBlocks;
import com.example.skyblocks.SkyBlocksMod;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;

/**
 * The render test's second round of fire upgrades (RenderTest): firelight from a fire tornado, a hearth and a magma
 * basin, a fire tornado pulling items in, a hearth flaring up and one burning down its fuel, a hopper under a magma basin
 * catching what's smelted, a basin erupting, and a glitter lava pillar.
 */
final class FireTwoTest {
    private FireTwoTest() {}

    static final BlockPos HEARTH = new BlockPos(3163, -60, 2), FED = new BlockPos(3169, -60, 2), BASIN = new BlockPos(3174, -60, 2),
            ERUPT = new BlockPos(3178, -60, 2);
    private static final String[] MODES = {"f2pull", "f2flare", "f2fed", "f2hopper", "f2erupt"};
    private static String mode = "";

    static final String[] SCENE = {
            "forceload add 3152 -10 3192 20",
            "fill 3152 -61 -10 3192 -61 20 minecraft:smooth_stone", "fill 3152 -60 -10 3192 -45 20 minecraft:air",
            // a fire tornado pulling items in
            "setblock 3156 -60 2 skyblocks:fire_tornado[half=lower,lit=true,pull=true]", "setblock 3156 -59 2 skyblocks:fire_tornado[half=upper,lit=true,pull=true]",
            // a hearth (to flare up) and one burning fuel, low
            "setblock 3163 -60 2 skyblocks:brick_hearth[facing=south,half=lower,left=false,lit=true]",
            "setblock 3162 -60 2 skyblocks:brick_hearth[facing=south,half=lower,left=true,lit=true]",
            "setblock 3163 -59 2 skyblocks:brick_hearth[facing=south,half=upper,left=false,lit=true]",
            "setblock 3162 -59 2 skyblocks:brick_hearth[facing=south,half=upper,left=true,lit=true]",
            "setblock 3169 -60 2 skyblocks:brick_hearth[facing=south,half=lower,left=false,lit=true,fuel=true,logs=1]{fuel:1500}",
            "setblock 3168 -60 2 skyblocks:brick_hearth[facing=south,half=lower,left=true,lit=true,fuel=true,logs=1]",
            "setblock 3169 -59 2 skyblocks:brick_hearth[facing=south,half=upper,left=false,lit=true,fuel=true,logs=1]",
            "setblock 3168 -59 2 skyblocks:brick_hearth[facing=south,half=upper,left=true,lit=true,fuel=true,logs=1]",
            // a magma basin with a hopper under it, and one to erupt
            "setblock 3174 -61 2 minecraft:hopper", "setblock 3174 -60 2 skyblocks:magma_basin", "setblock 3178 -60 2 skyblocks:magma_basin",
            // a glitter lava pillar and a plain one
            "fill 3184 -60 2 3184 -58 2 skyblocks:lava_pillar{glitter:1b}", "fill 3186 -60 2 3186 -58 2 skyblocks:lava_pillar",
    };

    static String setup(Minecraft mc, String where) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null && !mode.isEmpty()) {
            server.execute(() -> {
                RenderTest.run(server, "kill @e[type=minecraft:item,x=3152,y=-62,z=-10,dx=40,dy=20,dz=30]");
                RenderTest.run(server, "setblock 3179 -60 2 minecraft:air");
                RenderTest.run(server, "item replace block 3174 -61 2 container.0 with minecraft:air");
            });
        }
        mode = "";
        String[] w = where.split(" ");
        if (java.util.Arrays.asList(MODES).contains(w[0])) {
            mode = w[0];
            where = String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
        }
        return where;
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (mode.isEmpty() || server == null) {
            return;
        }
        String m = mode;
        server.execute(() -> {
            var lvl = server.overworld();
            switch (m) {
                case "f2pull" -> {
                    if (ticks == 10) { // (items dropped round it, to be drawn in)
                        for (int i = 0; i < 6; i++) {
                            double a = i * Math.PI / 3.0;
                            RenderTest.run(server, String.format(java.util.Locale.ROOT, "summon minecraft:item %.2f -59.8 %.2f {Item:{id:\"minecraft:%s\",count:1},PickupDelay:32767}",
                                    3156.5 + Math.cos(a) * 3.0, 2.5 + Math.sin(a) * 3.0, i % 2 == 0 ? "oak_planks" : "stick"));
                        }
                    }
                    if (ticks == 99) {
                        int left = lvl.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(3151, -62, -3, 3162, -50, 8)).size();
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: fire tornado pull at {}: {} of 6 items left", spot, left);
                    }
                }
                case "f2flare", "f2fed" -> {
                    if (ticks == 2) { // (the fed hearth: its fuel as at the start, low, whatever the spots before took)
                        RenderTest.run(server, "data merge block 3169 -60 2 {fuel:1500}");
                        for (String c : new String[] {"3169 -60 2 skyblocks:brick_hearth[facing=south,half=lower,left=false",
                                "3168 -60 2 skyblocks:brick_hearth[facing=south,half=lower,left=true", "3169 -59 2 skyblocks:brick_hearth[facing=south,half=upper,left=false",
                                "3168 -59 2 skyblocks:brick_hearth[facing=south,half=upper,left=true"}) {
                            RenderTest.run(server, "setblock " + c + ",lit=true,fuel=true,logs=1]");
                        }
                        RenderTest.run(server, "data merge block 3169 -60 2 {fuel:1500}");
                    }
                    if (ticks == 75 && m.equals("f2flare")) {
                        lvl.blockEvent(HEARTH, ModBlocks.BRICK_HEARTH.get(), 1, 0);
                    }
                    if (ticks == 99 && lvl.getBlockEntity(FED) instanceof BrickHearthBlockEntity h) {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: hearth fuel at {}: {} logs {} lit {}", spot, h.fuel(),
                                lvl.getBlockState(FED).getValue(BrickHearthBlock.LOGS), lvl.getBlockState(FED).getValue(BrickHearthBlock.LIT));
                    }
                }
                case "f2hopper" -> {
                    if (ticks == 5) {
                        RenderTest.run(server, "summon minecraft:item 3174.5 -59.2 2.5 {Item:{id:\"minecraft:raw_iron\",count:3},PickupDelay:32767}");
                    }
                    if (ticks == 99 && lvl.getBlockEntity(BASIN.below()) instanceof net.minecraft.world.level.block.entity.HopperBlockEntity hopper) {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: basin hopper at {}: {}", spot, hopper.getItem(0));
                    }
                }
                case "f2erupt" -> {
                    if (ticks == 84) {
                        RenderTest.run(server, "setblock 3179 -60 2 minecraft:redstone_block");
                    }
                    if (ticks == 99) {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: basin erupted at {}: powered {}", spot, lvl.getBlockState(ERUPT).getValue(MagmaBasinBlock.POWERED));
                    }
                }
                default -> {}
            }
        });
    }
}
