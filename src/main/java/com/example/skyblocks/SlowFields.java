package com.example.skyblocks;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Time crystals slowing time (TimeCrystalBlockEntity): what's in their areas goes only every so many ticks - truly slow,
 * its movement, its AI, its fall and its fuse alike. Players aren't slowed (their movement is their own). On the client
 * only what it moves itself is held back (projectiles, falling blocks, items, lit TNT, orbs): mobs it only shows where
 * the server has them.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class SlowFields {
    private record Field(int x, int y, int z, int r, int down, int up, int by, long seen) {}

    /**
     * Each world's slowing crystals (kept fresh each tick by them: one not seen for two ticks is gone) - the client's and
     * the server's apart, each only ever touched by its own thread.
     */
    private static final Map<Level, Map<BlockPos, Field>> CLIENT = new WeakHashMap<>(), SERVER = new WeakHashMap<>();

    private static Map<Level, Map<BlockPos, Field>> of(Level level) {
        return level.isClientSide ? CLIENT : SERVER;
    }

    private SlowFields() {}

    public static void keep(Level level, BlockPos pos, int r, int down, int up, int by) {
        of(level).computeIfAbsent(level, k -> new HashMap<>()).put(pos.immutable(),
                new Field(pos.getX(), pos.getY(), pos.getZ(), r, down, up, by, level.getGameTime()));
    }

    /** How many times slower e goes where it is (1: not slowed). */
    public static int slowBy(Entity e) {
        Map<BlockPos, Field> in = of(e.level()).get(e.level());
        if (in == null || in.isEmpty()) return 1;
        long now = e.level().getGameTime();
        int most = 1;
        var it = in.values().iterator();
        while (it.hasNext()) {
            Field f = it.next();
            if (now - f.seen > 2 || now < f.seen) {
                it.remove();
                continue;
            }
            double dx = e.getX() - (f.x + 0.5), dz = e.getZ() - (f.z + 0.5), dy = e.getY() - f.y;
            if (Math.abs(dx) <= f.r + 0.5 && Math.abs(dz) <= f.r + 0.5 && dy >= -f.down && dy <= f.up + 1) {
                most = Math.max(most, f.by);
            }
        }
        return most;
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Pre event) {
        Entity e = event.getEntity();
        if (e instanceof Player || e.isPassenger() || of(e.level()).isEmpty()) return;
        if (e.level().isClientSide && !(e instanceof Projectile || e instanceof FallingBlockEntity || e instanceof ItemEntity
                || e instanceof PrimedTnt || e instanceof ExperienceOrb)) {
            return;
        }
        int by = slowBy(e);
        if (by > 1 && Math.floorMod(e.level().getGameTime() + e.getId(), by) != 0) {
            event.setCanceled(true); // (not this tick: it goes on only every by-th)
        }
    }
}
