package com.example.skyblocks.client;

import com.example.skyblocks.KoiPondBlockEntity;
import com.example.skyblocks.ModBlocks;
import com.example.skyblocks.ModEntities;
import com.example.skyblocks.OiiaCatEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.TerrariumBlock;
import com.example.skyblocks.TerrariumBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The render test's second round of gardens and pets (RenderTest): garden lanterns (lit, snowed on, out; moths at
 * night), footprints across raked zen sand, a hot spring that's melted the snow round it, a cat basking in the sun and
 * one posing for the camera, a terrarium's clutch of eggs and its hatchlings (one clinging to the glass), a songbird
 * on a bonsai, and koi coming over to someone they know.
 */
final class GardenTwoTest {
    private GardenTwoTest() {}

    private static final String[] MODES = {"gd2lantern", "gd2sand", "gd2spring", "gd2cat", "gd2gecko", "gd2gecko2", "gd2bird", "gd2koi"};
    private static String mode = "";
    static final BlockPos TANK = new BlockPos(3830, -60, 4), BONSAI = new BlockPos(3842, -60, 4), POND = new BlockPos(3852, -61, 3);

    static final String[] SCENE = {
            "forceload add 3778 -12 3862 24",
            "fill 3778 -61 -12 3862 -61 24 minecraft:smooth_stone", "fill 3778 -60 -12 3862 -40 24 minecraft:air",
            // garden lanterns before a dark wall: lit, lit and snowed on, out
            "fill 3782 -60 7 3790 -57 7 minecraft:dark_oak_planks",
            "setblock 3784 -60 4 skyblocks:garden_lantern[mode=on,lit=true]", "setblock 3786 -60 4 skyblocks:garden_lantern[mode=on,lit=true,snowy=true,facing=east]",
            "setblock 3788 -60 4 skyblocks:garden_lantern[mode=off,lit=false]", "fillbiome 3785 -64 3 3787 -50 5 minecraft:snowy_plains", // (cold: its snow stays)
            // raked zen sand (footprints walked across it in setup)
            "fill 3794 -61 2 3800 -61 6 skyblocks:zen_sand[pattern=lines_x]",
            // a hot spring in the snow (it melts in setup)
            "fill 3802 -60 -1 3813 -60 8 minecraft:snow[layers=2]", "fill 3807 -61 3 3808 -61 4 skyblocks:hot_spring", "fill 3807 -60 3 3808 -60 4 minecraft:air",
            // a sunny spot with glass over it, for the cats
            "fill 3816 -57 1 3824 -57 6 minecraft:glass",
            // a bonsai, grown
            "setblock 3842 -60 4 skyblocks:bonsai[kind=oak,age=4,style=round]",
            // a koi pond
            "fill 3852 -61 3 3854 -61 5 skyblocks:koi_pond",
    };

