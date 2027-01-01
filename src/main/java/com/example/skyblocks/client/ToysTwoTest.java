package com.example.skyblocks.client;

import com.example.skyblocks.ArcadeBlockEntity;
import com.example.skyblocks.ModComponents;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.TrophyBlock;
import com.example.skyblocks.TrophyBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * The render test's second round of toys (RenderTest): the new gecko and koi plushies, squashed and springing back, with
 * every plushie in a row; gold, silver and bronze trophies engraved with their winners' faces, one spun round as it's
 * cheered; an arcade's top-three scoreboard (logged); the altar's editor drawing mirrored with glow paint, and a
 * glow-painted sword in an item frame at night beside the same sword unlit.
 */
final class ToysTwoTest {
    private ToysTwoTest() {}

    private static final String[] MODES = {"t2plush", "t2row", "t2trophy", "t2spin", "t2altar", "t2glow"};
    private static String mode = "";
    private static final String[] NAMES = {"cat", "ember", "frost", "moss", "bloom", "frog", "axolotl", "clownfish", "blue_tang", "goldfish",
            "angelfish", "shark", "octopus", "crab", "ocean_sunfish", "gecko", "koi"};

    static final String[] SCENE;

    static {
        java.util.List<String> s = new java.util.ArrayList<>(java.util.List.of(
                "forceload add 4068 -12 4112 24",
                "fill 4068 -61 -12 4112 -61 24 minecraft:smooth_stone", "fill 4068 -60 -12 4112 -40 24 minecraft:air",
                // the gecko and the koi: as they sit, squashed, springing back
                "setblock 4074 -60 4 skyblocks:plushie_gecko[squish=0]", "setblock 4075 -60 4 skyblocks:plushie_gecko[squish=1]",
                "setblock 4076 -60 4 skyblocks:plushie_gecko[squish=2]", "setblock 4077 -60 4 skyblocks:plushie_koi[squish=0]",
                "setblock 4078 -60 4 skyblocks:plushie_koi[squish=1]", "setblock 4079 -60 4 skyblocks:plushie_koi[squish=2]",
                // trophies on a step: gold, silver, bronze - and one to spin
                "fill 4073 -60 18 4085 -60 18 minecraft:smooth_stone",
                "setblock 4074 -59 18 skyblocks:trophy[place=1]", "setblock 4076 -59 18 skyblocks:trophy[place=2]", "setblock 4078 -59 18 skyblocks:trophy[place=3]",
                "setblock 4084 -59 18 skyblocks:trophy[place=1]",
                "setblock 4090 -60 18 skyblocks:arcade",
                // the altar, a sword on it redrawn with a glowing blade
                "setblock 4094 -60 4 skyblocks:infusion_altar{item:" + sword(true) + "}",
                // a wall, two swords framed on it: glowing, and not
                "fill 4100 -60 20 4106 -57 20 minecraft:stone_bricks",
                "summon item_frame 4102 -59 19 {Facing:2b,Fixed:1b,Item:" + sword(true) + "}",
                "summon item_frame 4104 -59 19 {Facing:2b,Fixed:1b,Item:" + sword(false) + "}"));
        for (int i = 0; i < NAMES.length; i++) { // (every plushie, a row)
            s.add("setblock " + (4071 + i) + " -60 10 skyblocks:plushie_" + NAMES[i]);
        }
        SCENE = s.toArray(new String[0]);
    }

