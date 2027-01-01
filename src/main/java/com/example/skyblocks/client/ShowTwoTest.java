package com.example.skyblocks.client;

import com.example.skyblocks.LaserProjectorBlockEntity;
import com.example.skyblocks.SpotlightBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * The render test's second round of the stage show (RenderTest): a disco ball lowered on its chain in a room; a stage's
 * curtains closed, half open and open, and its confetti cannons going off; spotlights swaying to music, one strobing on a
 * beat; a laser projector writing on a wall; crystal jellies at night and moon jellies gathered up to their food.
 */
final class ShowTwoTest {
    private ShowTwoTest() {}

    private static final String[] MODES = {"s2disco", "s2closed", "s2half", "s2open", "s2confetti", "s2spot", "s2laser", "s2jelly"};
    private static String mode = "";
    private static final BlockPos LASER = new BlockPos(4212, -60, 2), STROBE = new BlockPos(4198, -60, 14), FED = new BlockPos(4229, -60, 4);

    static final String[] SCENE = {
            "forceload add 4176 -12 4240 24",
            "fill 4176 -61 -12 4240 -61 24 minecraft:smooth_stone", "fill 4176 -60 -12 4240 -40 24 minecraft:air",
            // a room, a disco ball hung from its ceiling
            "fill 4179 -61 -1 4190 -54 10 minecraft:quartz_bricks", "fill 4180 -60 -1 4189 -55 9 minecraft:air",
            "setblock 4184 -55 5 skyblocks:disco_ball",
            // a stage, curtains along its north side, a plushie on it
            "fill 4196 -60 4 4200 -60 6 skyblocks:stage[curtain=3]", "setblock 4198 -59 5 skyblocks:plushie_cat",
            // spotlights in a row (the middle one strobing)
            "setblock 4196 -60 14 skyblocks:spotlight[facing=up]", "setblock 4198 -60 14 skyblocks:spotlight[facing=up]",
            "setblock 4200 -60 14 skyblocks:spotlight[facing=up]",
            // a laser projector facing a wall
            "fill 4205 -60 -4 4219 -54 -4 minecraft:black_concrete", "setblock 4212 -60 2 skyblocks:laser_projector[facing=north]",
            "setblock 4208 -57 -3 skyblocks:laser_projector[facing=south]{pattern:1}",
            // jellyfish tanks: crystal jellies, and moon jellies to be fed
            "setblock 4226 -60 4 skyblocks:jellyfish_tank[half=lower,kind=3]", "setblock 4226 -59 4 skyblocks:jellyfish_tank[half=upper,kind=3]",
            "setblock 4229 -60 4 skyblocks:jellyfish_tank[half=lower,kind=0]", "setblock 4229 -59 4 skyblocks:jellyfish_tank[half=upper,kind=0]",
    };

    static String setup(Minecraft mc, String where) {
        mode = "";
        DiscoBallRenderer.testDrop = -1.0F;
        StageRenderer.testCurtain = -1.0F;
        StageRenderer.testConfettiAt = -1;
        SpotlightRenderer.testMusic = -1.0F;
        SpotlightRenderer.testFlashAt = -1;
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        DiscoBallRenderer.testDrop = mode.equals("s2disco") ? 1.6F : -1.0F;
        StageRenderer.testCurtain = switch (mode) {
            case "s2closed" -> 0.0F;
            case "s2half" -> 0.5F;
            case "s2open", "s2confetti" -> 1.0F;
            default -> -1.0F;
        };
        SpotlightRenderer.testMusic = mode.equals("s2spot") ? 0.6F : -1.0F;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            String m = mode;
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                if (m.equals("s2laser") && lvl.getBlockEntity(LASER) instanceof LaserProjectorBlockEntity l) {
                    l.setText("Shadered+ 2027!");
                }
                if (m.equals("s2spot") && lvl.getBlockEntity(STROBE) instanceof SpotlightBlockEntity s) {
                    s.setStrobe(true);
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        if (mode.isEmpty() || mc.level == null) return;
        long now = mc.level.getGameTime();
        if (mode.equals("s2confetti") && ticks == 90) StageRenderer.testConfettiAt = now + 2;
        if (mode.equals("s2spot") && ticks >= 90 && ticks % 3 == 0) SpotlightRenderer.testFlashAt = now + 1; // (beats coming fast)
        if (mode.equals("s2jelly") && ticks == 30) JellyTankRenderer.feed(FED, 417);

    }
}
