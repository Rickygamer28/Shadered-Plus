package com.example.skyblocks.client;

import com.example.skyblocks.ModComponents;
import com.example.skyblocks.ModItems;
import com.example.skyblocks.MusicBoxBlock;
import com.example.skyblocks.MusicBoxSongs;
import com.example.skyblocks.RecordLatheBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SpeakerBlock;
import com.example.skyblocks.WindChimesBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The render test's music upgrades (RenderTest): coloured vinyl and copying a record on the lathe, the wind chimes'
 * bamboo, glass and metal tubes, the music box's new tunes, and the speaker's settings. Its own corner of the world is
 * built by the scene's lines (SCENE).
 */
final class GroupSixTest {
    private GroupSixTest() {}

    static final BlockPos DYED = new BlockPos(2462, -60, 4), COPY = new BlockPos(2465, -60, 4), CUT = new BlockPos(2468, -60, 4),
            CHIMES = new BlockPos(2480, -58, 4), BOX = new BlockPos(2490, -60, 4), SPEAKER = new BlockPos(2496, -60, 4);
    private static final String[] MODES = {"g6lathe", "g6chimes", "g6musicbox", "g6speaker"};
    private static String mode = "", lastWhere = "";

    static final String[] SCENE = {
            "forceload add 2458 -10 2500 16",
            "fill 2458 -61 -10 2500 -61 16 minecraft:smooth_stone", "fill 2458 -60 -10 2500 -40 16 minecraft:air",
            // three lathes, and a wall for item frames with records on
            "setblock 2462 -60 4 skyblocks:record_lathe[facing=south]", "setblock 2465 -60 4 skyblocks:record_lathe[facing=south]",
            "setblock 2468 -60 4 skyblocks:record_lathe[facing=south]", "fill 2470 -60 2 2473 -58 2 minecraft:spruce_planks",
            // three wind chimes hanging from a beam
            "fill 2479 -57 4 2485 -57 4 minecraft:dark_oak_planks",
            "setblock 2480 -58 4 skyblocks:wind_chimes[hanging=true]", "setblock 2482 -58 4 skyblocks:wind_chimes[hanging=true]",
            "setblock 2484 -58 4 skyblocks:wind_chimes[hanging=true]",
            "setblock 2490 -60 4 skyblocks:music_box[facing=south,song=2]",
            "setblock 2496 -60 4 skyblocks:speaker[facing=south]",
    };

    private static ItemStack burned(String title) {
        ItemStack s = new ItemStack(ModItems.BURNED_RECORD.get());
        s.set(ModComponents.RECORD.get(), new ModComponents.Burned("https://example.invalid/" + title, title, "Render Test", "", java.util.List.of(), 180, "ci"));
        return s;
    }