    /** A sword redrawn (16 x 16): a bright cyan blade on a dark hilt - its blade glowing, or not. */
    private static String sword(boolean glow) {
        StringBuilder b = new StringBuilder("{id:\"minecraft:diamond_sword\",count:1,components:{\"skyblocks:item_texture\":{w:16,h:16,argb:[B;");
        byte[] bits = new byte[32];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int d = Math.abs(x + y - 15);
                boolean blade = d <= 1 && x >= 6 && x <= 14, hilt = d <= 1 && x >= 2 && x < 6, guard = Math.abs(x - y) <= 0 && x >= 3 && x <= 7 && Math.abs(x + y - 10) <= 3;
                int c = blade ? (d == 0 ? 0xFFB8FFFF : 0xFF30D8F0) : guard ? 0xFFE0B040 : hilt ? 0xFF5A3A22 : 0;
                if (blade) bits[(y * 16 + x) >> 3] |= (byte) (1 << ((y * 16 + x) & 7));
                b.append((byte) (c >>> 24)).append("b,").append((byte) (c >> 16)).append("b,").append((byte) (c >> 8)).append("b,").append((byte) c).append("b,");
            }
        }
        b.setLength(b.length() - 1);
        b.append("]}");
        if (glow) {
            b.append(",\"skyblocks:paint_glow\":{w:16,h:16,bits:[B;");
            for (byte x : bits) b.append(x).append("b,");
            b.setLength(b.length() - 1);
            b.append("]}");
        }
        return b.append("}}").toString();
    }

    static String setup(Minecraft mc, String where) {
        mode = "";
        ShaderPaintScreen.testTools = false;
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        ShaderPaintScreen.testTools = mode.equals("t2altar");
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            String m = mode;
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                if (m.equals("t2trophy") || m.equals("t2spin")) {
                    var me = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0).getGameProfile();
                    String[] who = {me == null ? "Winner" : me.getName(), "Alexandra", "Sam"};
                    int[] scores = {12840, 9710, 5230};
                    int[] xs = {4074, 4076, 4078};
                    for (int i = 0; i < 3; i++) {
                        if (lvl.getBlockEntity(new BlockPos(xs[i], -59, 18)) instanceof TrophyBlockEntity t) {
                            com.mojang.authlib.GameProfile p = i == 0 && me != null ? me
                                    : new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(who[i].getBytes()), who[i]);
                            t.engrave(new ModComponents.Trophy(who[i], i == 1 ? "Tetris" : "Snake", scores[i], i + 1, java.util.Optional.of(new ResolvableProfile(p))));
                        }
                    }
                    if (lvl.getBlockEntity(new BlockPos(4084, -59, 18)) instanceof TrophyBlockEntity t) {
                        t.engrave(new ModComponents.Trophy(who[0], "Breakout", 4410, 1, java.util.Optional.empty()));
                    }
                    // (the arcade's scoreboard: played to, each player once on it with their best - logged)
                    if (lvl.getBlockEntity(new BlockPos(4090, -60, 18)) instanceof ArcadeBlockEntity a && a.best(0) == 0) {
                        a.scored(0, 500, "Cy");
                        a.scored(0, 1200, "Ann");
                        a.scored(0, 900, "Bob");
                        a.scored(0, 700, "Cy");
                        a.scored(0, 300, "Dee");
                        a.scored(0, 1000, "Bob");
                        int bobPlace = a.claim(0, "Bob"), bobAgain = a.claim(0, "Bob"), dee = a.claim(0, "Dee");
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: scoreboard {} {} / {} {} / {} {}; Bob claims {} then {}, Dee {}",
                                a.top(0, 0), a.topBy(0, 0), a.top(0, 1), a.topBy(0, 1), a.top(0, 2), a.topBy(0, 2), bobPlace, bobAgain, dee);
                    }
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        if (mode.isEmpty()) return;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) return;
        if (mode.equals("t2spin") && ticks == 93) {
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                BlockPos at = new BlockPos(4084, -59, 18);
                TrophyBlock.cheer(lvl, at, lvl.getBlockState(at));
            });
        }
        if (mode.equals("t2trophy") && ticks == 99 && mc.level != null) {
            SkyBlocksMod.LOGGER.info("Shadered+ render test: trophies at {}: {} {} {}", spot, mc.level.getBlockState(new BlockPos(4074, -59, 18)),
                    mc.level.getBlockState(new BlockPos(4076, -59, 18)), mc.level.getBlockState(new BlockPos(4078, -59, 18)));
        }
    }
}
