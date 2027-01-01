package com.example.skyblocks.client;

import com.example.skyblocks.ModEntities;
import com.example.skyblocks.OiiaCatEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * The render test's look over the cat (RenderTest): every mood it has and every animation - a row of moods, a row of
 * more moods, a row of strides, leaps and faces - each seen from the side and from in front, to see the model holds
 * together in all of them.
 */
final class CatCheckTest {
    private CatCheckTest() {}

    static final double X0 = 3872.5;
    static final double SPACE = 1.6;
    /** The rows (z) and, in each, the cats: a mood, or an animation by name (OiiaCatEntityRenderer.test), or "sit". */
    static final double[] ROWS = {4.5, 10.5, 16.5, 22.5};
    static final Object[][] CATS = {
            {OiiaCatEntity.AWAKE, "sit", OiiaCatEntity.NAPPING, OiiaCatEntity.PLAYING, OiiaCatEntity.SCRATCHING, OiiaCatEntity.EATING,
                    OiiaCatEntity.BOXED, OiiaCatEntity.PERCHED, OiiaCatEntity.WINDOW, OiiaCatEntity.FISHING, OiiaCatEntity.POSING},
            {OiiaCatEntity.GROOMING, OiiaCatEntity.GROOMED, OiiaCatEntity.GREETING, OiiaCatEntity.KNEADING, OiiaCatEntity.DRINKING,
                    OiiaCatEntity.BRUSHED, OiiaCatEntity.LOUNGING, OiiaCatEntity.STARTLED, OiiaCatEntity.BELLY, OiiaCatEntity.GRAB},
            {"anim:walk:0", "anim:walk:0.25", "anim:walk:0.5", "anim:walk:0.75", "anim:gallop:0", "anim:gallop:0.25", "anim:gallop:0.5",
                    "anim:gallop:0.75", "anim:up", "anim:down", "anim:stretch:0.3", "anim:stretch:0.7", "anim:yawn:0.45", "anim:meow",
                    "anim:hiss", "anim:hook"},
            // (sat up in its different moods, and lying on its side, on its back, the trap; kneading, eating)
            {"sit|", "m6|", "m19|", "m8|", "m15|", "m17|", "m18|", "m12|", "m4|"}};

    static final String[] SCENE = {
            "forceload add 3866 -4 3906 24",
            "fill 3866 -61 -4 3906 -61 24 minecraft:smooth_stone", "fill 3866 -60 -4 3906 -45 24 minecraft:air",
            // a low step along each row for the cats (the camera's eye level with them, stood beside it)
            "fill 3871 -60 4 3899 -60 4 minecraft:smooth_stone", "fill 3871 -60 10 3899 -60 10 minecraft:smooth_stone",
            "fill 3871 -60 16 3899 -60 16 minecraft:smooth_stone", "fill 3871 -60 22 3899 -60 22 minecraft:smooth_stone",
    };

    private static boolean on;

    static String setup(Minecraft mc, String where) {
        on = false;
        String[] w = where.split(" ");
        if (!w[0].matches("ck[0-9]")) return where;
        on = true;
        int row = w[0].charAt(2) - '0';
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                Object[] cats = CATS[row];
                for (int i = 0; i < cats.length; i++) {
                    double x = X0 + SPACE * i, z = ROWS[row];
                    lvl.getEntitiesOfClass(OiiaCatEntity.class, new net.minecraft.world.phys.AABB(x - 0.5, -61, z - 0.5, x + 0.5, -56, z + 0.5)).forEach(c -> c.discard());
                    OiiaCatEntity cat = ModEntities.OIIA_CAT.get().create(lvl);
                    if (cat == null) continue;
                    cat.moveTo(x, -59, z, 90.0F, 0.0F); // (facing -x: its head to the right, seen from the front rows)
                    cat.setYHeadRot(90.0F);
                    cat.setYBodyRot(90.0F);
                    cat.setNoAi(true);
                    cat.setCoat(i % 9);
                    lvl.addFreshEntity(cat);
                    if (cats[i] instanceof Byte mood) {
                        cat.testMood(mood);
                    } else if ("sit".equals(cats[i])) {
                        cat.setInSittingPose(true);
                    } else if (((String) cats[i]).contains("|")) { // (a base, and a name that changes its pose)
                        String[] b = ((String) cats[i]).split("\\|", -1);
                        if (b[0].equals("sit")) cat.setInSittingPose(true);
                        else cat.testMood(Byte.parseByte(b[0].substring(1)));
                        if (!b[1].isEmpty()) cat.setCustomName(net.minecraft.network.chat.Component.literal(b[1]));
                    } else {
                        cat.setCustomName(net.minecraft.network.chat.Component.literal((String) cats[i]));
                    }
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static boolean on() {
        return on;
    }
}
