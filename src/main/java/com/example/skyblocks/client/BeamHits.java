package com.example.skyblocks.client;

import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Where a light's beams land, worked out by a ray through the world once a tick (or sooner, if a beam has turned more
 * than a little since) rather than every frame: in between, each beam meets the face it last hit - its plane - exactly
 * where it points now, so a spot slides smoothly along a wall. (Rounding a corner, it's at most a tick behind.)
 * Used by the disco ball and the laser projector.
 */
final class BeamHits {
    private final long[] castAt;
    private final boolean[] hit;
    private final float[] plane; // (per beam: the face's normal x, y, z, its distance from the origin, the direction cast then x, y, z)
    private final Direction[] face;

    BeamHits(int beams) {
        castAt = new long[beams];
        java.util.Arrays.fill(castAt, Long.MIN_VALUE);
        hit = new boolean[beams];
        plane = new float[beams * 7];
        face = new Direction[beams];
    }

    int size() {
        return hit.length;
    }

    /** The face beam i landed on (valid after land() gave a point). */
    Direction face(int i) {
        return face[i];
    }

    /** Where beam i, from `from` along the unit direction `dir`, lands within reach - null if it doesn't. */
    Vec3 land(Level level, int i, Vec3 from, Vec3 dir, double reach, long tick) {
        int o = i * 7;
        boolean turned = dir.x * plane[o + 4] + dir.y * plane[o + 5] + dir.z * plane[o + 6] < 0.9994; // (more than 2 degrees)
        if (castAt[i] != tick || turned) {
            return cast(level, i, from, dir, reach, tick);
        }
        if (!hit[i]) {
            return null;
        }
        double facing = dir.x * plane[o] + dir.y * plane[o + 1] + dir.z * plane[o + 2];
        if (facing > -1.0e-4) {
            return cast(level, i, from, dir, reach, tick); // (turned to run along the face, or away)
        }
        double t = (plane[o + 3] - (from.x * plane[o] + from.y * plane[o + 1] + from.z * plane[o + 2])) / facing;
        if (t < 0.0 || t > reach) {
            return cast(level, i, from, dir, reach, tick);
        }
        return from.add(dir.scale(t));
    }

    private Vec3 cast(Level level, int i, Vec3 from, Vec3 dir, double reach, long tick) {
        int o = i * 7;
        castAt[i] = tick;
        plane[o + 4] = (float) dir.x;
        plane[o + 5] = (float) dir.y;
        plane[o + 6] = (float) dir.z;
        BlockHitResult r = level.clip(new ClipContext(from, from.add(dir.scale(reach)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
                CollisionContext.empty()));
        hit[i] = r.getType() == HitResult.Type.BLOCK;
        if (!hit[i]) {
            return null;
        }
        Direction d = r.getDirection();
        Vec3 p = r.getLocation();
        face[i] = d;
        plane[o] = d.getStepX();
        plane[o + 1] = d.getStepY();
        plane[o + 2] = d.getStepZ();
        plane[o + 3] = (float) (p.x * d.getStepX() + p.y * d.getStepY() + p.z * d.getStepZ());
        return p;
    }
}
