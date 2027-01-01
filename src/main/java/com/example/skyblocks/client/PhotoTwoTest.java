package com.example.skyblocks.client;

import com.example.skyblocks.ModBlocks;
import com.example.skyblocks.ModComponents;
import com.example.skyblocks.PhotoBoothBlockEntity;
import com.example.skyblocks.PhotoFrameBlock;
import com.example.skyblocks.PhotoFrameBlockEntity;
import com.example.skyblocks.PhotoShapes;
import com.example.skyblocks.PhotoStore;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.TripodBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * The render test's second round of islands and photos (RenderTest): photos of every shape in frames, one still
 * developing; real photos taken - a tall one by flash in a dark room, a wide one in portrait focus - then shown in frames;
 * a photo booth's session (three spots long) and its strip framed; a tripod's time-lapse filling its album.
 */
final class PhotoTwoTest {
    private PhotoTwoTest() {}

    private static final String[] MODES = {"ph2frames", "ph2flash", "ph2focus", "ph2show", "ph2booth", "ph2booth2", "ph2booth3", "ph2lapse"};
    private static String mode = "";
    static final BlockPos BOOTH = new BlockPos(3730, -60, 6), STRIP_FRAME = new BlockPos(3732, -59, 6), TRIPOD = new BlockPos(3745, -60, 6);

    static final String[] SCENE = {
            "forceload add 3666 -12 3760 24",
            "fill 3666 -61 -12 3760 -61 24 minecraft:smooth_stone", "fill 3666 -60 -12 3760 -40 24 minecraft:air",
            // the frame wall, and the show wall
            "fill 3671 -60 10 3692 -55 10 minecraft:stone_bricks", "fill 3712 -60 10 3726 -55 10 minecraft:dark_oak_planks",
            // the dark room (closed all round), a few things in it at different distances
            "fill 3698 -61 -1 3708 -55 9 minecraft:stone", "fill 3699 -60 0 3707 -56 8 minecraft:air",
            "setblock 3701 -60 2 minecraft:red_wool", "setblock 3706 -60 3 minecraft:yellow_wool", "setblock 3700 -60 5 minecraft:lime_wool",
            "setblock 3705 -60 7 minecraft:light_blue_wool", "setblock 3703 -60 8 minecraft:white_wool", "setblock 3703 -59 8 minecraft:white_wool",
            // the portrait: something near, a row of things far behind
            "setblock 3690 -60 -4 minecraft:red_wool", "setblock 3690 -59 -4 minecraft:red_concrete", "setblock 3690 -58 -4 minecraft:pink_wool",
            "fill 3682 -60 -16 3698 -57 -16 minecraft:yellow_concrete", "fill 3683 -60 -15 3697 -60 -15 minecraft:blue_wool",
            "setblock 3686 -59 -15 minecraft:orange_wool", "setblock 3694 -59 -15 minecraft:magenta_wool",
            // the photo booth, and a wall beside it
            "setblock 3730 -60 6 skyblocks:photo_booth[facing=north,half=lower]", "setblock 3730 -59 6 skyblocks:photo_booth[facing=north,half=upper]",
            "fill 3732 -60 7 3733 -57 7 minecraft:white_concrete",
            // a tripod with a camera and an album (its time-lapse set going in setup)
            "setblock 3745 -60 6 skyblocks:tripod{camera:{id:\"skyblocks:camera\",count:1},album:{id:\"skyblocks:photo_album\",count:1},yaw:180.0f,pitch:10.0f}",
    };

