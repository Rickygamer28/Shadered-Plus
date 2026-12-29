package com.example.skyblocks.client;

import com.example.skyblocks.ArcadeBlockEntity;
import com.example.skyblocks.GamingGearBlock;
import com.example.skyblocks.HologramBlockEntity;
import com.example.skyblocks.KeyPressPayload;
import com.example.skyblocks.SkyBlocksMod;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The render test's second round of screens and games (RenderTest): the big screen's hall of fame, a mob's hologram
 * walking, a trophy's confetti, a keyboard's keys lit by typing, and the desktop's wallpapers.
 */
final class ScreensTwoTest {
    private ScreensTwoTest() {}

    static final BlockPos CABINET = new BlockPos(3256, -60, 6), HOLO = new BlockPos(3262, -60, 6), TROPHY = new BlockPos(3267, -59, 6),
            KEYBOARD = new BlockPos(3272, -60, 6), PC = new BlockPos(3280, -60, 6);
    private static final String[] MODES = {"s2scores", "s2holo", "s2trophy", "s2keys", "s2wall1", "s2wall2", "s2wall3", "s2wall4"};
    private static String mode = "";

    static final String[] SCENE = {
            "forceload add 3244 -10 3290 20",
            "fill 3244 -61 -10 3290 -61 20 minecraft:smooth_stone", "fill 3244 -60 -10 3290 -45 20 minecraft:air",
            "fill 3250 -60 6 3253 -58 6 skyblocks:big_screen[facing=north,source=2]",
            "setblock 3256 -60 6 skyblocks:arcade[facing=north,half=lower]", "setblock 3256 -59 6 skyblocks:arcade[facing=north,half=upper]",
            "setblock 3262 -60 6 skyblocks:hologram_projector[motion=2]",
            "setblock 3267 -60 6 minecraft:polished_andesite", "setblock 3267 -59 6 skyblocks:trophy[facing=north]",
            "setblock 3272 -60 6 skyblocks:gaming_keyboard[facing=north]",
            "fill 3277 -60 7 3283 -57 7 minecraft:smooth_quartz",
            "setblock 3279 -60 6 skyblocks:gaming_monitor[facing=north]", "setblock 3280 -60 6 skyblocks:gaming_monitor[facing=north]",
            "setblock 3279 -59 6 skyblocks:gaming_monitor[facing=north]", "setblock 3280 -59 6 skyblocks:gaming_monitor[facing=north]",
            "setblock 3282 -60 6 skyblocks:gaming_pc[facing=north]",
    };

    static String setup(Minecraft mc, String where) {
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
                switch (m) {
                    case "s2scores" -> {
                        if (lvl.getBlockEntity(CABINET) instanceof ArcadeBlockEntity a && a.best(0) == 0) {
                            a.scored(0, 4820, "Ricky");
                            a.scored(2, 12650, "Nova_Star");
                            a.scored(5, 960, "Ricky");
                            a.scored(8, 318400, "PulseFan");
                            a.scored(10, 7750, "Card_Shark");
                        }
                    }
                    case "s2holo" -> {
                        if (lvl.getBlockEntity(HOLO) instanceof HologramBlockEntity h && !"minecraft:zombie".equals(h.mob())) h.setMob("minecraft:zombie");
                    }
                    default -> {
                        if (m.startsWith("s2wall")) {
                            BlockPos pc = new BlockPos(3282, -60, 6);
                            lvl.setBlock(pc, lvl.getBlockState(pc).setValue(GamingGearBlock.WALLPAPER, m.charAt(6) - '0'), 3);
                        }
                    }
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
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            switch (m) {
                case "s2trophy" -> {
                    if (ticks == 84 && !server.getPlayerList().getPlayers().isEmpty()) { // (right-clicked: a fanfare and confetti)
                        var p = server.getPlayerList().getPlayers().get(0);
                        lvl.getBlockState(TROPHY).useWithoutItem(lvl, p, new BlockHitResult(TROPHY.getCenter(), Direction.NORTH, TROPHY, false));
                    }
                }
                case "s2keys" -> {
                    // (someone typing "HI THERE" - as the server passes each key on to everyone near)
                    int[] keys = {2 * 14 + 6, 3 * 14 + 8, 4, 3 * 14 + 5, 2 * 14 + 6, 3 * 14 + 3, 3 * 14 + 4, 3 * 14 + 3};
                    if (ticks >= 84 && ticks < 84 + keys.length * 2 && (ticks - 84) % 2 == 0) {
                        PacketDistributor.sendToPlayersTrackingChunk(lvl, new ChunkPos(KEYBOARD), new KeyPressPayload(KEYBOARD, keys[(ticks - 84) / 2]));
                    }
                }
                case "s2scores" -> {
                    if (ticks == 99 && lvl.getBlockEntity(CABINET) instanceof ArcadeBlockEntity a) {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: hall of fame at {}: {} {} / {} {}", spot, a.best(0), a.bestBy(0), a.best(8), a.bestBy(8));
                    }
                }
                default -> {
                    if (ticks == 99 && m.startsWith("s2wall")) {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: desktop wallpaper at {}: {}", spot, lvl.getBlockState(PC).getValue(GamingGearBlock.WALLPAPER));
                    }
                }
            }
        });
    }
}
