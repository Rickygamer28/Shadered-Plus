package com.example.skyblocks.client;

import com.example.skyblocks.CatFlapBlock;
import com.example.skyblocks.ModEntities;
import com.example.skyblocks.OiiaCatBlockEntity;
import com.example.skyblocks.OiiaCatEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SmallTankBlockEntity;
import com.example.skyblocks.TerrariumBlock;
import com.example.skyblocks.TerrariumBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The render test's second round of cats and the cosy corner (RenderTest): the cat's coats, its hats, drinking, kneading,
 * being brushed and lounging; the two-block terrariums (turned every way, misted, their geckos on the glass, their skins);
 * the fishbowl's ornaments; a cat flap locked by redstone.
 */
final class CatsTwoTest {
    private CatsTwoTest() {}

    static final BlockPos COATS = new BlockPos(3298, -60, 6), DESERT = new BlockPos(3332, -60, 6), JUNGLE = new BlockPos(3336, -60, 6),
            POND = new BlockPos(3340, -60, 6), TOKAY = new BlockPos(3344, -60, 6), ALBINO = new BlockPos(3347, -60, 6), BOWLS = new BlockPos(3352, -59, 6),
            FLAP = new BlockPos(3362, -60, 6);
    private static final String[] MODES = {"c2coats", "c2pets", "c2knead", "c2terr", "c2mist", "c2climb", "c2skins", "c2bowls", "c2flap", "c2anim"};
    private static String mode = "";

    static final String[] SCENE = {
            "forceload add 3294 -10 3370 20",
            "fill 3294 -61 -10 3370 -61 20 minecraft:smooth_stone", "fill 3294 -60 -10 3370 -45 20 minecraft:air",
            // the cat block in each coat
            "fill 3298 -60 6 3306 -60 6 skyblocks:oiia_cat[facing=north]",
            // a bowl of water beside a cat bed, for the pets; a cat bed for the kneader
            "setblock 3316 -60 6 skyblocks:cat_bowl[water=3,food=2]", "setblock 3322 -60 6 skyblocks:cat_bed[facing=north]",
            // (the terrariums: placed by setup - a command's setblock would part their halves)
            // the fishbowls, on a shelf
            "fill 3352 -60 6 3355 -60 6 minecraft:dark_oak_planks", "fill 3352 -59 6 3355 -59 6 skyblocks:fishbowl",
            // two cat flaps in a wall: the right one locked (a redstone block on it)
            "fill 3358 -60 6 3364 -58 6 minecraft:stone_bricks", "setblock 3360 -60 6 skyblocks:cat_flap[facing=north]",
            "setblock 3362 -60 6 skyblocks:cat_flap[facing=north]", "setblock 3362 -59 6 minecraft:redstone_block",
    };

