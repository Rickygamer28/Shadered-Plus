package com.example.skyblocks.client;

import com.example.skyblocks.ModComponents;
import com.example.skyblocks.ModItems;
import com.example.skyblocks.MusicBoxBlock;
import com.example.skyblocks.MusicBoxBlockEntity;
import com.example.skyblocks.RecordCrateBlockEntity;
import com.example.skyblocks.RecordLatheBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.TurntableBlockEntity;
import com.example.skyblocks.WindChimesBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The render test's second round of music upgrades (RenderTest): a turntable's record changer with its crate, picture
 * discs, the music box's figures and winding, wind chimes hit, and the speaker's shockwave.
 */
final class MusicTwoTest {
    private MusicTwoTest() {}

    static final BlockPos TABLE = new BlockPos(3200, -60, 2), CRATE = new BlockPos(3201, -60, 2), LATHE = new BlockPos(3206, -60, 2),
            SHOW = new BlockPos(3209, -60, 2), BOX = new BlockPos(3214, -60, 2), CHIMES = new BlockPos(3226, -58, 2), SPEAKER = new BlockPos(3234, -60, 2);
    private static final String[] MODES = {"m2changer", "m2picture", "m2box", "m2chimes", "m2speaker"};
    private static final String COVER = "test:nebula";
    private static String mode = "", lastWhere = "";

    static final String[] SCENE = {
            "forceload add 3196 -10 3240 20",
            "fill 3196 -61 -10 3240 -61 20 minecraft:smooth_stone", "fill 3196 -60 -10 3240 -45 20 minecraft:air",
            "setblock 3200 -60 2 skyblocks:turntable[facing=south,changer=true]", "setblock 3201 -60 2 skyblocks:record_crate[facing=south]",
            "setblock 3206 -60 2 skyblocks:record_lathe[facing=south]", "setblock 3209 -60 2 skyblocks:turntable[facing=south]",
            "fill 3210 -60 1 3212 -58 1 minecraft:spruce_planks",
            "setblock 3214 -60 2 skyblocks:music_box[facing=south,figure=0]", "setblock 3216 -60 2 skyblocks:music_box[facing=south,figure=1,song=1]",
            "setblock 3218 -60 2 skyblocks:music_box[facing=south,figure=2,song=3]", "setblock 3220 -60 2 skyblocks:music_box[facing=south,figure=3,song=4,wind=true]",
            "fill 3225 -57 2 3229 -57 2 minecraft:dark_oak_planks",
            "setblock 3226 -58 2 skyblocks:wind_chimes[hanging=true]", "setblock 3228 -58 2 skyblocks:wind_chimes[hanging=true]",
            "setblock 3234 -60 2 skyblocks:speaker[facing=south,volume=2]",
    };

