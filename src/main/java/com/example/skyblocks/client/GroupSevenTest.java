package com.example.skyblocks.client;

import com.example.skyblocks.ChairSeatEntity;
import com.example.skyblocks.ClawMachineBlock;
import com.example.skyblocks.GamingChairBlock;
import com.example.skyblocks.GamingGearBlockEntity;
import com.example.skyblocks.HologramBlockEntity;
import com.example.skyblocks.HologramProjectorBlock;
import com.example.skyblocks.ModEntities;
import com.example.skyblocks.ProjectorScreenBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.TelevisionBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The render test's screens and games upgrades (RenderTest): a television's ambient glow, a projector hung from the
 * ceiling with its screen rolling down, a big screen showing a television, the arcade's marquee bulbs, the claw
 * machine's lights and settings, a trophy's glint, the gaming PC's lighting, holograms' motion and a player's by name,
 * and a gaming chair swivelled round under its sitter. Its own corner of the world is built by the scene's lines.
 */
final class GroupSevenTest {
    private GroupSevenTest() {}

    private static final String VIDEO = "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_1MB.mp4";
    static final BlockPos TV = new BlockPos(2514, -59, 5), PROJECTOR = new BlockPos(2525, -54, 4), SCREEN = new BlockPos(2528, -54, 13),
            BIG_TV = new BlockPos(2546, -60, 6), CLAW = new BlockPos(2555, -60, 6), PC = new BlockPos(2560, -60, 6),
            HOLO_ITEM = new BlockPos(2566, -60, 6), HOLO_PLAYER = new BlockPos(2568, -60, 6), CHAIR = new BlockPos(2575, -60, 6);
    private static final String[] MODES = {"g7tv", "g7proj", "g7big", "g7arcade", "g7holo", "g7chair"};
    private static String mode = "", lastWhere = "";

    static final String[] SCENE = {
            "forceload add 2508 -10 2582 16",
            "fill 2508 -61 -10 2582 -61 16 minecraft:smooth_stone", "fill 2508 -60 -10 2582 -45 16 minecraft:air",
            // a television wall against a wall
            "fill 2509 -60 6 2517 -54 6 minecraft:light_gray_concrete", "fill 2512 -59 5 2514 -58 5 skyblocks:television[facing=north]",
            // a room: a projector hung from its ceiling, a screen high on its far wall
            "fill 2519 -60 14 2533 -51 14 minecraft:white_concrete", "fill 2519 -53 2 2533 -53 13 minecraft:dark_oak_planks",
            "fill 2523 -54 13 2528 -54 13 skyblocks:projector_screen[facing=north]",
            "setblock 2525 -54 4 skyblocks:projector[facing=south,hanging=true]",
            // a big screen showing the television beside it
            "fill 2540 -60 6 2543 -58 6 skyblocks:big_screen[facing=north,source=1]", "setblock 2546 -60 6 skyblocks:television[facing=north]",
            // an arcade, a claw machine (easy, free), a trophy, a gaming PC lit red
            "setblock 2552 -60 6 skyblocks:arcade[facing=north,half=lower]", "setblock 2552 -59 6 skyblocks:arcade[facing=north,half=upper]",
            "setblock 2555 -60 6 skyblocks:claw_machine[facing=north,half=lower,grip=0,price=0]",
            "setblock 2555 -59 6 skyblocks:claw_machine[facing=north,half=upper,grip=0,price=0]",
            "setblock 2558 -60 6 minecraft:polished_andesite", "setblock 2558 -59 6 skyblocks:trophy[facing=north]",
            "data merge block 2558 -59 6 {name:\"Ricky\",game:\"SNAKE\",score:4200}",
            "setblock 2560 -60 6 skyblocks:gaming_pc[facing=north]", "data merge block 2560 -60 6 {light_mode:3,light_colour:16711680}",
            // holograms: an item held still, a player by name facing whoever is nearest
            "setblock 2566 -60 6 skyblocks:hologram_projector[motion=2]", "setblock 2568 -60 6 skyblocks:hologram_projector[motion=3]",
            // two gaming chairs: one sat in (swivelled), one empty
            "setblock 2575 -60 6 skyblocks:gaming_chair[facing=north,colour=1]", "setblock 2577 -60 6 skyblocks:gaming_chair[facing=north,colour=1]",
    };

    static boolean arcadeFlash() {
        return false;
    }

    static boolean clawWon() {
        return mode.equals("g7arcade");
    }

    static boolean trophyShine() {
        return mode.equals("g7arcade");
    }

    static boolean screenDown(BlockPos pos) {
        return false;
    }

