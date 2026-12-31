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
    private static final Vec3 RIPPLE_AT = new Vec3(3443.5, -59.0, 6.0);

    static final String[] SCENE = {
            "forceload add 3380 -10 3452 16",
            "fill 3380 -61 -10 3452 -61 16 minecraft:smooth_stone", "fill 3380 -60 -10 3452 -45 16 minecraft:air",
            // a dark room: three prisms (a column, a diamond, a crystal ball), a lamp behind each
            "fill 3383 -61 0 3399 -55 11 minecraft:smooth_stone hollow", "fill 3384 -60 1 3398 -56 10 minecraft:air",
            "setblock 3387 -60 5 skyblocks:prism[cut=0]", "setblock 3391 -60 5 skyblocks:prism[cut=1]", "setblock 3395 -60 5 skyblocks:prism[cut=2]",
            "setblock 3385 -60 8 minecraft:glowstone", "setblock 3389 -60 8 minecraft:glowstone", "setblock 3393 -60 8 minecraft:glowstone",
            // the round mirror's frames on a wall
            "fill 3401 -61 8 3409 -56 8 minecraft:white_concrete",
            "setblock 3402 -59 7 skyblocks:round_mirror[facing=north,frame=0]", "setblock 3404 -59 7 skyblocks:round_mirror[facing=north,frame=1]",
            "setblock 3406 -59 7 skyblocks:round_mirror[facing=north,frame=2]", "setblock 3408 -59 7 skyblocks:round_mirror[facing=north,frame=3]",
            "setblock 3405 -57 7 skyblocks:round_mirror[facing=north,frame=4]",
            "setblock 3405 -60 4 minecraft:red_wool", "setblock 3403 -60 3 minecraft:lime_wool", "setblock 3407 -60 3 minecraft:light_blue_wool",
            // the four new filters, in front of a bright wall with a fire
            "fill 3411 -61 8 3420 -56 8 minecraft:white_concrete", "fill 3411 -60 7 3412 -58 7 minecraft:red_concrete", "fill 3415 -60 7 3416 -58 7 minecraft:blue_concrete",
            "setblock 3418 -60 7 minecraft:netherrack", "setblock 3418 -59 7 minecraft:fire", "setblock 3419 -60 7 minecraft:lime_concrete",
            "fill 3412 -60 4 3412 -59 4 skyblocks:pencil_filter", "fill 3414 -60 4 3414 -59 4 skyblocks:oil_paint_filter",
            "fill 3416 -60 4 3416 -59 4 skyblocks:ascii_filter", "fill 3418 -60 4 3418 -59 4 skyblocks:vhs_filter",
            // room windows in a brick wall (plains: rain on them, fogged on a cool night) and in a freezing biome (frost)
            "fill 3422 -61 8 3428 -56 8 minecraft:bricks", "fill 3423 -60 8 3427 -59 8 skyblocks:room_window[facing=north,lights=1]",
            "fillbiome 3430 -64 -2 3438 -40 12 minecraft:snowy_plains",
            "fill 3430 -61 8 3438 -56 8 minecraft:bricks", "fill 3431 -60 8 3437 -59 8 skyblocks:room_window[facing=north,lights=1]",
            // two portal mirrors, linked
            "setblock 3443 -60 6 skyblocks:portal_mirror[facing=north,color=magenta]", "setblock 3443 -59 6 skyblocks:portal_mirror[facing=north,color=magenta]",
            "setblock 3449 -60 6 skyblocks:portal_mirror[facing=north,color=magenta]", "setblock 3449 -59 6 skyblocks:portal_mirror[facing=north,color=magenta]",
            "fill 3441 -61 7 3451 -56 7 minecraft:stone_bricks",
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
                    "kill @e[type=!player,x=3380,y=-64,z=-10,dx=72,dy=30,dz=26]"));
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    /** The test's ripple on the portal (where; held 0.35 s after), or null: none. */
    static Vec3 ripple() {
        return mode.equals("mw2ripple") ? RIPPLE_AT : null;
    }

    static void tick(Minecraft mc, int ticks, int spot) {}
}
