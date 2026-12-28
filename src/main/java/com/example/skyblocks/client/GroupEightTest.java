package com.example.skyblocks.client;

import com.example.skyblocks.BonsaiBlock;
import com.example.skyblocks.CardboardBoxBlock;
import com.example.skyblocks.CatBowlBlock;
import com.example.skyblocks.CatFlapBlock;
import com.example.skyblocks.CatTreeBlock;
import com.example.skyblocks.ModBlocks;
import com.example.skyblocks.ModEntities;
import com.example.skyblocks.ModItems;
import com.example.skyblocks.OiiaCatBlockEntity;
import com.example.skyblocks.OiiaCatEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.TerrariumBlock;
import com.example.skyblocks.ZenSandBlock;
import com.example.skyblocks.ZenStoneBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The render test's cats and cosy corner upgrades (RenderTest): the cat blocks' spin pace and dancing to music, a
 * plushie worn as a hat, the terrarium's pond, its cricket and its nights, a hopper filling a cat bowl, a dyed cat tree,
 * the cat flap's swing, a peephole in a box with a cat peeking out, zen sand's colours, mossy stones and a watered bonsai.
 */
final class GroupEightTest {
    private GroupEightTest() {}

    static final BlockPos DANCER = new BlockPos(2592, -60, 6), FAST = new BlockPos(2595, -60, 6), STAND = new BlockPos(2598, -60, 6),
            DESERT = new BlockPos(2604, -60, 6), JUNGLE = new BlockPos(2606, -60, 6), POND = new BlockPos(2608, -60, 6),
            TREE = new BlockPos(2614, -60, 6), BOWL = new BlockPos(2616, -60, 6), FLAP = new BlockPos(2618, -60, 6), BOX = new BlockPos(2620, -60, 5),
            SAND = new BlockPos(2623, -61, 4), STONE = new BlockPos(2626, -60, 5), BONSAI = new BlockPos(2628, -60, 5);
    private static final String[] MODES = {"g8cat", "g8terr", "g8night", "g8cosy", "g8box"};
    private static String mode = "", lastWhere = "";

    static final String[] SCENE = {
            "forceload add 2588 -10 2632 16",
            "fill 2588 -61 -10 2632 -61 16 minecraft:smooth_stone", "fill 2588 -60 -10 2632 -45 16 minecraft:air",
            // two cat blocks (one dancing, one fast on redstone), a stand wearing a plushie
            "setblock 2592 -60 6 skyblocks:oiia_cat[facing=north]", "setblock 2595 -60 6 skyblocks:oiia_cat[facing=north]",
            "setblock 2595 -60 7 minecraft:redstone_block",
            // three terrariums: desert, jungle, pond
            "setblock 2604 -60 6 skyblocks:terrarium[scene=0]", "setblock 2606 -60 6 skyblocks:terrarium[scene=1]", "setblock 2608 -60 6 skyblocks:terrarium[scene=2]",
            // a cat tree, a bowl under a hopper of fish, a cat flap in a wall, a box with a peephole
            "setblock 2614 -60 6 skyblocks:cat_tree[facing=north,half=lower]", "setblock 2614 -59 6 skyblocks:cat_tree[facing=north,half=upper]",
            "setblock 2616 -60 6 skyblocks:cat_bowl", "setblock 2616 -59 6 minecraft:hopper[facing=down]",
            "fill 2617 -60 6 2619 -58 6 minecraft:stone_bricks", "setblock 2618 -60 6 skyblocks:cat_flap[facing=north]",
            "setblock 2620 -60 5 skyblocks:cardboard_box",
            // zen sand (white, grey, red) with stones; a bonsai
            "fill 2622 -61 3 2627 -61 7 skyblocks:zen_sand[pattern=lines_x]", "setblock 2626 -60 5 skyblocks:zen_stone[facing=north,rocks=2]",
            "setblock 2628 -60 5 skyblocks:bonsai[facing=north]",
    };

    static boolean music() {
        return mode.equals("g8cat");
    }

    static Boolean terrariumNight() {
        return mode.equals("g8night") ? Boolean.TRUE : mode.equals("g8terr") ? Boolean.FALSE : null;
    }