    /** A test picture in a shape: a sky, a sun, hills (its own colours for each). */
    private static int[] picture(int shape, int variant) {
        int w = PhotoShapes.width(shape), h = PhotoShapes.height(shape);
        int[] rgb = new int[w * h];
        float[][] skies = {{0.55F, 0.78F, 1.0F}, {0.95F, 0.6F, 0.4F}, {0.3F, 0.35F, 0.7F}, {0.9F, 0.75F, 0.6F}};
        float[] sky = skies[variant % skies.length];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float t = y / (float) h;
                float r = sky[0] * (1 - 0.3F * t), g = sky[1] * (1 - 0.2F * t), b = sky[2];
                if (Math.hypot(x - w * 0.7, y - h * 0.25) < Math.min(w, h) * 0.08) {
                    r = 1.0F;
                    g = 0.9F;
                    b = 0.55F;
                }
                double hill = h * 0.62 + h * 0.06 * Math.sin(x * 6.0 / w + variant) + h * 0.03 * Math.sin(x * 17.0 / w);
                if (y > hill) {
                    r = 0.2F;
                    g = 0.45F + 0.2F * (float) ((y - hill) / h);
                    b = 0.22F;
                }
                rgb[y * w + x] = (int) (Math.min(1, r) * 255) << 16 | (int) (Math.min(1, g) * 255) << 8 | (int) (Math.min(1, b) * 255);
            }
        }
        return rgb;
    }

    private static ModComponents.Photo photo(MinecraftServer server, int shape, int variant, long printed) {
        int id = PhotoStore.get(server).add(PhotoCodec.encodeFull(picture(shape, variant), PhotoShapes.width(shape), PhotoShapes.height(shape)));
        return new ModComponents.Photo(id, "Test", 4, BlockPos.ZERO, "minecraft:overworld", 0, shape, printed);
    }

    /** A frame on the wall behind pos (facing north), holding photo, glowing if asked. */
    private static void frame(ServerLevel lvl, BlockPos pos, PhotoFrameBlock.Size size, ModComponents.Photo photo, String caption, boolean glow) {
        lvl.setBlock(pos, ModBlocks.PHOTO_FRAME.get().defaultBlockState().setValue(PhotoFrameBlock.FACING, Direction.NORTH).setValue(PhotoFrameBlock.STANDING, false)
                .setValue(PhotoFrameBlock.SIZE, size), 3);
        if (lvl.getBlockEntity(pos) instanceof PhotoFrameBlockEntity be) {
            be.setPhoto(photo, caption);
            be.setGlow(glow);
        }
    }

    /** The player's last photo of a shape, taken out of their inventory (developed: its printed time cleared), or null. */
    private static ModComponents.Photo takePhoto(ServerPlayer p, int shape) {
        for (int i = p.getInventory().getContainerSize() - 1; i >= 0; i--) {
            ItemStack s = p.getInventory().getItem(i);
            ModComponents.Photo ph = s.get(ModComponents.PHOTO.get());
            if (ph != null && ph.shape() == shape) {
                p.getInventory().removeItem(i, 1);
                return new ModComponents.Photo(ph.id(), ph.by(), ph.day(), ph.where(), ph.dim(), ph.filter(), ph.shape(), 0L);
            }
        }
        return null;
    }

    static String setup(Minecraft mc, String where) {
        if (!mode.isEmpty() && !where.startsWith("ph2")) mc.options.hideGui = true;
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
                switch (m) {
                    case "ph2frames" -> {
                        frame(lvl, new BlockPos(3673, -58, 9), PhotoFrameBlock.Size.MEDIUM, photo(server, PhotoShapes.CLASSIC, 0, 0), "Classic", false);
                        frame(lvl, new BlockPos(3677, -58, 9), PhotoFrameBlock.Size.MEDIUM, photo(server, PhotoShapes.WIDE, 1, 0), "Wide", false);
                        frame(lvl, new BlockPos(3681, -58, 9), PhotoFrameBlock.Size.MEDIUM, photo(server, PhotoShapes.TALL, 2, 0), "Tall", false);
                        frame(lvl, new BlockPos(3684, -58, 9), PhotoFrameBlock.Size.MEDIUM, photo(server, PhotoShapes.STRIP, 3, 0), "", false);
                        frame(lvl, new BlockPos(3687, -58, 9), PhotoFrameBlock.Size.SMALL, photo(server, PhotoShapes.CLASSIC, 1, lvl.getGameTime() + 40), "", false); // (developing at the shot)
                        frame(lvl, new BlockPos(3689, -58, 9), PhotoFrameBlock.Size.SMALL, photo(server, PhotoShapes.TALL, 0, 0), "", false);
                    }
                    case "ph2flash" -> {
                        run(server, "item replace entity @a weapon.mainhand with skyblocks:camera[skyblocks:camera_shape=2]");
                        run(server, "give @a minecraft:paper 32");
                    }
                    case "ph2focus" -> run(server, "item replace entity @a weapon.mainhand with skyblocks:camera[skyblocks:camera_shape=1,skyblocks:camera_focus=true]");
                    case "ph2show" -> {
                        if (p != null) {
                            ModComponents.Photo tall = takePhoto(p, PhotoShapes.TALL), wide = takePhoto(p, PhotoShapes.WIDE);
                            if (tall != null) frame(lvl, new BlockPos(3715, -58, 9), PhotoFrameBlock.Size.MEDIUM, tall, "By flash", true);
                            if (wide != null) frame(lvl, new BlockPos(3721, -58, 9), PhotoFrameBlock.Size.MEDIUM, wide, "Portrait focus", true);
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: photos taken: flash (tall) {}, focus (wide) {}", tall != null, wide != null);
                        }
                    }
                    case "ph2booth" -> {
                        run(server, "item replace entity @a weapon.mainhand with minecraft:air");
                        if (p != null && lvl.getBlockEntity(BOOTH) instanceof PhotoBoothBlockEntity be) be.start(p);
                    }
                    case "ph2lapse" -> {
                        if (p != null && lvl.getBlockEntity(TRIPOD) instanceof TripodBlockEntity t) t.cycleLapse(p);
                    }
                    default -> {}
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    private static void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput().withPermission(4), command);
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (mode.isEmpty() || server == null) {
            return;
        }
        String m = mode;
        if ((m.equals("ph2flash") || m.equals("ph2focus")) && ticks == 15) {
            CameraClient.take(); // (the camera in hand: a real photo of this view)
        }
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            ServerPlayer p = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
            if (m.equals("ph2booth3") && ticks == 80 && p != null) {
                ModComponents.Photo strip = takePhoto(p, PhotoShapes.STRIP);
                if (strip != null) frame(lvl, STRIP_FRAME, PhotoFrameBlock.Size.MEDIUM, strip, "", true);
                SkyBlocksMod.LOGGER.info("Shadered+ render test: photo booth strip at {}: printed {}", spot, strip != null);
            }
            if (m.equals("ph2lapse") && ticks == 99 && lvl.getBlockEntity(TRIPOD) instanceof TripodBlockEntity t) {
                SkyBlocksMod.LOGGER.info("Shadered+ render test: time-lapse at {}: every {} min, album holds {}", spot, t.lapse(),
                        com.example.skyblocks.AlbumItem.album(t.album()).photos().size());
            }
        });
    }
}
