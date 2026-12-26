package com.example.skyblocks.client;

import com.example.skyblocks.GalaxyProjectorBlock;
import com.example.skyblocks.GalaxyProjectorBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * The galaxy projector's sky, as the client knows it: its constellations (made up - each a line through a few stars, with
 * a name), how its sky turns (the same as shaders/core/galaxy_projector does: keep the two alike), and the constellation
 * you're looking at on a wall it lights - its name shown under the crosshair, and lit brighter in the projection.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class GalaxySky {
    private GalaxySky() {}

    /** A constellation: its name (a translation key's end), its middle (degrees round, and up) and its stars from there (degrees). */
    private record Constellation(String key, float az, float el, float[][] stars) {}

    private static final Constellation[] ALL = {
            new Constellation("kettle", 20, 35, new float[][] {{-9, -4}, {-6, 5}, {4, 6}, {8, -3}, {2, -8}, {-9, -4}, {-14, 1}}),
            new Constellation("fox", 95, 15, new float[][] {{-12, 2}, {-6, 6}, {0, 3}, {6, 6}, {11, 1}, {4, -5}, {-3, -6}}),
            new Constellation("lantern", 170, 50, new float[][] {{0, 12}, {0, 7}, {-5, 2}, {-4, -6}, {4, -6}, {5, 2}, {0, 7}}),
            new Constellation("twin_fish", 245, 10, new float[][] {{-13, -3}, {-8, 3}, {-3, -1}, {2, 1}, {7, -4}, {12, 2}}),
            new Constellation("ember_crown", 310, 40, new float[][] {{-10, -3}, {-7, 4}, {-3, -1}, {0, 6}, {3, -1}, {7, 4}, {10, -3}}),
            new Constellation("wanderer", 60, -25, new float[][] {{-4, 10}, {-1, 4}, {-6, -3}, {1, -1}, {5, -8}, {9, -5}}),
            new Constellation("hourglass", 200, -20, new float[][] {{-6, 8}, {6, 8}, {-6, -8}, {6, -8}, {-6, 8}}),
            new Constellation("heron", 285, -35, new float[][] {{-8, -9}, {-6, -1}, {-1, 3}, {5, 7}, {11, 6}, {4, 1}}),
    };
    public static final int MAX_STARS = 64;
    /** Their stars (unit directions, x y z each) and where each constellation ends among them, for the shader. */
    static final float[] STARS = new float[MAX_STARS * 3];
    static final float[] ENDS = new float[8];
    private static final Vec3[] MIDDLES = new Vec3[ALL.length];

    static {
        int n = 0;
        for (int c = 0; c < ALL.length; c++) {
            Constellation k = ALL[c];
            for (float[] s : k.stars) {
                Vec3 d = dir(k.az + s[0] / (float) Math.max(0.3, Math.cos(Math.toRadians(k.el))), k.el + s[1]);
                STARS[n * 3] = (float) d.x;
                STARS[n * 3 + 1] = (float) d.y;
                STARS[n * 3 + 2] = (float) d.z;
                n++;
            }
            ENDS[c] = n;
            MIDDLES[c] = dir(k.az, k.el);
        }
    }

    private static Vec3 dir(double azDeg, double elDeg) {
        double az = Math.toRadians(azDeg), el = Math.toRadians(elDeg);
        return new Vec3(Math.cos(el) * Math.cos(az), Math.sin(el), Math.cos(el) * Math.sin(az));
    }

    /** Whether a mode shows the stars (and so constellations and planets): not the sea's light. */
    public static boolean starry(int mode) {
        return mode != 2;
    }

    /**
     * A direction from the projector into its sky's own frame (where the stars are fixed): turning slowly about the
     * vertical; in the real night sky, turning with the world's time, about the north-south line, as the game's sky does.
     */
    static Vec3 frame(Vec3 d, int mode, float time, float celestial) {
        if (mode == GalaxyProjectorBlock.REAL_SKY) {
            double a = -celestial * Math.PI * 2;
            double c = Math.cos(a), s = Math.sin(a);
            return new Vec3(c * d.x - s * d.y, s * d.x + c * d.y, d.z);
        }
        double a = time * 0.035, c = Math.cos(a), s = Math.sin(a);
        return new Vec3(c * d.x - s * d.z, d.y, s * d.x + c * d.z);
    }

    /** (The render test: constellation c's middle, from the projector, in the world now - the frame turned back.) */
    static Vec3 middleNow(int c, int mode, float time, float celestial) {
        Vec3 m = MIDDLES[c];
        if (mode == GalaxyProjectorBlock.REAL_SKY) {
            double a = celestial * Math.PI * 2, co = Math.cos(a), si = Math.sin(a);
            return new Vec3(co * m.x - si * m.y, si * m.x + co * m.y, m.z);
        }
        double a = -time * 0.035, co = Math.cos(a), si = Math.sin(a);
        return new Vec3(co * m.x - si * m.z, m.y, si * m.x + co * m.z);
    }

    /** The constellation you're looking at (on a wall a projector lights), as worked out each tick. */
    private static int hovered = -1;
    @Nullable
    private static BlockPos hoveredAt;

    /** Which constellation is lit brighter in this projector's light (-1 none). */
    static int hoveredFor(BlockPos projector) {
        return projector.equals(hoveredAt) ? hovered : -1;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        hovered = -1;
        hoveredAt = null;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || GalaxyProjectorRenderer.drawn().isEmpty()) {
            return;
        }
        // (its own look, further than your reach - a constellation is usually across the room)
        HitResult hit = mc.player.pick(GalaxyProjectorRenderer.RANGE * 2.0, 1.0F, false);
        if (!(hit instanceof BlockHitResult bhr) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        Vec3 p = bhr.getLocation();
        // a lit projector near what you're looking at, set to show constellations
        int r = GalaxyProjectorRenderer.RANGE;
        double best = Double.MAX_VALUE;
        BlockPos found = null;
        for (BlockPos q : GalaxyProjectorRenderer.drawn()) { // (the projectors drawn lately - not every block round you)
            BlockState s = level.getBlockState(q);
            if (s.getBlock() instanceof GalaxyProjectorBlock && s.getValue(GalaxyProjectorBlock.LIT) && starry(s.getValue(GalaxyProjectorBlock.MODE))
                    && level.getBlockEntity(q) instanceof GalaxyProjectorBlockEntity be && be.constellations()) {
                double d = q.getCenter().distanceToSqr(p);
                if (d < best && d < r * r) {
                    best = d;
                    found = q.immutable();
                }
            }
        }
        if (found == null) {
            return;
        }
        BlockState s = level.getBlockState(found);
        Vec3 lens = new Vec3(found.getX() + 0.5, found.getY() + 0.45, found.getZ() + 0.5);
        Vec3 d = frame(p.subtract(lens).normalize(), s.getValue(GalaxyProjectorBlock.MODE), (float) LavaLampRenderer.seconds(), level.getTimeOfDay(1.0F));
        int pick = -1;
        double close = Math.cos(Math.toRadians(16));
        for (int c = 0; c < MIDDLES.length; c++) {
            double dot = d.dot(MIDDLES[c]);
            if (dot > close) {
                close = dot;
                pick = c;
            }
        }
        hovered = pick;
        hoveredAt = pick >= 0 ? found : null;
    }

    /** Its name, under the crosshair. */
    @SubscribeEvent
    public static void onHud(RenderGuiEvent.Post event) {
        if (hovered < 0 || Minecraft.getInstance().options.hideGui) {
            return;
        }
        var g = event.getGuiGraphics();
        var font = Minecraft.getInstance().font;
        Component name = Component.translatable("constellation.skyblocks." + ALL[hovered].key);
        g.drawCenteredString(font, name, g.guiWidth() / 2, g.guiHeight() / 2 + 12, 0xFFD8E4FF);
    }
}
