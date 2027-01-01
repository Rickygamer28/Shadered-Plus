package com.example.skyblocks.client;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A laser projector writing text (from a named name tag) on the wall in front of it: each letter drawn in glowing lines
 * (a little line font of its own: letters, numbers and a few marks), its colour or a rainbow along the letters, a
 * shimmer running through them - and the one beam from its lens racing along the lines, as a laser drawing them would.
 */
final class LaserText {
    private LaserText() {}

    /** Each character's lines, on a grid 4 wide and 6 high: polylines of x, y, x, y ... */
    private static final java.util.Map<Character, float[][]> FONT = new java.util.HashMap<>();

    private static void g(char c, float[]... lines) {
        FONT.put(c, lines);
    }

    private static float[] l(float... p) {
        return p;
    }

    static {
        float[] o = l(1, 0, 0, 1, 0, 5, 1, 6, 3, 6, 4, 5, 4, 1, 3, 0, 1, 0);
        float[] p = l(0, 0, 0, 6, 3, 6, 4, 5, 4, 4, 3, 3, 0, 3);
        g('A', l(0, 0, 0, 4, 2, 6, 4, 4, 4, 0), l(0, 3, 4, 3));
        g('B', l(0, 0, 0, 6, 3, 6, 4, 5, 4, 4, 3, 3, 0, 3), l(3, 3, 4, 2, 4, 1, 3, 0, 0, 0));
        g('C', l(4, 6, 1, 6, 0, 5, 0, 1, 1, 0, 4, 0));
        g('D', l(0, 0, 0, 6, 2, 6, 4, 4, 4, 2, 2, 0, 0, 0));
        g('E', l(4, 6, 0, 6, 0, 0, 4, 0), l(0, 3, 3, 3));
        g('F', l(4, 6, 0, 6, 0, 0), l(0, 3, 3, 3));
        g('G', l(4, 5, 3, 6, 1, 6, 0, 5, 0, 1, 1, 0, 3, 0, 4, 1, 4, 3, 2, 3));
        g('H', l(0, 0, 0, 6), l(4, 0, 4, 6), l(0, 3, 4, 3));
        g('I', l(1, 6, 3, 6), l(2, 6, 2, 0), l(1, 0, 3, 0));
        g('J', l(4, 6, 4, 1, 3, 0, 1, 0, 0, 1));
        g('K', l(0, 0, 0, 6), l(4, 6, 0, 2), l(1, 3, 4, 0));
        g('L', l(0, 6, 0, 0, 4, 0));
        g('M', l(0, 0, 0, 6, 2, 3, 4, 6, 4, 0));
        g('N', l(0, 0, 0, 6, 4, 0, 4, 6));
        g('O', o);
        g('P', p);
        g('Q', o, l(2, 2, 4, 0));
        g('R', p, l(2, 3, 4, 0));
        g('S', l(4, 5, 3, 6, 1, 6, 0, 5, 0, 4, 1, 3, 3, 3, 4, 2, 4, 1, 3, 0, 1, 0, 0, 1));
        g('T', l(0, 6, 4, 6), l(2, 6, 2, 0));
        g('U', l(0, 6, 0, 1, 1, 0, 3, 0, 4, 1, 4, 6));
        g('V', l(0, 6, 2, 0, 4, 6));
        g('W', l(0, 6, 1, 0, 2, 3, 3, 0, 4, 6));
        g('X', l(0, 0, 4, 6), l(0, 6, 4, 0));
        g('Y', l(0, 6, 2, 3, 4, 6), l(2, 3, 2, 0));
        g('Z', l(0, 6, 4, 6, 0, 0, 4, 0));
        g('0', o, l(0, 1, 4, 5));
        g('1', l(1, 5, 2, 6, 2, 0), l(1, 0, 3, 0));
        g('2', l(0, 5, 1, 6, 3, 6, 4, 5, 4, 4, 0, 0, 4, 0));
        g('3', l(0, 5, 1, 6, 3, 6, 4, 5, 4, 4, 3, 3, 2, 3), l(3, 3, 4, 2, 4, 1, 3, 0, 1, 0, 0, 1));
        g('4', l(3, 0, 3, 6, 0, 2, 4, 2));
        g('5', l(4, 6, 0, 6, 0, 3, 3, 3, 4, 2, 4, 1, 3, 0, 0, 0));
        g('6', l(4, 6, 1, 6, 0, 5, 0, 1, 1, 0, 3, 0, 4, 1, 4, 2, 3, 3, 0, 3));
        g('7', l(0, 6, 4, 6, 1, 0));
        g('8', l(1, 3, 0, 4, 0, 5, 1, 6, 3, 6, 4, 5, 4, 4, 3, 3, 1, 3, 0, 2, 0, 1, 1, 0, 3, 0, 4, 1, 4, 2, 3, 3));
        g('9', l(0, 0, 3, 0, 4, 1, 4, 5, 3, 6, 1, 6, 0, 5, 0, 4, 1, 3, 4, 3));
        g('!', l(2, 6, 2, 2), l(2, 0.5F, 2, 0));
        g('?', l(0, 5, 1, 6, 3, 6, 4, 5, 4, 4, 2, 3, 2, 2), l(2, 0.5F, 2, 0));
        g('.', l(2, 0.5F, 2, 0));
        g(',', l(2, 0.6F, 1.5F, -0.6F));
        g('-', l(1, 3, 3, 3));
        g('\'', l(2, 6, 2, 4.6F));
        g(':', l(2, 4, 2, 3.5F), l(2, 1.5F, 2, 1));
        g('+', l(0, 3, 4, 3), l(2, 1, 2, 5));
        g('<', l(4, 6, 0, 3, 4, 0));
        g('>', l(0, 6, 4, 3, 0, 0));
        g('/', l(0, 0, 4, 6));
        g('#', l(1, 0, 1, 6), l(3, 0, 3, 6), l(0, 2, 4, 2), l(0, 4, 4, 4));
        g('*', l(2, 1, 2, 5), l(0, 2, 4, 4), l(0, 4, 4, 2));
        g('&', l(4, 0, 1, 4, 1, 5, 2, 6, 3, 5, 3, 4, 0, 2, 0, 1, 1, 0, 2, 0, 4, 2));
    }

