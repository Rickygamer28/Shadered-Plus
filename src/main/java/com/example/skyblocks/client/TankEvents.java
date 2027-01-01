package com.example.skyblocks.client;

/**
 * What's been done lately to the small tanks or the jellyfish tanks (a tap on the glass, food sprinkled in), kept in a
 * few slots for their shaders: a tank with something going on carries its slot's number in its vertices (0: nothing),
 * and the slots' numbers go to the shader once a frame - so every tank is still drawn in one batch.
 * <p>
 * Per slot, 8 floats: the tap's x, y, z (in the tank's own space) and how long ago (seconds; -1 none), the food's x, z,
 * how long ago (-1 none) and its seed.
 */
final class TankEvents {
    static final int SLOTS = 8;
    private final long[] key = new long[SLOTS];
    private final boolean[] used = new boolean[SLOTS];
    private final float[] tapAt = new float[SLOTS * 3], foodAt = new float[SLOTS * 2], foodSeed = new float[SLOTS];
    private final float[] tapT = new float[SLOTS], foodT = new float[SLOTS];
    private final float tapKeep, foodKeep;
    final float[] uniform = new float[SLOTS * 8];

    TankEvents(float tapKeep, float foodKeep) {
        this.tapKeep = tapKeep;
        this.foodKeep = foodKeep;
    }

    private static float age(float now, float then) {
        return then < 0.0F || now < then ? -1.0F : now - then; // (the clock wraps every hour: then it's over)
    }

    private boolean live(int s, float now) {
        float a = age(now, tapT[s]), b = age(now, foodT[s]);
        return used[s] && ((a >= 0.0F && a < tapKeep) || (b >= 0.0F && b < foodKeep));
    }

    private int claim(long k, float now) {
        int free = -1, oldest = 0;
        float oldestT = Float.MAX_VALUE;
        for (int s = 0; s < SLOTS; s++) {
            if (used[s] && key[s] == k) {
                return s;
            }
            if (!live(s, now)) {
                if (free < 0) free = s;
            } else {
                float t = Math.max(tapT[s], foodT[s]);
                if (t < oldestT) {
                    oldestT = t;
                    oldest = s;
                }
            }
        }
        int s = free >= 0 ? free : oldest;
        used[s] = true;
        key[s] = k;
        tapT[s] = -1.0F;
        foodT[s] = -1.0F;
        return s;
    }

    void tap(long k, float x, float y, float z) {
        float now = LavaLampRenderer.seconds();
        int s = claim(k, now);
        tapAt[s * 3] = x;
        tapAt[s * 3 + 1] = y;
        tapAt[s * 3 + 2] = z;
        tapT[s] = now;
    }

    void food(long k, float x, float z, int seed) {
        float now = LavaLampRenderer.seconds();
        int s = claim(k, now);
        foodAt[s * 2] = x;
        foodAt[s * 2 + 1] = z;
        foodSeed[s] = (seed & 1023) / 1024.0F;
        foodT[s] = now;
    }

    /** Koi that know someone come up to them at the edge (as to food, but nothing thrown in: a seed below 0). */
    void greet(long k, float x, float z) {
        food(k, x, z, 0);
        for (int s = 0; s < SLOTS; s++) if (used[s] && key[s] == k) foodSeed[s] = -0.5F - (x * 7.31F + z * 3.17F) % 0.4F;
    }

    /** Something going on in this tank now (food, a greeting). */
    boolean busy(long k) {
        float now = LavaLampRenderer.seconds();
        for (int s = 0; s < SLOTS; s++) if (used[s] && key[s] == k && live(s, now)) return true;
        return false;
    }

    /** The slot number (1..) this tank's vertices carry, or 0 when nothing's going on in it. */
    int slot(long k) {
        float now = LavaLampRenderer.seconds();
        for (int s = 0; s < SLOTS; s++) {
            if (used[s] && key[s] == k) {
                if (live(s, now)) {
                    return s + 1;
                }
                used[s] = false;
                return 0;
            }
        }
        return 0;
    }

    /** The slots for the shader, now. */
    float[] fill() {
        float now = LavaLampRenderer.seconds();
        for (int s = 0; s < SLOTS; s++) {
            int o = s * 8;
            float a = used[s] ? age(now, tapT[s]) : -1.0F, b = used[s] ? age(now, foodT[s]) : -1.0F;
            uniform[o] = tapAt[s * 3];
            uniform[o + 1] = tapAt[s * 3 + 1];
            uniform[o + 2] = tapAt[s * 3 + 2];
            uniform[o + 3] = a >= 0.0F && a < tapKeep ? a : -1.0F;
            uniform[o + 4] = foodAt[s * 2];
            uniform[o + 5] = foodAt[s * 2 + 1];
            uniform[o + 6] = b >= 0.0F && b < foodKeep ? b : -1.0F;
            uniform[o + 7] = foodSeed[s];
        }
        return uniform;
    }
}