    /** Right-click a block with this in hand, as a player would (the block's own code). */
    private static void use(ServerLevel lvl, ServerPlayer p, BlockPos pos, ItemStack stack) {
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(pos.getCenter().relative(Direction.UP, 0.5), Direction.UP, pos, false);
        if (stack.isEmpty()) {
            lvl.getBlockState(pos).useWithoutItem(lvl, p, hit);
        } else {
            lvl.getBlockState(pos).useItemOn(p.getMainHandItem(), lvl, p, InteractionHand.MAIN_HAND, hit);
        }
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
                    case "g6lathe" -> {
                        use(lvl, p, DYED, new ItemStack(ModItems.BLANK_RECORD.get()));
                        use(lvl, p, DYED, new ItemStack(Items.RED_DYE)); // (red vinyl)
                        use(lvl, p, COPY, burned("Original")); // (a record there to copy)
                        use(lvl, p, COPY, new ItemStack(ModItems.BLANK_RECORD.get())); // (copied: the original back)
                        use(lvl, p, CUT, new ItemStack(ModItems.BLANK_RECORD.get()));
                        use(lvl, p, CUT, new ItemStack(Items.LIGHT_BLUE_DYE));
                        if (lvl.getBlockEntity(CUT) instanceof RecordLatheBlockEntity lathe) lathe.start(burned("Blue").get(ModComponents.RECORD.get()));
                        ItemStack lime = burned("Lime");
                        lime.set(ModComponents.VINYL.get(), 0x80C71F);
                        ItemStack blank = new ItemStack(ModItems.BLANK_RECORD.get());
                        blank.set(ModComponents.VINYL.get(), 0xC74EBD);
                        ItemStack[] shown = {lime, blank, burned("Black")};
                        for (int i = 0; i < shown.length; i++) {
                            ItemFrame f = new ItemFrame(lvl, new BlockPos(2471 + i, -59, 3), Direction.SOUTH);
                            f.setItem(shown[i]);
                            lvl.addFreshEntity(f);
                        }
                    }
                    case "g6chimes" -> {
                        use(lvl, p, CHIMES, new ItemStack(Items.COPPER_INGOT));
                        use(lvl, p, CHIMES.east(2), new ItemStack(Items.BAMBOO));
                        use(lvl, p, CHIMES.east(4), new ItemStack(Items.GLASS));
                    }
                    case "g6musicbox" -> {
                        p.setShiftKeyDown(true);
                        use(lvl, p, BOX, ItemStack.EMPTY); // (sneak-click: the next tune - Ode to Joy)
                        p.setShiftKeyDown(false);
                    }
                    case "g6speaker" -> lvl.setBlock(SPEAKER, lvl.getBlockState(SPEAKER).setValue(SpeakerBlock.VOLUME, 0).setValue(SpeakerBlock.REACH, 0), 3);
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
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            switch (m) {
                case "g6lathe" -> {
                    int originals = 0;
                    for (var p : lvl.players()) {
                        for (ItemStack s : p.getInventory().items) {
                            var r = s.get(ModComponents.RECORD.get());
                            if (r != null && r.title().equals("Original")) originals += s.getCount();
                        }
                    }
                    RecordLatheBlockEntity dyed = (RecordLatheBlockEntity) lvl.getBlockEntity(DYED), copy = (RecordLatheBlockEntity) lvl.getBlockEntity(COPY),
                            cut = (RecordLatheBlockEntity) lvl.getBlockEntity(CUT);
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: record lathe at {}: dyed vinyl {}, copying {} ({}), original handed back {}, blue cutting {} vinyl {}", spot,
                            Integer.toHexString(dyed.record().getOrDefault(ModComponents.VINYL.get(), -1)), copy.cutting(),
                            copy.what() == null ? "-" : copy.what().title(), originals, cut.cutting(),
                            Integer.toHexString(cut.record().getOrDefault(ModComponents.VINYL.get(), -1)));
                }
                case "g6chimes" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: wind chimes at {}: materials {} {} {}", spot,
                        ((WindChimesBlockEntity) lvl.getBlockEntity(CHIMES)).material(), ((WindChimesBlockEntity) lvl.getBlockEntity(CHIMES.east(2))).material(),
                        ((WindChimesBlockEntity) lvl.getBlockEntity(CHIMES.east(4))).material());
                case "g6musicbox" -> {
                    StringBuilder lengths = new StringBuilder();
                    for (int i = 0; i < MusicBoxSongs.COUNT; i++) lengths.append(MusicBoxSongs.NAMES[i]).append('=').append(MusicBoxSongs.length(i)).append(' ');
                    var st = lvl.getBlockState(BOX);
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: music box at {}: song {} playing {}; tunes {}", spot, MusicBoxSongs.NAMES[st.getValue(MusicBoxBlock.SONG)],
                            st.getValue(MusicBoxBlock.PLAYING), lengths);
                }
                case "g6speaker" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: speaker at {}: volume {} reach {}, screen {}", spot,
                        SpeakerBlock.gain(lvl.getBlockState(SPEAKER)), SpeakerBlock.reach(lvl.getBlockState(SPEAKER)),
                        mc.screen == null ? "none" : mc.screen.getClass().getSimpleName());
                default -> {}
            }
        });
    }
}