    static String setup(Minecraft mc, String where) {
        mode = "";
        CameraClient.posingCat = -1;
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        if (mode.equals("gd2bird")) BonsaiBird.testNow = true;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            String m = mode;
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                ServerPlayer p = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
                long now = lvl.getGameTime();
                switch (m) {
                    case "gd2sand" -> { // (someone walking across: an armour stand moved step by step over it)
                        var walker = net.minecraft.world.entity.EntityType.ARMOR_STAND.create(lvl);
                        if (walker != null) {
                            for (int z = 2; z <= 6; z++) {
                                BlockPos at = new BlockPos(3797, -61, z);
                                walker.setPos(3797.5, -60, z + 0.5);
                                walker.xo = 3797.5;
                                walker.zo = z + 0.2;
                                BlockState st = lvl.getBlockState(at);
                                st.getBlock().stepOn(lvl, at, st, walker);
                            }
                        }
                        BlockState after = lvl.getBlockState(new BlockPos(3797, -61, 4));
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: zen sand walked on: {}", after);
                    }
                    case "gd2spring" -> {
                        for (BlockPos sp : BlockPos.betweenClosed(3807, -61, 3, 3808, -61, 4)) {
                            BlockState st = lvl.getBlockState(sp);
                            for (int i = 0; i < 2; i++) st.randomTick(lvl, sp.immutable(), lvl.random);
                        }
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: hot spring melted the snow: near {}, far {}", lvl.getBlockState(new BlockPos(3805, -60, 3)),
                                lvl.getBlockState(new BlockPos(3802, -60, 3)));
                    }
                    case "gd2cat" -> {
                        cat(lvl, 3818.5, 3.5, 60.0F, 0, OiiaCatEntity.LOUNGING);
                        cat(lvl, 3820.5, 4.2, -30.0F, 3, OiiaCatEntity.BELLY);
                        cat(lvl, 3822.5, 3.0, 180.0F, 1, OiiaCatEntity.POSING); // (as looked at through a camera)
                    }
                    case "gd2gecko", "gd2gecko2" -> {
                        tank(lvl);
                        if (lvl.getBlockEntity(TANK) instanceof TerrariumBlockEntity t) {
                            t.young = m.equals("gd2gecko") ? new long[] {now - TerrariumBlockEntity.GROW / 2} : new long[] {now - 100, now - TerrariumBlockEntity.GROW / 5};
                            t.lay(Math.max(1, now - (long) (TerrariumBlockEntity.HATCH * 0.95)), 9.0F, 8.5F);
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: terrarium: {} geckos, eggs laid {}", t.count(), t.laidAt >= 0);
                        }
                    }
                    case "gd2koi" -> {
                        if (p != null && lvl.getBlockEntity(POND.offset(1, 0, 0)) instanceof KoiPondBlockEntity be) {
                            be.fed(p.getUUID(), now - 4000);
                            be.fed(p.getUUID(), now - 2500);
                            be.fed(p.getUUID(), now);
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: koi know the player: {}", be.knows(p.getUUID(), now));
                        }
                    }
                    default -> {}
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    private static OiiaCatEntity cat(ServerLevel lvl, double x, double z, float yaw, int coat, byte mood) {
        lvl.getEntitiesOfClass(OiiaCatEntity.class, new net.minecraft.world.phys.AABB(x - 0.4, -61, z - 0.4, x + 0.4, -58, z + 0.4)).forEach(c -> c.discard());
        OiiaCatEntity cat = ModEntities.OIIA_CAT.get().create(lvl);
        if (cat == null) return null;
        cat.moveTo(x, -60, z, yaw, 0.0F);
        cat.setYHeadRot(yaw);
        cat.setYBodyRot(yaw);
        cat.setNoAi(true);
        cat.setCoat(coat);
        lvl.addFreshEntity(cat);
        cat.testMood(mood);
        return cat;
    }

    /** A two-block desert tank facing south (its left half, then its right, as placing one does). */
    private static void tank(ServerLevel lvl) {
        if (lvl.getBlockState(TANK).getBlock() instanceof TerrariumBlock) return;
        Direction facing = Direction.SOUTH;
        var state = ModBlocks.TERRARIUM.get().defaultBlockState().setValue(TerrariumBlock.SCENE, 0).setValue(TerrariumBlock.FACING, facing);
        BlockPos right = TANK.relative(facing.getCounterClockWise());
        lvl.setBlock(TANK, state.setValue(TerrariumBlock.PAIR, TerrariumBlock.Pair.LEFT).setValue(TerrariumBlock.side(facing.getCounterClockWise()), true), 3);
        lvl.setBlock(right, state.setValue(TerrariumBlock.PAIR, TerrariumBlock.Pair.RIGHT).setValue(TerrariumBlock.side(facing.getClockWise()), true), 3);
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        if (mode.isEmpty()) return;
        if (mode.equals("gd2gecko2") && ticks >= 60 && mc.level != null && mc.level.getBlockEntity(TANK) instanceof TerrariumBlockEntity t && t.count() >= 3) {
            // a hatchling held on the north pane (seen through it), its belly as close to the glass as its size has it
            TerrariumBlockEntity.Gecko g = t.geckos[2];
            float stand = 4.5F * g.size + 0.3F;
            g.x = g.px = g.tx = 20.0F;
            g.z = g.pz = g.tz = 1.5F + stand;
            g.yaw = g.pyaw = g.face = Mth.PI;
            g.stage = 2;
            g.cling = 1000;
            g.toWall = true;
            g.climb = g.pclimb = 1;
            g.height = g.pheight = g.top = 0.5F;
            g.wallYaw = 0.5F;
            g.reach = stand - 0.25F;
            g.asleep = false;
            g.hunting = false;
        }
        if (ticks == 99 && mode.equals("gd2cat") && mc.level != null) {
            for (OiiaCatEntity c : mc.level.getEntitiesOfClass(OiiaCatEntity.class, new net.minecraft.world.phys.AABB(3815, -62, 0, 3826, -57, 8))) {
                SkyBlocksMod.LOGGER.info("Shadered+ render test: cat at {} {}: mood {}, on ground {}, sitting {}, yaw {}, moved {}", c.getX(), c.getZ(), c.mood(),
                        c.onGround(), c.isInSittingPose(), c.getYRot(), c.getY() - c.yo);
            }
        }
        if (ticks == 99 && mode.equals("gd2koi")) {
            SkyBlocksMod.LOGGER.info("Shadered+ render test: koi greeting at {}: {}", spot, KoiPondRenderer.FOOD.busy(
                    KoiPondRenderer.pond(mc.level, POND, ModBlocks.KOI_POND.get()).anchor()));
        }
        if (ticks == 99 && mode.equals("gd2bird")) {
            SkyBlocksMod.LOGGER.info("Shadered+ render test: bonsai bird at {}: about {}", spot,
                    mc.level != null && mc.level.getBlockEntity(BONSAI) instanceof com.example.skyblocks.BonsaiBlockEntity b && BonsaiBird.about(b));
        }
    }
}