    static void write(FloatArrayList vc, Matrix4f m, BlockPos pos, Level level, BeamHits hits, long tick, Vec3 lens, Vector3f f, Vector3f u,
                      String text, float t, float[] fixed, float strength, Vec3 cam) {
        // where it's written: on what's straight ahead (else in the air, a way out), facing back towards the projector
        Vec3 ahead = new Vec3(f.x(), f.y(), f.z());
        double reach = 16.0;
        Vec3 at = hits.land(level, 0, lens, ahead, reach, tick);
        Vec3 n;
        if (at == null) {
            at = lens.add(ahead.scale(6.0));
            n = ahead.scale(-1.0);
        } else {
            n = Vec3.atLowerCornerOf(hits.face(0).getNormal());
        }
        Vec3 up = Math.abs(n.y) < 0.5 ? new Vec3(0, 1, 0) : new Vec3(u.x(), u.y(), u.z());
        Vec3 right = n.scale(-1.0).cross(up).normalize();
        up = right.cross(n.scale(-1.0)).normalize();
        double dist = at.distanceTo(lens);
        String s = text.toUpperCase(java.util.Locale.ROOT);
        double h = Math.max(0.5, Math.min(1.5, dist * 0.2)), adv = h * 5.0 / 6.0;
        double width = s.length() * adv - adv / 5.0;
        if (width > 10.0) {
            h *= 10.0 / width;
            adv = h * 5.0 / 6.0;
            width = 10.0;
        }
        double unit = h / 6.0;
        // (on a wall: written just above where it's aimed - a projector low down writes up the wall, not into the floor)
        double lift = Math.abs(n.y) < 0.5 ? 0.15 : -h / 2.0;
        Vec3 origin = at.add(n.scale(0.03)).subtract(right.scale(width / 2.0)).add(up.scale(lift));
        // (every line's ends, in order - the racing beam runs along them all)
        java.util.List<Vec3> path = new java.util.ArrayList<>();
        for (int c = 0; c < s.length(); c++) {
            float[][] glyph = FONT.get(s.charAt(c));
            if (glyph == null) continue;
            float[] col = fixed != null ? fixed : LaserProjectorRenderer.hue(c * 0.09F + t * 0.05F);
            Vec3 base = origin.add(right.scale(c * adv));
            for (float[] line : glyph) {
                for (int k = 0; k + 3 < line.length; k += 2) {
                    Vec3 a = base.add(right.scale(line[k] * unit)).add(up.scale(line[k + 1] * unit));
                    Vec3 b = base.add(right.scale(line[k + 2] * unit)).add(up.scale(line[k + 3] * unit));
                    float shimmer = 0.75F + 0.25F * (float) Math.sin(t * 6.0F - c * 0.7F - k);
                    LaserProjectorRenderer.beam(vc, m, pos, a, b, cam, col, Math.min(1.0F, 0.95F * shimmer));
                    path.add(a);
                    path.add(b);
                }
            }
        }
        if (path.isEmpty()) return;
        // the beam drawing it: from the lens, racing along the lines (round them all twice a second)
        float run = (t * 2.0F) % 1.0F * (path.size() / 2);
        int seg = Math.min(path.size() / 2 - 1, (int) run);
        Vec3 p = path.get(seg * 2).lerp(path.get(seg * 2 + 1), run - seg);
        float[] col = fixed != null ? fixed : LaserProjectorRenderer.hue(t * 0.05F);
        LaserProjectorRenderer.beam(vc, m, pos, lens, p, cam, col, strength);
        LaserProjectorRenderer.spot(vc, m, pos, p, cam, col, 0.9F);
    }
}
