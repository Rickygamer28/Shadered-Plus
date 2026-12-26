package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.TimeCrystalBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The render test's time crystal farm (RenderTest): a crystal with range, harvest and quiet shards over a field of wheat,
 * a chest beside it - the wheat sparkling as it grows, the ripe picked and planted again; its screen opened the real way,
 * with its area outlined.
 */
final class TimeTest {
    private TimeTest() {}

    static final BlockPos CRYSTAL = new BlockPos(2000, -60, 0), CHEST = new BlockPos(2001, -60, 0);
    private static String mode = "";

    /** Scene step "#timefarm": the field, the crystal and its shards, the chest. */
    static boolean special(MinecraftServer server, ServerLevel lvl, String[] a) {
        if (!a[0].equals("#timefarm")) {
            return false;
        }
        lvl.setBlock(CRYSTAL, com.example.skyblocks.ModBlocks.TIME_CRYSTAL.get().defaultBlockState(), 3);
        var rand = lvl.random;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                BlockPos ground = CRYSTAL.offset(dx, -1, dz);
                if ((dx == 0 && Math.abs(dz) == 2) || (dx == 0 && dz == 0)) {
                    lvl.setBlock(ground, Blocks.WATER.defaultBlockState(), 3);
                    continue;
                }
                if (dx == 1 && dz == 0) {
                    continue;
                }
                lvl.setBlock(ground, Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7), 3);
                lvl.setBlock(ground.above(), ((CropBlock) Blocks.WHEAT).getStateForAge(2 + rand.nextInt(6)), 3);
            }
        }
        lvl.setBlock(CHEST, Blocks.CHEST.defaultBlockState(), 3);
        if (lvl.getBlockEntity(CRYSTAL) instanceof TimeCrystalBlockEntity be) {
            be.setSpeed(3);
            be.setRadius(0);
            be.shards.setStackInSlot(0, new ItemStack(com.example.skyblocks.ModItems.TIME_SHARD_RANGE.get()));
            be.shards.setStackInSlot(1, new ItemStack(com.example.skyblocks.ModItems.TIME_SHARD_HARVEST.get()));
            be.shards.setStackInSlot(2, new ItemStack(com.example.skyblocks.ModItems.TIME_SHARD_QUIET.get()));
        }
        return true;
    }

    static String setup(Minecraft mc, String where) {
        mode = "";
        String[] w = where.split(" ");
        if (!w[0].equals("timefarm") && !w[0].equals("timefarmui")) {
            return where;
        }
        mode = w[0];
        mc.options.hideGui = mode.equals("timefarm");
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        if (mode.isEmpty() || mc.player == null || mc.gameMode == null) {
            return;
        }
        if (ticks == 20 && mode.equals("timefarmui")) {
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(CRYSTAL), Direction.UP, CRYSTAL, false));
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (ticks == 99 && server != null) {
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                int items = 0, ripe = 0, young = 0;
                if (lvl.getBlockEntity(CHEST) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
                    for (int i = 0; i < chest.getContainerSize(); i++) {
                        items += chest.getItem(i).getCount();
                    }
                }
                for (int dx = -5; dx <= 5; dx++) {
                    for (int dz = -5; dz <= 5; dz++) {
                        var s = lvl.getBlockState(CRYSTAL.offset(dx, 0, dz));
                        if (s.getBlock() instanceof CropBlock crop) {
                            if (crop.isMaxAge(s)) {
                                ripe++;
                            } else {
                                young++;
                            }
                        }
                    }
                }
                TimeCrystalBlockEntity be = lvl.getBlockEntity(CRYSTAL) instanceof TimeCrystalBlockEntity t ? t : null;
                SkyBlocksMod.LOGGER.info("Shadered+ render test: time farm at {}: chest holds {}, wheat ripe {} growing {}; crystal radius {} up {} quiet {} screen {}",
                        spot, items, ripe, young, be == null ? -1 : be.radius(), be == null ? -1 : be.up(), be != null && be.quiet(), mc.screen instanceof TimeCrystalScreen);
            });
        }
    }
}
