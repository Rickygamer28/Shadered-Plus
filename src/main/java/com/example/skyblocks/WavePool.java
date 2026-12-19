package com.example.skyblocks;

import java.util.ArrayDeque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;

/**
 * The wave machine's pool: the still water surface in front of it (water with no water over it, all at one level,
 * joined to the machine's front), and its waves - the same sums on both sides, the server pushing what floats along
 * with them, the client drawing them (client/WaveMachineRenderer).
 */
public final class WavePool {
    public static final int MAX_CELLS = 1024, REACH = 40;
    /** How high (blocks, crest to still water) by size: off, ripples, waves, big waves; how fast by speed. */
    public static final float[] HEIGHT = {0.0F, 0.07F, 0.2F, 0.34F};
    public static final float[] SPEED = {0.7F, 1.0F, 1.4F};

    /** The surface: one level (y, the water blocks'), its cells and how far each is from the pool's edge (0 .. 3). */
    public record Surface(int y, int minX, int minZ, int sizeX, int sizeZ, byte[] edge, int count) {
        public boolean has(int x, int z) {
            int i = x - minX, j = z - minZ;
            return i >= 0 && j >= 0 && i < sizeX && j < sizeZ && edge[i + j * sizeX] > 0;
        }

        /** 1 .. 4 in the pool (1 at its edge), 0 not. */
        public int edgeAt(int x, int z) {
            int i = x - minX, j = z - minZ;
            return i >= 0 && j >= 0 && i < sizeX && j < sizeZ ? edge[i + j * sizeX] : 0;
        }
    }

    private WavePool() {}

    private static boolean surfaceWater(Level level, BlockPos p) {
        FluidState f = level.getFluidState(p);
        return f.is(FluidTags.WATER) && f.isSource() && !level.getFluidState(p.above()).is(FluidTags.WATER);
    }

    /** The pool in front of a machine (its front block, or the one under that), or null if there's none. */
    public static Surface scan(Level level, BlockPos machine, Direction facing) {
        BlockPos start = machine.relative(facing);
        if (!surfaceWater(level, start)) {
            start = start.below();
            if (!surfaceWater(level, start)) return null;
        }
        int y = start.getY();
        int n = REACH * 2 + 1;
        byte[] seen = new byte[n * n];
        int ox = machine.getX() - REACH, oz = machine.getZ() - REACH;
        ArrayDeque<long[]> queue = new ArrayDeque<>();
        queue.add(new long[] {start.getX(), start.getZ()});
        seen[(start.getX() - ox) + (start.getZ() - oz) * n] = 1;
        int count = 0, minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        while (!queue.isEmpty() && count < MAX_CELLS) {
            long[] c = queue.poll();
            int x = (int) c[0], z = (int) c[1];
            count++;
            minX = Math.min(minX, x);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxZ = Math.max(maxZ, z);
            seen[(x - ox) + (z - oz) * n] = 2;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int nx = x + d.getStepX(), nz = z + d.getStepZ();
                if (nx < ox || nz < oz || nx >= ox + n || nz >= oz + n || seen[(nx - ox) + (nz - oz) * n] != 0) continue;
                seen[(nx - ox) + (nz - oz) * n] = 1;
                if (surfaceWater(level, m.set(nx, y, nz))) queue.add(new long[] {nx, nz});
                else seen[(nx - ox) + (nz - oz) * n] = 3;
            }
        }
        if (count == 0) return null;
        int sx = maxX - minX + 1, sz = maxZ - minZ + 1;
        byte[] edge = new byte[sx * sz];
        for (int i = 0; i < sx; i++) {
            for (int j = 0; j < sz; j++) {
                int wx = minX + i, wz = minZ + j;
                if (seen[(wx - ox) + (wz - oz) * n] == 2) edge[i + j * sx] = 4;
            }
        }
        // how far from the edge (1 at it): three passes inward
        for (int pass = 1; pass <= 3; pass++) {
            byte[] next = edge.clone();
            for (int i = 0; i < sx; i++) {
                for (int j = 0; j < sz; j++) {
                    if (edge[i + j * sx] < pass) continue;
                    boolean border = false;
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        int a = i + d.getStepX(), b = j + d.getStepZ();
                        int e = a < 0 || b < 0 || a >= sx || b >= sz ? 0 : edge[a + b * sx];
                        if (e < pass) border = true;
                    }
                    if (border) next[i + j * sx] = (byte) pass;
                }
            }
            edge = next;
        }
        return new Surface(y, minX, minZ, sx, sz, edge, count);
    }

    /**
     * The water's height over still water (blocks) at a place, at a time (ticks): waves rolling away from the machine,
     * crests sharp and troughs long, smaller waves across them, calm at the pool's edge.
     */
    public static float height(BlockPos machine, Direction facing, int size, int speed, double x, double z, double t, float calm) {
        float a = HEIGHT[Mth.clamp(size, 0, 3)];
        if (a <= 0.0F) return 0.0F;
        float sp = SPEED[Mth.clamp(speed, 0, 2)];
        double dx = x - (machine.getX() + 0.5), dz = z - (machine.getZ() + 0.5);
        double s = dx * facing.getStepX() + dz * facing.getStepZ();   // away from it
        double l = dx * -facing.getStepZ() + dz * facing.getStepX();  // across
        double ph = s * 0.75 - t * 0.08 * sp + 0.25 * Math.sin(l * 0.35);
        double main = (Math.exp(Math.sin(ph) - 1.0) - 0.1353) / 0.8647;  // 0 .. 1, sharp crests
        double cross = 0.5 + 0.5 * Math.sin(s * 1.9 + l * 0.8 - t * 0.11 * sp);
        double fine = 0.5 + 0.5 * Math.sin(s * 3.7 - l * 2.3 - t * 0.17 * sp);
        return (float) (a * calm * (main * 0.78 + cross * 0.15 + fine * 0.07));
    }

    /** How crested it is there (0 .. 1): where foam goes. */
    public static float crest(BlockPos machine, Direction facing, int speed, double x, double z, double t) {
        float sp = SPEED[Mth.clamp(speed, 0, 2)];
        double dx = x - (machine.getX() + 0.5), dz = z - (machine.getZ() + 0.5);
        double s = dx * facing.getStepX() + dz * facing.getStepZ(), l = dx * -facing.getStepZ() + dz * facing.getStepX();
        double ph = s * 0.75 - t * 0.08 * sp + 0.25 * Math.sin(l * 0.35);
        return (float) Mth.clamp((Math.sin(ph) - 0.8) / 0.18, 0.0, 1.0);
    }

    /** Calm near the edge: 0 at the wall .. 1 three blocks in, smoothly (between cells too). */
    public static float calm(Surface s, double x, double z) {
        int cx = Mth.floor(x), cz = Mth.floor(z);
        double fx = x - cx - 0.5, fz = z - cz - 0.5;
        int ax = fx < 0 ? cx - 1 : cx, az = fz < 0 ? cz - 1 : cz;
        double tx = fx < 0 ? fx + 1.0 : fx, tz = fz < 0 ? fz + 1.0 : fz;
        float e00 = s.edgeAt(ax, az), e10 = s.edgeAt(ax + 1, az), e01 = s.edgeAt(ax, az + 1), e11 = s.edgeAt(ax + 1, az + 1);
        double e = Mth.lerp(tz, Mth.lerp(tx, e00, e10), Mth.lerp(tx, e01, e11));
        double k = Mth.clamp((e - 0.5) / 3.0, 0.0, 1.0);
        return (float) (k * k * (3.0 - 2.0 * k));
    }
}
