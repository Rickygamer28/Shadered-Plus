package com.example.skyblocks.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * The render test's second round of mirrors, windows and filters (RenderTest): the prism's three cuts lit by lamps,
 * the round mirror's five frames, the four new filters, room windows in the rain and in a freezing biome at night, and a
 * portal mirror rippling where something went through it.
 */
final class MirrorsTwoTest {
    private MirrorsTwoTest() {}

    private static final String[] MODES = {"mw2prism", "mw2frames", "mw2filters", "mw2win", "mw2ripple"};
    private static String mode = "";
    /** Where the test's ripple is (a portal mirror's face). */
    private static final Vec3 RIPPLE_AT = new Vec3(2781.5, -59.0, 6.0);

    static final String[] SCENE = {
            "forceload add 2718 -10 2790 16",
            "fill 2718 -61 -10 2790 -61 16 minecraft:smooth_stone", "fill 2718 -60 -10 2790 -45 16 minecraft:air",
            // a dark room: three prisms (a column, a diamond, a crystal ball), a lamp behind each
            "fill 2721 -61 0 2737 -55 11 minecraft:smooth_stone hollow", "fill 2722 -60 1 2736 -56 10 minecraft:air",
            "setblock 2725 -60 5 skyblocks:prism[cut=0]", "setblock 2729 -60 5 skyblocks:prism[cut=1]", "setblock 2733 -60 5 skyblocks:prism[cut=2]",
            "setblock 2723 -60 8 minecraft:glowstone", "setblock 2727 -60 8 minecraft:glowstone", "setblock 2731 -60 8 minecraft:glowstone",
            // the round mirror's frames on a wall
            "fill 2739 -61 8 2747 -56 8 minecraft:white_concrete",
            "setblock 2740 -59 7 skyblocks:round_mirror[facing=north,frame=0]", "setblock 2742 -59 7 skyblocks:round_mirror[facing=north,frame=1]",
            "setblock 2744 -59 7 skyblocks:round_mirror[facing=north,frame=2]", "setblock 2746 -59 7 skyblocks:round_mirror[facing=north,frame=3]",
            "setblock 2743 -57 7 skyblocks:round_mirror[facing=north,frame=4]",
            "setblock 2743 -60 4 minecraft:red_wool", "setblock 2741 -60 3 minecraft:lime_wool", "setblock 2745 -60 3 minecraft:light_blue_wool",
            // the four new filters, in front of a bright wall with a fire
            "fill 2749 -61 8 2758 -56 8 minecraft:white_concrete", "fill 2749 -60 7 2750 -58 7 minecraft:red_concrete", "fill 2753 -60 7 2754 -58 7 minecraft:blue_concrete",
            "setblock 2756 -60 7 minecraft:netherrack", "setblock 2756 -59 7 minecraft:fire", "setblock 2757 -60 7 minecraft:lime_concrete",
            "fill 2750 -60 4 2750 -59 4 skyblocks:pencil_filter", "fill 2752 -60 4 2752 -59 4 skyblocks:oil_paint_filter",
            "fill 2754 -60 4 2754 -59 4 skyblocks:ascii_filter", "fill 2756 -60 4 2756 -59 4 skyblocks:vhs_filter",
            // room windows in a brick wall (plains: rain on them, fogged on a cool night) and in a freezing biome (frost)
            "fill 2760 -61 8 2766 -56 8 minecraft:bricks", "fill 2761 -60 8 2765 -59 8 skyblocks:room_window[facing=north,lights=1]",
            "fillbiome 2768 -64 -2 2776 -40 12 minecraft:snowy_plains",
            "fill 2768 -61 8 2776 -56 8 minecraft:bricks", "fill 2769 -60 8 2775 -59 8 skyblocks:room_window[facing=north,lights=1]",
            // two portal mirrors, linked
            "setblock 2781 -60 6 skyblocks:portal_mirror[facing=north,color=magenta]", "setblock 2781 -59 6 skyblocks:portal_mirror[facing=north,color=magenta]",
            "setblock 2787 -60 6 skyblocks:portal_mirror[facing=north,color=magenta]", "setblock 2787 -59 6 skyblocks:portal_mirror[facing=north,color=magenta]",
            "fill 2779 -61 7 2789 -56 7 minecraft:stone_bricks",
    };

    static String setup(Minecraft mc, String where) {
        mode = "";
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        net.minecraft.server.MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) { // (no wandering mobs in the way)
            server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                    "kill @e[type=!player,x=2718,y=-64,z=-10,dx=72,dy=30,dz=26]"));
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    /** The test's ripple on the portal (where; held 0.35 s after), or null: none. */
    static Vec3 ripple() {
        return mode.equals("mw2ripple") ? RIPPLE_AT : null;
    }

    static void tick(Minecraft mc, int ticks, int spot) {}
}
