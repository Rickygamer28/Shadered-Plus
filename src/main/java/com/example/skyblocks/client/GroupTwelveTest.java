package com.example.skyblocks.client;

import com.example.skyblocks.ModComponents;
import com.example.skyblocks.PhotoFrameBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * The render test's islands and photos upgrades (RenderTest): photo frames with a slideshow, captions on plates and a
 * glow (by day and by night), the new Haste and Breath magic circles (and what a greater circle gives now), and an
 * island scanner's sweep.
 */
final class GroupTwelveTest {
    private GroupTwelveTest() {}

    static final BlockPos ALBUM_FRAME = new BlockPos(2916, -59, 9), PHOTO_FRAME = new BlockPos(2920, -59, 9), SMALL_FRAME = new BlockPos(2923, -59, 9),
            HASTE = new BlockPos(2940, -60, 6), BREATH = new BlockPos(2952, -60, 6), SCANNER = new BlockPos(2970, -60, 8);
    private static final String[] MODES = {"g12frames", "g12circle", "g12scan"};
    private static String mode = "", lastWhere = "";

    static final String[] SCENE = {
            "forceload add 2910 -10 2990 20",
            "fill 2910 -61 -10 2990 -61 20 minecraft:smooth_stone", "fill 2910 -60 -10 2990 -45 20 minecraft:air",
            // a wall for the frames
            "fill 2912 -60 10 2926 -56 10 minecraft:stripped_oak_log[axis=x]",
            "setblock 2916 -59 9 skyblocks:photo_frame[size=medium,facing=north]", "setblock 2920 -59 9 skyblocks:photo_frame[size=large,facing=north]",
            "setblock 2923 -59 9 skyblocks:photo_frame[size=small,facing=north]",
            // a greater Haste circle (7 x 7) and a lesser Breath one (5 x 5)
            "fill 2937 -60 3 2943 -60 9 skyblocks:chalk_mark", "fill 2938 -60 4 2942 -60 8 minecraft:air", "setblock 2940 -60 6 skyblocks:chalk_rune[rune=7]",
            "fill 2950 -60 4 2954 -60 8 skyblocks:chalk_mark", "fill 2951 -60 5 2953 -60 7 minecraft:air", "setblock 2952 -60 6 skyblocks:chalk_rune[rune=8]",
            // an island scanner, with something to scan
            "setblock 2970 -60 8 skyblocks:island_scanner", "fill 2967 -60 10 2973 -58 12 minecraft:oak_leaves", "setblock 2970 -60 11 minecraft:oak_log",
    };

    static String setup(Minecraft mc, String where) {
        String[] w = where.split(" ");
        if (where.equals(lastWhere) && java.util.Arrays.asList(MODES).contains(w[0])) {
            return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
        }
        lastWhere = where;
        mode = "";
        MinecraftServer clear = mc.getSingleplayerServer();
        if (clear != null) { // (a magic circle's effects last a while now: none carried into the next spot - night vision, speed's wider view)
            clear.execute(() -> clear.getPlayerList().getPlayers().forEach(net.minecraft.world.entity.LivingEntity::removeAllEffects));
        }
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null && mode.equals("g12frames")) {
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                ItemStack album = PhotoTest.album(server);
                List<ItemStack> photos = album.get(ModComponents.ALBUM.get()).photos();
                if (lvl.getBlockEntity(ALBUM_FRAME) instanceof PhotoFrameBlockEntity f && f.album().isEmpty()) {
                    f.setFramed(true);
                    f.setAlbum(album); // (a slideshow)
                    f.setGlow(true);
                }
                if (lvl.getBlockEntity(PHOTO_FRAME) instanceof PhotoFrameBlockEntity f && f.photo() == null) {
                    f.setFramed(true);
                    f.setPhoto(photos.get(0).get(ModComponents.PHOTO.get()), com.example.skyblocks.PhotoItem.caption(photos.get(0)));
                }
                if (lvl.getBlockEntity(SMALL_FRAME) instanceof PhotoFrameBlockEntity f && f.photo() == null) {
                    f.setFramed(true);
                    f.setPhoto(photos.get(2).get(ModComponents.PHOTO.get()), com.example.skyblocks.PhotoItem.caption(photos.get(2)));
                    f.setGlow(true);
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
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            switch (m) {
                case "g12frames" -> {
                    if (ticks == 99 && lvl.getBlockEntity(ALBUM_FRAME) instanceof PhotoFrameBlockEntity f) {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: photo frames at {}: album {} glow {}", spot, !f.album().isEmpty(), f.glow());
                    }
                }
                case "g12circle" -> {
                    if (ticks == 99 && !server.getPlayerList().getPlayers().isEmpty()) {
                        var p = server.getPlayerList().getPlayers().get(0);
                        var haste = p.getEffect(net.minecraft.world.effect.MobEffects.DIG_SPEED);
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: magic circles at {}: haste {} for {} ticks; runes {} {}", spot,
                                haste == null ? -1 : haste.getAmplifier() + 1, haste == null ? 0 : haste.getDuration(),
                                lvl.getBlockState(HASTE).getValue(com.example.skyblocks.ChalkRuneBlock.ACTIVE), lvl.getBlockState(BREATH).getValue(com.example.skyblocks.ChalkRuneBlock.ACTIVE));
                    }
                }
                case "g12scan" -> {
                    if (ticks == 84) { // (as a scan just done: its sweep)
                        lvl.blockEvent(SCANNER, lvl.getBlockState(SCANNER).getBlock(), 1, 0);
                    }
                }
                default -> {}
            }
        });
    }
}