    private static void play(ServerLevel lvl, BlockPos pos) {
        // (playing from now - not from long ago, ended)
        if (lvl.getBlockEntity(com.example.skyblocks.TelevisionBlock.anchor(lvl, pos)) instanceof TelevisionBlockEntity tv) { // (a wall's: its first's)
            net.minecraft.nbt.CompoundTag tag = tv.saveWithoutMetadata(lvl.registryAccess());
            tag.putString("source", VIDEO);
            tag.putLong("start", lvl.getGameTime());
            tv.loadWithComponents(tag, lvl.registryAccess());
            tv.setChanged();
            lvl.sendBlockUpdated(tv.getBlockPos(), tv.getBlockState(), tv.getBlockState(), 3);
        }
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
                    case "g7tv" -> play(lvl, TV);
                    case "g7proj" -> play(lvl, PROJECTOR);
                    case "g7big" -> play(lvl, BIG_TV);
                    case "g7holo" -> {
                        if (lvl.getBlockEntity(HOLO_ITEM) instanceof HologramBlockEntity h) h.setShown(new ItemStack(Items.DIAMOND_SWORD));
                        ItemStack tag = new ItemStack(Items.NAME_TAG);
                        tag.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal(p.getGameProfile().getName()));
                        p.setItemInHand(InteractionHand.MAIN_HAND, tag);
                        lvl.getBlockState(HOLO_PLAYER).useItemOn(p.getMainHandItem(), lvl, p, InteractionHand.MAIN_HAND,
                                new BlockHitResult(HOLO_PLAYER.getCenter(), Direction.UP, HOLO_PLAYER, false));
                        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    }
                    case "g7chair" -> {
                        // (someone sat in it, looking off to the right: an unseen stand, riding its seat as a player would)
                        ChairSeatEntity seat = new ChairSeatEntity(ModEntities.CHAIR_SEAT.get(), lvl);
                        seat.setPos(CHAIR.getX() + 0.5, CHAIR.getY() + ChairSeatEntity.SEAT_Y, CHAIR.getZ() + 0.5);
                        lvl.addFreshEntity(seat);
                        ArmorStand stand = new ArmorStand(EntityType.ARMOR_STAND, lvl);
                        stand.setPos(seat.getX(), seat.getY(), seat.getZ());
                        stand.setYRot(130.0F);
                        stand.setYHeadRot(130.0F);
                        stand.setInvisible(true);
                        lvl.addFreshEntity(stand);
                        stand.startRiding(seat, true);
                        GamingChairBlock.setOccupied(lvl, CHAIR, true);
                    }
                    default -> {}
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (mode.isEmpty() || server == null || ticks != 99) {
            return;
        }
        String m = mode;
        // (the client's side: what's drawn)
        String client = switch (m) {
            case "g7tv" -> {
                var p = com.example.skyblocks.client.tv.TvPlayers.existing(TV);
                yield p == null ? "no player" : p.state() + ", picture " + p.pictureWidth() + "x" + p.pictureHeight() + ", ambient #" + Integer.toHexString(p.ambient());
            }
            case "g7proj" -> mc.level != null && mc.level.getBlockEntity(SCREEN) instanceof ProjectorScreenBlockEntity s ? "screen down " + s.roll : "no screen";
            default -> "";
        };
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            switch (m) {
                case "g7tv", "g7proj", "g7big" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: {} at {}: {}{}", m, spot, client,
                        m.equals("g7proj") ? ", projector hanging " + lvl.getBlockState(PROJECTOR).getValue(com.example.skyblocks.ProjectorBlock.HANGING) : "");
                case "g7arcade" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: claw machine at {}: price {} grip {}; PC lighting {} #{}", spot,
                        ClawMachineBlock.price(lvl.getBlockState(CLAW)), lvl.getBlockState(CLAW).getValue(ClawMachineBlock.GRIP),
                        lvl.getBlockEntity(PC) instanceof GamingGearBlockEntity pc ? pc.lightMode() : -1,
                        lvl.getBlockEntity(PC) instanceof GamingGearBlockEntity pc ? Integer.toHexString(pc.lightColour()) : "-");
                case "g7holo" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: holograms at {}: item {} motion {}, player mode {} motion {}", spot,
                        lvl.getBlockEntity(HOLO_ITEM) instanceof HologramBlockEntity a ? a.shown().getItem() : "-", lvl.getBlockState(HOLO_ITEM).getValue(HologramProjectorBlock.MOTION),
                        lvl.getBlockEntity(HOLO_PLAYER) instanceof HologramBlockEntity b ? b.mode() : -1, lvl.getBlockState(HOLO_PLAYER).getValue(HologramProjectorBlock.MOTION));
                case "g7chair" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: gaming chair at {}: occupied {}, sat in {}", spot,
                        lvl.getBlockState(CHAIR).getValue(GamingChairBlock.OCCUPIED), ChairSeatEntity.taken(lvl, CHAIR));
                default -> {}
            }
        });
    }
}
