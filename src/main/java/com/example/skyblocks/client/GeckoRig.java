package com.example.skyblocks.client;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * The terrarium gecko's poses (its skeleton: GeckoMesh), worked out from what it's doing: walking as lizards do - its
 * body bending side to side in an S, its legs going in diagonal pairs, each swung forward lifted and planted, its tail
 * waving after it; stood still, breathing, its throat pumping, looking round; stalking low with its tail tip twitching;
 * lunging; curled up asleep, its tail wrapped round.
 */
final class GeckoRig {
    private GeckoRig() {}

    /** What one gecko's doing this frame. */
    static final class State {
        /** Through its stride (cycles); how much it's walking (0 still .. 1). */
        float cycle, move;
        /** Seconds (its own clock: breathing, looking round). */
        float time;
        /** Its head turned (degrees, + to its left). */
        float look;
        /** Low and stalking (0 .. 1); asleep, curled (0 .. 1); lunging (0 .. 1). */
        float crouch, sleep, lunge;
        float seed;
    }

    private static final String[] SPINE = {"spine.004", "spine.003", "spine.002", "spine.001"};
    private static final String[] TAIL = {"tail.001", "tail.002", "tail.003", "tail.004", "tail.005", "tail.006", "tail.007", "tail.008", "tail.009"};
    /** Front left, front right, back left, back right: the upper leg, the lower leg, the foot. */
    private static final String[][] LEGS = {{"leg.humerus.L", "leg.radius.L", "foot.front.L"}, {"leg.humerus.R", "leg.radius.R", "foot.front.R"},
            {"leg.femur.L", "leg.tibia.L.", "foot.hind.L"}, {"leg.femur.R", "leg.tibia.R", "foot.hind.R"}};
    /** Each leg's place in the stride (diagonal pairs: front left with back right). */
    private static final float[] LEG_PHASE = {0.0F, 0.5F, 0.5F, 0.0F};

    /** The bones' matrices (model space at rest -> posed), worked out into out (one per bone, GeckoMesh's order). */
    static void pose(GeckoMesh mesh, State s, Matrix4f[] out, Matrix4f[] local, boolean[] done) {
        int n = mesh.parent.length;
        for (int i = 0; i < n; i++) {
            local[i].identity();
            done[i] = false;
        }
        float tau = Mth.TWO_PI, ph = s.cycle * tau, mv = s.move, sl = s.sleep;
        // the S of its body: hips one way, shoulders the other, a node in the middle - and the head held steady
        float bend = 11.0F * mv * Mth.sin(ph);
        turn(mesh, local, "spine.004", bend - 16.0F * sl, 0, 0);
        turn(mesh, local, "spine.003", -bend * 0.7F - 10.0F * sl, 0, 0);
        turn(mesh, local, "spine.002", -bend * 0.7F - 10.0F * sl, 0, 0);
        turn(mesh, local, "spine.001", -bend * 0.3F - 8.0F * sl, 0, 0);
        // its head: steady against the bend, turned to look about, pressed down asleep, out in a lunge
        float breathe = Mth.sin(s.time * 2.2F + s.seed * 6.0F);
        turn(mesh, local, "head.001", bend * 0.5F + s.look - 22.0F * sl, 6.0F * sl - 8.0F * s.lunge + 2.0F * s.crouch, 0);
        turn(mesh, local, "head.002", 0, 3.0F * s.lunge, 0);
        // its throat, pumping as it breathes (quick, little)
        turn(mesh, local, "throat", 0, -4.0F * Math.max(0, Mth.sin(s.time * 7.0F + s.seed * 3.0F)), 0);
        // its tail: following its hips, a wave running down it as it walks, swaying gently stood still; curled asleep; its tip twitching stalking
        float sway = Mth.sin(s.time * 0.9F + s.seed * 5.0F) * 4.0F * (1 - mv) * (1 - sl);
        for (int k = 0; k < TAIL.length; k++) {
            float wave = 9.0F * mv * Mth.sin(ph - 0.6F * (k + 1)) * (0.6F + 0.08F * k) + sway * (0.4F + 0.1F * k);
            float curl = sl * (k < 2 ? 14.0F : 26.0F);
            float twitch = k >= 7 ? s.crouch * 18.0F * Mth.sin(s.time * 14.0F + k) : 0.0F;
            turn(mesh, local, TAIL[k], (k == 0 ? bend : 0) + wave + curl + twitch, k == 0 ? -3.0F * s.crouch : 0, 0);
        }
        // its legs: each through its stride - planted and swept back, then lifted, swung forward and set down; tucked in asleep
        for (int i = 0; i < 4; i++) {
            boolean left = i % 2 == 0, front = i < 2;
            float p = (s.cycle + LEG_PHASE[i]) * tau;
            float swing = Mth.cos(p) * 26.0F * mv; // (forward at +)
            float lift = Math.max(0.0F, Mth.sin(p)) * 28.0F * mv; // (lifted as it swings forward)
            float tuck = sl * (front ? -30.0F : 30.0F) + s.crouch * (front ? 6.0F : -6.0F);
            float side = left ? 1.0F : -1.0F;
            // (upper leg: turned forward about the vertical, raised about the body's length; lower leg bent back down under it)
            turn(mesh, local, LEGS[i][0], -side * (swing + tuck), 0, side * (lift - 8.0F * s.crouch));
            turn(mesh, local, LEGS[i][1], 0, 0, -side * lift * 0.7F);
            turn(mesh, local, LEGS[i][2], 0, 0, -side * lift * 0.3F);
        }
        for (int i = 0; i < n; i++) global(mesh, i, local, out, done);
    }

    private static void turn(GeckoMesh mesh, Matrix4f[] local, String bone, float yaw, float pitch, float roll) {
        Integer i = mesh.bones.get(bone);
        if (i == null) return;
        float[] at = mesh.joint[i];
        local[i].translation(at[0], at[1], at[2]).rotateY(yaw * Mth.DEG_TO_RAD).rotateX(pitch * Mth.DEG_TO_RAD).rotateZ(roll * Mth.DEG_TO_RAD)
                .translate(-at[0], -at[1], -at[2]);
    }

    private static void global(GeckoMesh mesh, int i, Matrix4f[] local, Matrix4f[] out, boolean[] done) {
        if (done[i]) return;
        int p = mesh.parent[i];
        if (p >= 0) {
            global(mesh, p, local, out, done);
            out[p].mul(local[i], out[i]);
        } else {
            out[i].set(local[i]);
        }
        done[i] = true;
    }
}