    /** Right-click a block with this in hand, as a player would (the block's own code). */
    private static void use(ServerLevel lvl, ServerPlayer p, BlockPos pos, ItemStack stack, Direction face) {
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(pos.getCenter().relative(face, 0.5), face, pos, false);
        lvl.getBlockState(pos).useItemOn(p.getMainHandItem(), lvl, p, InteractionHand.MAIN_HAND, hit);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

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
        if (server != null && !server.getPlayerList().getPlayers().isEmpty()) {
            String m = mode;
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                ServerPlayer p = server.getPlayerList().getPlayers().get(0);
                switch (m) {
                    case "g8cat" -> {
                        use(lvl, p, DANCER, new ItemStack(Items.GLOWSTONE_DUST), Direction.NORTH); // (dancing to music)
                        use(lvl, p, FAST, new ItemStack(Items.CLOCK), Direction.NORTH); // (normal -> fast)
                        ArmorStand stand = new ArmorStand(EntityType.ARMOR_STAND, lvl);
                        stand.moveTo(STAND.getX() + 0.5, STAND.getY(), STAND.getZ() + 0.5, 180.0F, 0.0F);
                        stand.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.PLUSHIES.get(0).get()));
                        lvl.addFreshEntity(stand);
                    }
                    case "g8cosy" -> {
                        use(lvl, p, TREE, new ItemStack(Items.LIME_DYE), Direction.NORTH);
                        if (lvl.getBlockEntity(BOWL.above()) instanceof net.minecraft.world.level.block.entity.HopperBlockEntity hopper) {
                            hopper.setItem(0, new ItemStack(Items.COD, 3));
                        }
                        lvl.setBlock(FLAP, lvl.getBlockState(FLAP).setValue(CatFlapBlock.OPEN, true), 3);
                        use(lvl, p, BOX, new ItemStack(Items.SHEARS), Direction.NORTH);
                        use(lvl, p, SAND.offset(-1, 0, 0), new ItemStack(Items.GRAVEL), Direction.UP);
                        use(lvl, p, SAND.offset(-1, 0, 1), new ItemStack(Items.GRAVEL), Direction.UP);
                        use(lvl, p, SAND.offset(3, 0, 0), new ItemStack(Items.RED_SAND), Direction.UP);
                        use(lvl, p, SAND.offset(3, 0, 1), new ItemStack(Items.RED_SAND), Direction.UP);
                        ((ZenStoneBlock) ModBlocks.ZEN_STONE.get()).performBonemeal(lvl, lvl.random, STONE, lvl.getBlockState(STONE));
                        ((ZenStoneBlock) ModBlocks.ZEN_STONE.get()).performBonemeal(lvl, lvl.random, STONE, lvl.getBlockState(STONE));
                        use(lvl, p, BONSAI, new ItemStack(Items.OAK_SAPLING), Direction.UP);
                        use(lvl, p, BONSAI, new ItemStack(Items.WATER_BUCKET), Direction.UP);
                    }
                    case "g8box" -> {
                        use(lvl, p, BOX, new ItemStack(Items.SHEARS), Direction.NORTH);
                        OiiaCatEntity cat = ModEntities.OIIA_CAT.get().create(lvl);
                        if (cat != null) {
                            cat.moveTo(BOX.getX() + 0.5, BOX.getY() + 1 / 16.0, BOX.getZ() + 0.5, 180.0F, 0.0F);
                            cat.setYHeadRot(180.0F);
                            cat.setYBodyRot(180.0F);
                            cat.setNoAi(true);
                            lvl.addFreshEntity(cat);
                            cat.testMood(OiiaCatEntity.BOXED);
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
        if (m.equals("g8cosy") && ticks == 70 && mc.level != null && mc.level.getBlockEntity(FLAP) instanceof com.example.skyblocks.CatFlapBlockEntity f) {
            SkyBlocksMod.LOGGER.info("Shadered+ render test: cat flap at {} (open): client open {}, last seen {}, angle {}", spot,
                    mc.level.getBlockState(FLAP).getValue(CatFlapBlock.OPEN), f.lastOpen, CatFlapRenderer.angleAt(f, System.nanoTime()));
        }
        if (m.equals("g8cosy") && ticks == 85) { // (the flap let go: swinging back as it's drawn)
            server.execute(() -> server.overworld().setBlock(FLAP, server.overworld().getBlockState(FLAP).setValue(CatFlapBlock.OPEN, false), 3));
        }
        if (m.equals("g8terr") && ticks == 94) { // (a cricket let in for the pond's geckos, late: still about as it's drawn)
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayers().get(0);
                use(server.overworld(), p, POND, new ItemStack(Items.SPIDER_EYE), Direction.NORTH);
            });
        }
        if (ticks != 99) return;
        String client = m.equals("g8terr") && mc.level != null && mc.level.getBlockEntity(POND) instanceof com.example.skyblocks.TerrariumBlockEntity t
                ? "cricket " + t.cricket + " at " + t.cx + "," + t.cz : "";
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            switch (m) {
                case "g8cat" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: cat blocks at {}: dancer dance {}, fast speed {}; hat {}", spot,
                        lvl.getBlockEntity(DANCER) instanceof OiiaCatBlockEntity a && a.dance(), lvl.getBlockEntity(FAST) instanceof OiiaCatBlockEntity b ? b.speed() : -1,
                        lvl.getEntitiesOfClass(ArmorStand.class, new net.minecraft.world.phys.AABB(STAND).inflate(1)).stream().map(s -> s.getItemBySlot(EquipmentSlot.HEAD).getItem().toString()).toList());
                case "g8terr", "g8night" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: terrariums at {}: pond scene {} {}", spot,
                        lvl.getBlockState(POND).getValue(TerrariumBlock.SCENE), client);
                case "g8cosy" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: cosy at {}: tree carpet {}, bowl food {}, box hole {}, sand {} {}, moss {}, bonsai wet {} kind {}", spot,
                        lvl.getBlockState(TREE).getValue(CatTreeBlock.CARPET), lvl.getBlockState(BOWL).getValue(CatBowlBlock.FOOD),
                        lvl.getBlockState(BOX).getValue(CardboardBoxBlock.HOLE), lvl.getBlockState(SAND.offset(-1, 0, 0)).getValue(ZenSandBlock.COLOUR),
                        lvl.getBlockState(SAND.offset(3, 0, 0)).getValue(ZenSandBlock.COLOUR), lvl.getBlockState(STONE).getValue(ZenStoneBlock.MOSS),
                        lvl.getBlockState(BONSAI).getValue(BonsaiBlock.WET), lvl.getBlockState(BONSAI).getValue(BonsaiBlock.KIND));
                case "g8box" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: box at {}: hole {}", spot, lvl.getBlockState(BOX).getValue(CardboardBoxBlock.HOLE));
                default -> {}
            }
        });
    }
}
