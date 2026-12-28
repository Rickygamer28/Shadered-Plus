package com.example.skyblocks.client;

import com.example.skyblocks.InfinityMirrorBlock;
import com.example.skyblocks.KaleidoscopeBlockEntity;
import com.example.skyblocks.PortalMirrors;
import com.example.skyblocks.SkyBlocksMod;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The render test's mirrors, windows and filters upgrades (RenderTest): the infinity mirror's patterns and beat, the
 * kaleidoscope's pace, people crossing room windows at night, stained frosted and rippled glass, the four new filters,
 * and named portal mirrors.
 */
final class GroupNineTest {
    private GroupNineTest() {}

    static final BlockPos CHASE = new BlockPos(2642, -59, 6), TWINKLE = new BlockPos(2646, -59, 6), KALEIDOSCOPE = new BlockPos(2650, -60, 6),
            FROSTED = new BlockPos(2663, -60, 4), RIPPLED = new BlockPos(2664, -60, 4),
            PORTAL_A1 = new BlockPos(2680, -60, 6), PORTAL_B1 = new BlockPos(2683, -60, 6), PORTAL_A2 = new BlockPos(2700, -60, 6),
            PORTAL_B2 = new BlockPos(2690, -60, 6);
    private static final String[] MODES = {"g9inf", "g9room", "g9glass", "g9portal"};
    private static String mode = "", lastWhere = "";

    static final String[] SCENE = {
            "forceload add 2638 -10 2704 16",
            "fill 2638 -61 -10 2704 -61 16 minecraft:smooth_stone", "fill 2638 -60 -10 2704 -45 16 minecraft:air",
            // two infinity mirror walls (2 x 2), a kaleidoscope
            "fill 2640 -60 7 2649 -56 7 minecraft:black_concrete",
            "fill 2642 -59 6 2643 -58 6 skyblocks:infinity_mirror[facing=north,color=0]", "fill 2646 -59 6 2647 -58 6 skyblocks:infinity_mirror[facing=north,color=7]",
            "setblock 2650 -60 6 skyblocks:kaleidoscope",
            // a row of room windows in a wall, lights on
            "fill 2652 -61 7 2661 -56 7 minecraft:bricks", "fill 2653 -60 7 2660 -59 7 skyblocks:room_window[facing=north,lights=1]",
            // frosted and rippled glass (to be stained), and the four new filters, in front of a bright wall with a fire
            "fill 2662 -60 9 2671 -56 9 minecraft:white_wool", "fill 2662 -60 8 2663 -58 8 minecraft:red_wool", "fill 2666 -60 8 2667 -58 8 minecraft:blue_wool",
            "setblock 2669 -60 8 minecraft:netherrack", "setblock 2669 -59 8 minecraft:fire", "setblock 2670 -60 8 minecraft:lime_wool",
            "setblock 2663 -60 4 skyblocks:frosted_glass", "setblock 2664 -60 4 skyblocks:rippled_glass",
            "fill 2666 -60 4 2666 -59 4 skyblocks:sepia_filter", "fill 2667 -60 4 2667 -59 4 skyblocks:thermal_filter",
            "fill 2668 -60 4 2668 -59 4 skyblocks:night_vision_filter", "fill 2669 -60 4 2669 -59 4 skyblocks:halftone_filter",
            "fill 2663 -59 4 2664 -59 4 minecraft:glass",
            // portal mirrors, all one colour: A here and far, B here and nearer
            "setblock 2680 -60 6 skyblocks:portal_mirror[facing=north,color=cyan]", "setblock 2683 -60 6 skyblocks:portal_mirror[facing=north,color=cyan]",
            "setblock 2690 -60 6 skyblocks:portal_mirror[facing=north,color=cyan]", "setblock 2700 -60 6 skyblocks:portal_mirror[facing=north,color=cyan]",
    };

    /** How far across the room someone's walked in every window, in the test (-1: as it happens). */
    static float walk() {
        return mode.equals("g9room") ? 0.45F : -1;
    }

    static float beat() {
        return mode.equals("g9inf") ? 0.6F : -1;
    }

    private static void use(ServerLevel lvl, ServerPlayer p, BlockPos pos, ItemStack stack) {
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        lvl.getBlockState(pos).useItemOn(p.getMainHandItem(), lvl, p, InteractionHand.MAIN_HAND, new BlockHitResult(pos.getCenter().relative(Direction.NORTH, 0.5),
                Direction.NORTH, pos, false));
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    private static ItemStack tag(String name) {
        ItemStack t = new ItemStack(Items.NAME_TAG);
        t.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal(name));
        return t;
    }

    static String setup(Minecraft mc, String where) {
        String[] w = where.split(" ");
        if (where.equals(lastWhere) && java.util.Arrays.asList(MODES).contains(w[0])) {
            return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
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
                    case "g9inf" -> {
                        use(lvl, p, CHASE, new ItemStack(Items.GLOWSTONE_DUST)); // (steady -> chase)
                        for (int i = 0; i < 3; i++) use(lvl, p, TWINKLE, new ItemStack(Items.GLOWSTONE_DUST)); // (-> twinkle)
                        use(lvl, p, KALEIDOSCOPE, new ItemStack(Items.CLOCK)); // (-> quickly)
                    }
                    case "g9glass" -> {
                        use(lvl, p, FROSTED, new ItemStack(Items.RED_DYE));
                        use(lvl, p, RIPPLED, new ItemStack(Items.BLUE_DYE));
                    }
                    case "g9portal" -> {
                        use(lvl, p, PORTAL_A1, tag("A"));
                        use(lvl, p, PORTAL_A2, tag("A"));
                        use(lvl, p, PORTAL_B1, tag("B"));
                        use(lvl, p, PORTAL_B2, tag("B"));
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
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            switch (m) {
                case "g9inf" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: infinity mirrors at {}: patterns {} {}; kaleidoscope speed {}", spot,
                        lvl.getBlockState(CHASE).getValue(InfinityMirrorBlock.PATTERN), lvl.getBlockState(TWINKLE).getValue(InfinityMirrorBlock.PATTERN),
                        lvl.getBlockEntity(KALEIDOSCOPE) instanceof KaleidoscopeBlockEntity k ? k.speed() : -1);
                case "g9glass" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: lens glass at {}: frosted dye {}, rippled dye {}", spot,
                        lvl.getBlockEntity(FROSTED) instanceof com.example.skyblocks.FilterBlockEntity f ? Integer.toHexString(f.colour()) : "-",
                        lvl.getBlockEntity(RIPPLED) instanceof com.example.skyblocks.FilterBlockEntity r ? Integer.toHexString(r.colour()) : "-");
                case "g9portal" -> {
                    PortalMirrors.Registry reg = PortalMirrors.Registry.of(lvl);
                    StringBuilder out = new StringBuilder();
                    for (BlockPos p : new BlockPos[] {PORTAL_A1, PORTAL_B1, PORTAL_B2, PORTAL_A2}) {
                        PortalMirrors.Portal a = reg.at(p);
                        PortalMirrors.Portal b = a == null ? null : PortalMirrors.nearest(a, reg.portals());
                        out.append(p.getX()).append('(').append(a == null ? "?" : a.name()).append(")->").append(b == null ? "none" : b.min().getX()).append(' ');
                    }
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: portal mirrors at {}: {}", spot, out);
                }
                default -> {}
            }
        });
    }
}