    private static ItemStack burned(String title, boolean picture) {
        ItemStack s = new ItemStack(ModItems.BURNED_RECORD.get());
        s.set(ModComponents.RECORD.get(), new ModComponents.Burned("https://example.invalid/" + title, title, "Render Test", picture ? COVER : "",
                java.util.List.of(), 180, "ci"));
        if (picture) s.set(ModComponents.PICTURE.get(), true);
        return s;
    }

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
        SpeakerRenderer.testBass = -1;
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        CoverArt.testCover(COVER, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/environment/nebula/front.png"));
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null && !server.getPlayerList().getPlayers().isEmpty()) {
            String m = mode;
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                ServerPlayer p = server.getPlayerList().getPlayers().get(0);
                switch (m) {
                    case "m2changer" -> {
                        if (lvl.getBlockEntity(TABLE) instanceof TurntableBlockEntity tt && tt.record().isEmpty()) tt.setRecord(burned("Alpha", true), "ci");
                        if (lvl.getBlockEntity(CRATE) instanceof RecordCrateBlockEntity crate && crate.count() == 0) {
                            crate.add(new ItemStack(ModItems.BLANK_RECORD.get())); // (a blank: skipped)
                            crate.add(burned("Beta", false));
                        }
                    }
                    case "m2picture" -> {
                        use(lvl, p, LATHE, new ItemStack(ModItems.BLANK_RECORD.get()));
                        use(lvl, p, LATHE, new ItemStack(Items.PAPER));
                        if (lvl.getBlockEntity(SHOW) instanceof TurntableBlockEntity tt && tt.record().isEmpty()) tt.setRecord(burned("Nebula", true), "ci");
                        ItemStack[] shown = {burned("Nebula", true), lvl.getBlockEntity(LATHE) instanceof RecordLatheBlockEntity l ? l.record().copy() : ItemStack.EMPTY,
                                burned("Plain", false)};
                        boolean framed = !lvl.getEntitiesOfClass(ItemFrame.class, new net.minecraft.world.phys.AABB(3209, -61, 0, 3214, -56, 4)).isEmpty();
                        for (int i = 0; i < shown.length && !framed; i++) {
                            ItemFrame f = new ItemFrame(lvl, new BlockPos(3210 + i, -59, 2), Direction.SOUTH);
                            f.setItem(shown[i]);
                            lvl.addFreshEntity(f);
                        }
                    }
                    case "m2box" -> {
                        for (int i = 0; i < 4; i++) {
                            BlockPos b = BOX.east(i * 2);
                            if (!lvl.getBlockState(b).getValue(MusicBoxBlock.PLAYING)) use(lvl, p, b, ItemStack.EMPTY);
                        }
                    }
                    case "m2speaker" -> {}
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
        if (m.equals("m2speaker")) SpeakerRenderer.testBass = ticks >= 94 ? 0.9F : 0.05F; // (a hard hit of the bass, just before the picture)
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            ServerPlayer p = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
            switch (m) {
                case "m2changer" -> {
                    if (ticks == 40 && lvl.getBlockEntity(TABLE) instanceof TurntableBlockEntity tt && lvl.getBlockEntity(CRATE) instanceof RecordCrateBlockEntity crate) {
                        String before = title(tt.record());
                        int queued = tt.queueSize();
                        tt.nextInQueue(tt.source()); // (as at the record's end: whoever's listening asks)
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: record changer at {}: queue {}, {} -> {}, crate {} [{}, {}]", spot, queued, before,
                                title(tt.record()), crate.count(), title(crate.get(0)), title(crate.get(1)));
                    }
                }
                case "m2picture" -> {
                    if (ticks == 99 && lvl.getBlockEntity(LATHE) instanceof RecordLatheBlockEntity l) {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: picture disc at {}: blank picture {} vinyl {}", spot,
                                l.record().get(ModComponents.PICTURE.get()), Integer.toHexString(l.record().getOrDefault(ModComponents.VINYL.get(), -1)));
                    }
                }
                case "m2box" -> {
                    if (ticks == 99 && lvl.getBlockEntity(BOX.east(6)) instanceof MusicBoxBlockEntity wound) {
                        StringBuilder s = new StringBuilder();
                        for (int i = 0; i < 4; i++) {
                            var st = lvl.getBlockState(BOX.east(i * 2));
                            s.append(st.getValue(MusicBoxBlock.FIGURE)).append(st.getValue(MusicBoxBlock.PLAYING) ? "+" : "-").append(' ');
                        }
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: music boxes at {}: {}; wound: pace at 30s {}, at 58s {}, tune at 60s {} at 70s {}", spot, s,
                                wound.pace(600), wound.pace(1160), wound.music(1200), wound.music(1400));
                    }
                }
                case "m2chimes" -> {
                    if (ticks == 84 && p != null) {
                        lvl.getBlockState(CHIMES).attack(lvl, CHIMES, p); // (punched)
                        var arrow = new net.minecraft.world.entity.projectile.Arrow(lvl, 3228.5, -57.6, 0.2, new ItemStack(Items.ARROW), null);
                        arrow.setDeltaMovement(0.0, 0.0, 1.6); // (an arrow through the other)
                        arrow.setNoGravity(true);
                        lvl.addFreshEntity(arrow);
                    }
                    if (ticks == 99) {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: wind chimes hit at {}: punched {} arrow {}", spot,
                                ((WindChimesBlockEntity) lvl.getBlockEntity(CHIMES)).lastHit, ((WindChimesBlockEntity) lvl.getBlockEntity(CHIMES.east(2))).lastHit);
                    }
                }
                default -> {}
            }
        });
    }

    private static String title(ItemStack s) {
        var r = s.get(ModComponents.RECORD.get());
        return s.isEmpty() ? "-" : r == null ? s.getItem().toString() : r.title();
    }
}
