package com.example.skyblocks.client;

import com.example.skyblocks.ModComponents;
import com.example.skyblocks.PhotoStore;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.TripodBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The render test's photo spots (RenderTest): a tripod and an album on a lectern; the viewfinder with a filter and zoom;
 * a photo taken by hand and one by the tripod's timer (both written out as pictures of their own, to see them); the album
 * open (and a photo big); the lectern's album opened the real way; the tripod's screen.
 */
final class PhotoTest {
    private PhotoTest() {}

    static final BlockPos TRIPOD = new BlockPos(1900, -60, 0), LECTERN = new BlockPos(1902, -60, 0);
    private static final List<Integer> IDS = new ArrayList<>();
    private static String mode = "";
    private static int filter;
    private static float zoom = 1.0F;

    /** Scene steps: "#tripod x y z yaw pitch filter", "#albumlectern x y z facing". */
    static boolean special(MinecraftServer server, ServerLevel lvl, String[] a) {
        if (a[0].equals("#tripod")) {
            BlockPos pos = new BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
            lvl.setBlock(pos, com.example.skyblocks.ModBlocks.TRIPOD.get().defaultBlockState(), 3);
            if (lvl.getBlockEntity(pos) instanceof TripodBlockEntity be) {
                ItemStack camera = new ItemStack(com.example.skyblocks.ModItems.CAMERA.get());
                camera.set(ModComponents.CAMERA_FILTER.get(), Integer.parseInt(a[6]));
                be.mount(camera, Float.parseFloat(a[4]), Float.parseFloat(a[5]));
                be.setSeconds(3);
            }
            return true;
        }
        if (a[0].equals("#albumlectern")) {
            BlockPos pos = new BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
            lvl.setBlock(pos, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.byName(a[4])), 3);
            if (lvl.getBlockEntity(pos) instanceof LecternBlockEntity lectern) {
                lectern.setBook(album(server));
                LecternBlock.resetBookState(null, lvl, pos, lvl.getBlockState(pos), true);
            }
            return true;
        }
        return false;
    }

    /** An album of six test photos (four pictures, captions on some). */
    private static ItemStack album(MinecraftServer server) {
        if (IDS.isEmpty()) {
            for (int v = 0; v < 6; v++) {
                IDS.add(PhotoStore.get(server).add(PhotoCodec.encodeFull(picture(v), PhotoStore.W, PhotoStore.H)));
            }
        }
        String[] captions = {"Sunset over the lake", "", "The first island", "Night fishing", "", "Home"};
        int[] filters = {0, 2, 0, 5, 3, 4};
        List<ItemStack> photos = new ArrayList<>();
        for (int i = 0; i < IDS.size(); i++) {
            ItemStack p = new ItemStack(com.example.skyblocks.ModItems.PHOTO.get());
            p.set(ModComponents.PHOTO.get(), new ModComponents.Photo(IDS.get(i), "Test", 3 + i, new BlockPos(120 + i * 7, 64, -40 + i), "minecraft:overworld", filters[i]));
            com.example.skyblocks.PhotoItem.setCaption(p, captions[i]);
            photos.add(p);
        }
        ItemStack album = new ItemStack(com.example.skyblocks.ModItems.PHOTO_ALBUM.get());
        album.set(ModComponents.ALBUM.get(), new ModComponents.Album(photos));
        return album;
    }

    /** A test picture: sky, sun, hills, a lake; each variant its own time of day, then through a filter. */
    private static int[] picture(int variant) {
        int w = PhotoStore.W, h = PhotoStore.H;
        int[] rgb = new int[w * h];
        float[][] skies = {{0.95F, 0.55F, 0.35F}, {0.45F, 0.65F, 0.95F}, {0.55F, 0.80F, 1.0F}, {0.10F, 0.12F, 0.30F}, {0.85F, 0.70F, 0.55F}, {0.50F, 0.75F, 0.95F}};
        float[] sky = skies[variant % skies.length];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float t = y / (float) h;
                float r = sky[0] * (1.0F - 0.3F * t), g = sky[1] * (1.0F - 0.2F * t), b = sky[2];
                double sun = Math.hypot(x - (100 + variant * 40), y - 80);
                if (sun < 26) {
                    r = 1.0F;
                    g = variant == 3 ? 1.0F : 0.88F;
                    b = variant == 3 ? 0.9F : 0.5F;
                }
                double hill = h * 0.62 + 22 * Math.sin(x * 0.02 + variant) + 12 * Math.sin(x * 0.055 + 1);
                if (y > hill) {
                    r = 0.2F + 0.05F * (float) Math.sin(x * 0.1);
                    g = 0.45F + 0.15F * (float) ((y - hill) / h);
                    b = 0.22F;
                }
                if (y > h * 0.84) {
                    r = 0.22F;
                    g = 0.45F;
                    b = 0.7F + 0.05F * (float) Math.sin(x * 0.2 + y);
                }
                rgb[y * w + x] = (int) (Math.min(1.0F, r) * 255) << 16 | (int) (Math.min(1.0F, g) * 255) << 8 | (int) (Math.min(1.0F, b) * 255);
            }
        }
        com.example.skyblocks.PhotoFilters.apply(rgb, w, h, new int[] {0, 2, 0, 5, 3, 4}[variant % 6]);
        return rgb;
    }

    /** A spot's photo prefix read (and its own state set up); the rest of it back. */
    static String setup(Minecraft mc, String where) {
        // (the last spot's: undone)
        if (mode.equals("viewfinder") && mc.player != null) {
            mc.player.stopUsingItem();
            mc.options.keyUse.setDown(false);
        }
        if (mc.screen instanceof AlbumScreen || mc.screen instanceof TripodScreen) {
            mc.setScreen(null);
        }
        mode = "";
        dumped = false;
        waited = 0;
        String[] w = where.split(" ");
        switch (w[0]) {
            case "viewfinder", "handshot" -> {
                mode = w[0];
                filter = Integer.parseInt(w[1]);
                int skip = 2;
                if (mode.equals("viewfinder")) {
                    zoom = Float.parseFloat(w[2]);
                    skip = 3;
                }
                give(mc, "skyblocks:camera[skyblocks:camera_filter=" + filter + "]");
                mc.options.hideGui = mode.equals("handshot");
                if (mode.equals("viewfinder")) {
                    mc.options.hideGui = false;
                }
                return String.join(" ", java.util.Arrays.copyOfRange(w, skip, w.length));
            }
            case "album", "albumbig", "lecternview", "tripodui", "tripodshot" -> {
                mode = w[0];
                if (mode.startsWith("album") && mc.getSingleplayerServer() != null) {
                    MinecraftServer server = mc.getSingleplayerServer();
                    server.execute(() -> server.getPlayerList().getPlayers().get(0).setItemInHand(InteractionHand.MAIN_HAND, album(server)));
                } else if (mc.getSingleplayerServer() != null) {
                    MinecraftServer server = mc.getSingleplayerServer();
                    server.execute(() -> server.getPlayerList().getPlayers().get(0).setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
                }
                if (mode.equals("tripodshot")) {
                    run(mc, "give @a minecraft:paper 16");
                }
                mc.options.hideGui = mode.equals("tripodshot");
                return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
            }
            default -> {
                return where;
            }
        }
    }

    private static void give(Minecraft mc, String item) {
        run(mc, "item replace entity @a weapon.mainhand with " + item);
        run(mc, "give @a minecraft:paper 16");
    }

    private static void run(Minecraft mc, String command) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command));
        }
    }

    private static volatile boolean dumped;
    private static int lastTripod;
    private static int waited;

    /** Whether the spot waits a while longer (its photo not in yet: frames come slowly with a shader pack). */
    static boolean hold(int ticks) {
        if (ticks != 99 || !(mode.equals("tripodshot") || mode.equals("handshot")) || dumped || waited >= 400) {
            return false;
        }
        waited++;
        return true;
    }

    /** Each tick of the spot (1 to 100: the screenshot's at 100). */
    static void tick(Minecraft mc, int ticks, int spot, String tag) {
        if (mode.isEmpty() || mc.player == null || mc.gameMode == null) {
            return;
        }
        switch (mode) {
            case "viewfinder" -> {
                if (ticks >= 20) {
                    mc.options.keyUse.setDown(true); // (right-click held: looking through it)
                    CameraClient.testZoom(zoom);
                }
                if (ticks == 99) {
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: viewfinder at {}: looking through {} zoom {} filter {}", spot, CameraClient.viewing(), zoom, filter);
                }
            }
            case "handshot" -> {
                if (ticks == 30) {
                    CameraClient.take();
                }
                if (ticks == 95 || (ticks == 99 && !dumped && waited % 20 == 0)) {
                    dump(mc, spot, tag, "hand", null);
                }
            }
            case "tripodshot" -> {
                if (ticks == 10 && mc.getSingleplayerServer() != null) {
                    MinecraftServer server = mc.getSingleplayerServer();
                    server.execute(() -> {
                        ServerPlayer p = server.getPlayerList().getPlayers().get(0);
                        if (server.overworld().getBlockEntity(TRIPOD) instanceof TripodBlockEntity be) {
                            be.setSeconds(3);
                            be.start(p);
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: tripod started at {}", spot);
                        }
                    });
                }
                if (ticks == 95 || (ticks == 99 && !dumped && waited % 20 == 0)) {
                    dump(mc, spot, tag, "tripod", TRIPOD);
                }
            }
            case "album", "albumbig" -> {
                if (ticks == 20) {
                    ClientAccess.openAlbum(InteractionHand.MAIN_HAND);
                }
                if (ticks == 25 && mode.equals("albumbig") && mc.screen instanceof AlbumScreen album) {
                    album.testBig(2);
                }
                if (ticks == 99) {
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: album at {}: open {}", spot, mc.screen instanceof AlbumScreen);
                }
            }
            case "lecternview" -> {
                if (ticks == 20) {
                    var r = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(LECTERN).add(0, 0.4, 0), Direction.UP, LECTERN, false));
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: lectern used at {}: {}", spot, r);
                }
                if (ticks == 99) {
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: lectern album at {}: open {}", spot, mc.screen instanceof AlbumScreen);
                }
            }
            case "tripodui" -> {
                // (sneaking a few ticks first, so the server knows it too - as it would)
                if (ticks >= 14 && ticks <= 22) {
                    mc.options.keyShift.setDown(true);
                }
                if (ticks == 20) {
                    var r = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(TRIPOD), Direction.UP, TRIPOD, false));
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: tripod used (sneaking) at {}: {} screen {}", spot, r, mc.screen instanceof TripodScreen);
                }
                if (ticks == 23) {
                    mc.options.keyShift.setDown(false);
                }
                if (ticks == 99) {
                    boolean counting = mc.level != null && mc.level.getBlockEntity(TRIPOD) instanceof TripodBlockEntity be && be.counting();
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: tripod screen at {}: open {}, counting {}", spot, mc.screen instanceof TripodScreen, counting);
                }
            }
            default -> {
            }
        }
    }

    /** The newest photo in the player's inventory (from the tripod at {@code from}, or by hand), written out to look at. */
    private static void dump(Minecraft mc, int spot, String tag, String kind, BlockPos from) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        java.io.File dir = new java.io.File(mc.gameDirectory, "screenshots");
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayers().get(0);
            ModComponents.Photo best = null;
            for (ItemStack s : p.getInventory().items) {
                ModComponents.Photo ph = s.get(ModComponents.PHOTO.get());
                if (ph != null && (from == null ? !ph.dim().isEmpty() && !ph.where().equals(TRIPOD) : ph.where().equals(from)) && (best == null || ph.id() > best.id())) {
                    best = ph;
                }
            }
            if (best == null || (from != null && best.id() <= lastTripod)) {
                SkyBlocksMod.LOGGER.info("Shadered+ render test: {} photo at {}: none printed yet", kind, spot);
                return;
            }
            dumped = true;
            if (from != null) {
                lastTripod = best.id();
            }
            List<Component> lines = new ArrayList<>();
            com.example.skyblocks.PhotoItem.details(best, lines);
            SkyBlocksMod.LOGGER.info("Shadered+ render test: {} photo at {}: id {} filter {} - {}", kind, spot, best.id(), best.filter(),
                    lines.stream().map(Component::getString).toList());
            byte[] data = PhotoStore.get(server).get(best.id());
            PhotoCodec.Picture pic = data == null ? null : PhotoCodec.decode(data);
            if (pic == null) {
                return;
            }
            try (com.mojang.blaze3d.platform.NativeImage img = new com.mojang.blaze3d.platform.NativeImage(pic.w(), pic.h(), false)) {
                for (int y = 0; y < pic.h(); y++) {
                    for (int x = 0; x < pic.w(); x++) {
                        int c = pic.rgb()[y * pic.w() + x];
                        img.setPixelRGBA(x, y, 0xFF000000 | (c & 255) << 16 | (c >> 8 & 255) << 8 | (c >> 16 & 255));
                    }
                }
                img.writeToFile(new java.io.File(dir, "rendertest_" + tag + "_" + spot + "_" + kind + "photo.png"));
            } catch (Exception e) {
                SkyBlocksMod.LOGGER.warn("Shadered+ render test: couldn't write the {} photo", kind, e);
            }
        });
    }
}
