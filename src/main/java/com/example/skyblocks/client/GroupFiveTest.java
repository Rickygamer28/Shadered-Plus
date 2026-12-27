package com.example.skyblocks.client;

import com.example.skyblocks.BrickHearthBlockEntity;
import com.example.skyblocks.FireTornadoBlock;
import com.example.skyblocks.LavaPillarBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * The render test's fire and lava upgrades (RenderTest): the fire tornado's embers and redstone, the brick hearth's
 * cooking, warmth and smoke, the magma basin smelting what's thrown in and crusting with water, the lava pillar warming
 * up, its pace and redstone. Its own corner of the world is built by the scene's lines (SCENE).
 */
final class GroupFiveTest {
    private GroupFiveTest() {}

    static final BlockPos TORNADO_RS = new BlockPos(2415, -60, 4), HEARTH = new BlockPos(2423, -60, 4), BASIN = new BlockPos(2432, -60, 4),
            CRUST = new BlockPos(2452, -60, 12), PILLAR = new BlockPos(2444, -60, 4);
    private static final String[] MODES = {"g5tornado", "g5hearth", "g5basin", "g5pillar"};
    private static String mode = "", lastWhere = "";
    private static float healthAt;

    static final String[] SCENE = {
            "forceload add 2406 -10 2456 16",
            "fill 2406 -61 -10 2456 -61 16 minecraft:smooth_stone", "fill 2406 -60 -10 2456 -40 16 minecraft:air",
            // two fire tornadoes: one lit, one to be switched off by redstone
            "setblock 2412 -60 4 skyblocks:fire_tornado[half=lower,lit=true]", "setblock 2412 -59 4 skyblocks:fire_tornado[half=upper,lit=true]",
            "setblock 2415 -60 4 skyblocks:fire_tornado[half=lower,lit=true]", "setblock 2415 -59 4 skyblocks:fire_tornado[half=upper,lit=true]",
            // a brick hearth facing south, out under the sky
            "setblock 2423 -60 4 skyblocks:brick_hearth[facing=south,half=lower,left=false,lit=true]",
            "setblock 2422 -60 4 skyblocks:brick_hearth[facing=south,half=lower,left=true,lit=true]",
            "setblock 2423 -59 4 skyblocks:brick_hearth[facing=south,half=upper,left=false,lit=true]",
            "setblock 2422 -59 4 skyblocks:brick_hearth[facing=south,half=upper,left=true,lit=true]",
            // a 2x2 magma basin pool, and one with crusting on
            "fill 2432 -60 4 2433 -60 5 skyblocks:magma_basin", "setblock 2452 -60 12 skyblocks:magma_basin[crust=true]",
            "setblock 2454 -60 12 minecraft:stone_bricks", "setblock 2453 -60 11 minecraft:stone_bricks", "setblock 2453 -60 13 minecraft:stone_bricks",
            // lava pillars: one switched off (to be switched on by redstone, warming up), one lively
            "fill 2444 -60 4 2444 -58 4 skyblocks:lava_pillar{off:1b}", "fill 2447 -60 4 2447 -58 4 skyblocks:lava_pillar{speed:2}",
    };

    static String setup(Minecraft mc, String where) {
        String[] w = where.split(" ");
        if (where.equals(lastWhere) && java.util.Arrays.asList(MODES).contains(w[0])) {
            return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length)); // (the same spot asked again: set up once)
        }
        lastWhere = where;
        mode = "";
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            String m = mode;
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                switch (m) {
                    case "g5tornado" -> lvl.setBlock(TORNADO_RS.east(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3); // (a signal: off)
                    case "g5hearth" -> {
                        if (lvl.getBlockEntity(HEARTH) instanceof BrickHearthBlockEntity hearth) {
                            hearth.roast(new ItemStack(Items.BEEF));
                            hearth.roast(new ItemStack(Items.POTATO));
                            hearth.roast(new ItemStack(Items.SALMON));
                            hearth.cookAlmost(0); // (the beef nearly done: out within the spot)
                        }
                        var p = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
                        if (p != null) {
                            p.setHealth(Math.max(1.0F, p.getMaxHealth() - 8.0F));
                            healthAt = p.getHealth();
                        }
                    }
                    case "g5basin" -> {
                        Item[] things = {Items.RAW_IRON, Items.RAW_GOLD, Items.BEEF, Items.DIRT};
                        for (int i = 0; i < things.length; i++) {
                            lvl.addFreshEntity(new ItemEntity(lvl, BASIN.getX() + 0.5 + (i % 2), BASIN.getY() + 1.0, BASIN.getZ() + 0.5 + (i / 2),
                                    new ItemStack(things[i], 2), 0, 0, 0));
                        }
                        lvl.setBlock(CRUST.east(), Blocks.WATER.defaultBlockState(), 3);
                    }
                    case "g5pillar" -> lvl.setBlock(PILLAR.west(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3); // (a signal: on)
                    default -> {}
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (mode.isEmpty() || server == null) {
            return;
        }
        String m = mode;
        if (m.equals("g5pillar") && ticks == 40 && mc.level != null && mc.level.getBlockEntity(PILLAR) instanceof LavaPillarBlockEntity base) {
            base.warmth = 0.0F; // (seen cold, as if switched on before your eyes - once its chunk is here)
            base.warmthTime = System.nanoTime();
        }
        if (ticks != 99) {
            return;
        }
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            switch (m) {
                case "g5tornado" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: fire tornado switched by redstone at {}: lit {}", spot,
                        lvl.getBlockState(TORNADO_RS).getValue(FireTornadoBlock.LIT));
                case "g5hearth" -> {
                    long cooked = lvl.getEntitiesOfClass(ItemEntity.class, new AABB(HEARTH).inflate(4.0), e -> e.getItem().is(Items.COOKED_BEEF)).size();
                    var p = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: brick hearth at {}: cooked beef out {}, player health {} -> {}", spot, cooked, healthAt,
                            p == null ? -1 : p.getHealth());
                }
                case "g5basin" -> {
                    AABB near = new AABB(BASIN).inflate(5.0);
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: magma basin at {}: iron ingots {}, gold ingots {}, cooked beef {}, dirt left {} (raw iron {}, raw gold {}); crusted: {}",
                            spot, count(lvl, near, Items.IRON_INGOT), count(lvl, near, Items.GOLD_INGOT), count(lvl, near, Items.COOKED_BEEF), count(lvl, near, Items.DIRT),
                            count(lvl, near, Items.RAW_IRON), count(lvl, near, Items.RAW_GOLD), lvl.getBlockState(CRUST).getBlock());
                }
                case "g5pillar" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: lava pillar switched by redstone at {}: lit {}", spot,
                        lvl.getBlockEntity(PILLAR) instanceof LavaPillarBlockEntity base && base.lit());
                default -> {}
            }
        });
    }

    private static int count(ServerLevel lvl, AABB near, Item item) {
        int n = 0;
        for (var p : lvl.players()) n += p.getInventory().countItem(item); // (picked up by the player standing by)
        for (ItemEntity e : lvl.getEntitiesOfClass(ItemEntity.class, near, e -> e.getItem().is(item))) n += e.getItem().getCount();
        return n;
    }
}
