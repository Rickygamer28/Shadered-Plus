package com.example.skyblocks.client;

import com.example.skyblocks.DanceFloorBlock;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Footsteps on the dance floors (DanceFloorRenderer, dance_floor.fsh): whoever's on a floor - players and mobs - stepping
 * onto a new tile (tiles are half a block) lights it, a ring rippling out from it. Watched once a tick; each floor keeps its
 * last eight.
 */
final class DanceSteps {
    private DanceSteps() {}

    private static final int MAX = 8;

    /** A floor's steps: x, z (in blocks from its corner), when (seconds, the floor shader's clock), and which is next to go. */
    private static final class Steps {
        final float[] x = new float[MAX], z = new float[MAX], at = new float[MAX];
        int count, next;
    }

    private static final Map<BlockPos, Steps> FLOORS = new HashMap<>();
    /** The tile each one was last on (by entity id). */
    private static final Map<Integer, Long> ON = new HashMap<>();
    private static final float[] UNIFORM = new float[MAX * 4];
    private static long lastTick = Long.MIN_VALUE;

    /** (the render test: how many steps every floor has had, all told) */
    static int total;

    /** Whether it's a new tick: time to look for steps. */
    static boolean due(ClientLevel level) {
        return level.getGameTime() != lastTick;
    }

    /** Once a tick: who's stepped onto a new tile, on which floor (boxes: the floors' and a block over them; corners: their keys). */
    static void track(ClientLevel level, List<AABB> boxes, List<BlockPos> corners) {
        long tick = level.getGameTime();
        if (tick == lastTick) {
            return;
        }
        lastTick = tick;
        if (ON.size() > 512) ON.clear();
        float seconds = (float) ((tick % 1_728_000L) / 20.0);
        for (int i = 0; i < boxes.size(); i++) {
            BlockPos corner = corners.get(i);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, boxes.get(i), e -> e.onGround() && !e.isSpectator())) {
                BlockPos under = BlockPos.containing(e.getX(), e.getY() - 0.2, e.getZ());
                if (!(level.getBlockState(under).getBlock() instanceof DanceFloorBlock)) continue;
                long tile = (long) Math.floor(e.getX() * 2.0) * 31L + (long) Math.floor(e.getZ() * 2.0) * 1_000_003L + under.getY();
                Long was = ON.put(e.getId(), tile);
                if (was != null && was == tile) continue;
                Steps s = FLOORS.computeIfAbsent(corner.immutable(), k -> new Steps());
                int k = s.next;
                s.x[k] = (float) ((Math.floor(e.getX() * 2.0) + 0.5) / 2.0 - corner.getX());
                s.z[k] = (float) ((Math.floor(e.getZ() * 2.0) + 0.5) / 2.0 - corner.getZ());
                s.at[k] = seconds;
                s.next = (k + 1) % MAX;
                s.count = Math.min(MAX, s.count + 1);
                total++;
            }
        }
    }

    /** The shader's Steps for a floor, now (seconds: the floor shader's clock): read straight away. */
    static float[] uniform(BlockPos corner, float seconds) {
        java.util.Arrays.fill(UNIFORM, 0.0F);
        Steps s = FLOORS.get(corner);
        if (s != null) {
            for (int k = 0; k < s.count; k++) {
                float age = seconds - s.at[k];
                if (age < 0.0F || age > 1.6F) continue;
                UNIFORM[k * 4] = s.x[k];
                UNIFORM[k * 4 + 1] = s.z[k];
                UNIFORM[k * 4 + 2] = age;
                UNIFORM[k * 4 + 3] = 1.0F;
            }
        }
        return UNIFORM;
    }
}