    private static void use(ServerLevel lvl, ServerPlayer p, BlockPos pos, ItemStack stack, Direction face) {
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(pos.getCenter().relative(face, 0.5), face, pos, false);
        lvl.getBlockState(pos).useItemOn(p.getMainHandItem(), lvl, p, InteractionHand.MAIN_HAND, hit);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    private static OiiaCatEntity cat(ServerLevel lvl, double x, double z, float yaw, int coat, byte mood, ItemStack hat) {
        lvl.getEntitiesOfClass(OiiaCatEntity.class, new net.minecraft.world.phys.AABB(x - 0.4, -61, z - 0.4, x + 0.4, -58, z + 0.4)).forEach(c -> c.discard());
        OiiaCatEntity cat = ModEntities.OIIA_CAT.get().create(lvl);
        if (cat == null) return null;
        cat.moveTo(x, -60, z, yaw, 0.0F);
        cat.setYHeadRot(yaw);
        cat.setYBodyRot(yaw);
        cat.setNoAi(true);
        cat.setCoat(coat);
        lvl.addFreshEntity(cat);
        if (mood >= 0) cat.testMood(mood);
        if (!hat.isEmpty()) cat.testHat(hat);
        return cat;
    }

    private static OiiaCatEntity brushed;

    /** The two-block terrariums, as placing one does: its left half, then its right (a desert facing south, a jungle facing
     * west, a pond facing north; a jungle and a pond for the skins). */
    private static void terrariums(ServerLevel lvl) {
        if (lvl.getBlockState(DESERT).getBlock() instanceof TerrariumBlock && lvl.getBlockState(DESERT).getValue(TerrariumBlock.PAIR) == TerrariumBlock.Pair.LEFT) return;
        Object[][] tanks = {{DESERT, 0, Direction.SOUTH}, {JUNGLE, 1, Direction.WEST}, {POND, 2, Direction.NORTH}, {TOKAY, 1, Direction.SOUTH}, {ALBINO, 2, Direction.SOUTH}};
        for (Object[] t : tanks) {
            BlockPos left = (BlockPos) t[0];
            Direction facing = (Direction) t[2];
            var state = com.example.skyblocks.ModBlocks.TERRARIUM.get().defaultBlockState().setValue(TerrariumBlock.SCENE, (Integer) t[1])
                    .setValue(TerrariumBlock.FACING, facing);
            BlockPos right = left.relative(facing.getCounterClockWise());
            lvl.setBlock(left, state.setValue(TerrariumBlock.PAIR, TerrariumBlock.Pair.LEFT).setValue(TerrariumBlock.side(facing.getCounterClockWise()), true), 3);
            lvl.setBlock(right, state.setValue(TerrariumBlock.PAIR, TerrariumBlock.Pair.RIGHT).setValue(TerrariumBlock.side(facing.getClockWise()), true), 3);
        }
    }

    static String setup(Minecraft mc, String where) {
        mode = "";
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            String m = mode;
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                ServerPlayer p = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
                if (m.equals("c2terr") || m.equals("c2mist") || m.equals("c2climb") || m.equals("c2skins")) terrariums(lvl);
                switch (m) {
                    case "c2coats" -> {
                        for (int i = 0; i < 9; i++) {
                            if (lvl.getBlockEntity(COATS.east(i)) instanceof OiiaCatBlockEntity be && be.coat() != i) be.setCoat(i);
                        }
                    }
                    case "c2pets" -> {
                        ItemStack cap = new ItemStack(Items.LEATHER_HELMET);
                        cap.set(net.minecraft.core.component.DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(0x3A6FB0, true));
                        cat(lvl, 3309.5, 6.5, 180.0F, 1, (byte) -1, new ItemStack(Items.LEATHER_HELMET));
                        cat(lvl, 3311.5, 6.5, 180.0F, 7, (byte) -1, new ItemStack(Items.POPPY));
                        cat(lvl, 3313.5, 6.5, 180.0F, 8, (byte) -1, new ItemStack(Items.CARVED_PUMPKIN));
                        cat(lvl, 3317.5, 6.5, 90.0F, 2, OiiaCatEntity.DRINKING, cap);
                    }
                    case "c2knead" -> {
                        cat(lvl, 3322.5, 6.5, 180.0F, 5, OiiaCatEntity.KNEADING, ItemStack.EMPTY);
                        brushed = cat(lvl, 3325.5, 6.5, 180.0F, 4, OiiaCatEntity.BRUSHED, ItemStack.EMPTY);
                        cat(lvl, 3328.5, 6.5, 120.0F, 6, OiiaCatEntity.LOUNGING, new ItemStack(Items.DANDELION));
                    }
                    case "c2mist" -> {
                        if (p != null && !lvl.getBlockState(DESERT).getValue(TerrariumBlock.MISTED)) {
                            use(lvl, p, DESERT, net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.POTION,
                                    net.minecraft.world.item.alchemy.Potions.WATER), Direction.NORTH);
                        }
                    }
                    case "c2skins" -> {
                        if (lvl.getBlockEntity(TOKAY) instanceof TerrariumBlockEntity t && t.skin() != 3) t.setSkin(3);
                        if (lvl.getBlockEntity(ALBINO) instanceof TerrariumBlockEntity t && t.skin() != 4) t.setSkin(4);
                    }
                    case "c2bowls" -> {
                        for (int i = 0; i < 4; i++) {
                            if (lvl.getBlockEntity(BOWLS.east(i)) instanceof SmallTankBlockEntity b && b.ornament() != i + 1) b.setOrnament(i + 1, 4);
                        }
                    }
                    case "c2anim" -> {
                        // the upgraded cat's new poses and its face: startled, on its back, the trap, curled asleep, a yawn,
                        // a hiss, its tail's hello, kneading, a meow, a slow blink
                        Object[][] cats = {{3300.5, 90.0F, OiiaCatEntity.STARTLED, null}, {3303.5, 90.0F, OiiaCatEntity.BELLY, null},
                                {3306.5, 90.0F, OiiaCatEntity.GRAB, null}, {3309.5, 180.0F, OiiaCatEntity.NAPPING, null},
                                {3312.5, 180.0F, (byte) -1, "anim:yawn:0.45"}, {3315.5, 180.0F, (byte) -1, "anim:hiss"},
                                {3318.5, 90.0F, (byte) -1, "anim:hook"}, {3321.5, 180.0F, OiiaCatEntity.KNEADING, null},
                                {3324.5, 180.0F, (byte) -1, "anim:meow"}, {3327.5, 180.0F, (byte) -1, "anim:slow"}};
                        for (int i = 0; i < cats.length; i++) {
                            Object[] c = cats[i];
                            OiiaCatEntity cat = cat(lvl, (Double) c[0], 14.5, (Float) c[1], i % 9, (Byte) c[2], ItemStack.EMPTY);
                            if (cat != null && c[3] != null) cat.setCustomName(net.minecraft.network.chat.Component.literal((String) c[3]));
                        }
                    }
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
        if (m.equals("c2climb") && ticks >= 60 && mc.level != null && mc.level.getBlockEntity(JUNGLE) instanceof TerrariumBlockEntity t) {
            // (both geckos held on the glass: one on the north pane, seen through it, one on the west)
            cling(t.geckos[0], 8.0F, 1.5F + SNOUT_GAP, Mth.PI, 0.6F, 0.7F);
            cling(t.geckos[1], 1.5F + SNOUT_GAP, 21.0F, -Mth.HALF_PI, -0.5F, 0.2F);
        }
        if (m.equals("c2knead") && ticks == 92) { // (brushed: tufts of fur floating off as it's drawn)
            server.execute(() -> {
                if (brushed != null && brushed.isAlive()) server.overworld().broadcastEntityEvent(brushed, OiiaCatEntity.FUR_EVENT);
            });
        }
        if (ticks != 99) return;
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            switch (m) {
                case "c2flap" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: cat flaps at {}: locked {} / {}", spot,
                        lvl.getBlockState(FLAP.west(2)).getValue(CatFlapBlock.LOCKED), lvl.getBlockState(FLAP).getValue(CatFlapBlock.LOCKED));
                case "c2terr", "c2mist" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: terrariums at {}: {} / {} / {}, misted {}", spot,
                        lvl.getBlockState(DESERT).getValue(TerrariumBlock.PAIR), lvl.getBlockState(JUNGLE.south()).getValue(TerrariumBlock.PAIR),
                        lvl.getBlockState(POND.west()).getValue(TerrariumBlock.PAIR), lvl.getBlockState(DESERT).getValue(TerrariumBlock.MISTED));
                case "c2bowls" -> {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < 4; i++) {
                        if (lvl.getBlockEntity(BOWLS.east(i)) instanceof SmallTankBlockEntity b) sb.append(b.ornament()).append('x').append(b.pickles()).append(' ');
                    }
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: fishbowl ornaments at {}: {}", spot, sb);
                }
                default -> {}
            }
        });
    }

    private static final float SNOUT_GAP = 4.8F;

    /** A gecko held clinging to the glass at x, z (pixels of its tank's left block), facing it, turned on it this much. */
    private static void cling(TerrariumBlockEntity.Gecko g, float x, float z, float face, float wallYaw, float height) {
        g.x = g.px = g.tx = x;
        g.z = g.pz = g.tz = z;
        g.yaw = g.pyaw = g.face = face;
        g.stage = 2;
        g.cling = 1000;
        g.toWall = true;
        g.climb = g.pclimb = 1;
        g.height = g.pheight = g.top = height;
        g.wallYaw = wallYaw;
        g.reach = SNOUT_GAP - 0.25F;
        g.asleep = false;
        g.hunting = false;
    }
}
