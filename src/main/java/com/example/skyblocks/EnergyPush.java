package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Energy handed to what's beside a block, each side its own: what takes it there looked up through the game's own cache
 * (kept up to date as the block beside changes - no lookups each tick).
 */
public final class EnergyPush {
    @SuppressWarnings("unchecked")
    private final BlockCapabilityCache<IEnergyStorage, Direction>[] caches = new BlockCapabilityCache[6];

    /** Gives up to {@code max} of {@code from}'s energy out of the sides {@code sides} says (a bit per side); returns how much. */
    public int give(ServerLevel level, BlockPos pos, int sides, int max, Source from) {
        int given = 0;
        for (Direction d : Direction.values()) {
            if ((sides & 1 << d.ordinal()) == 0) continue;
            int offer = Math.min(max - given, from.stored());
            if (offer <= 0) break;
            BlockCapabilityCache<IEnergyStorage, Direction> c = caches[d.ordinal()];
            if (c == null) {
                c = caches[d.ordinal()] = BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, level, pos.relative(d), d.getOpposite());
            }
            IEnergyStorage there = c.getCapability();
            if (there == null || !there.canReceive()) continue;
            int got = there.receiveEnergy(offer, false);
            if (got > 0) {
                from.drain(got);
                given += got;
            }
        }
        return given;
    }

    /** Where the energy comes from. */
    public interface Source {
        int stored();

        void drain(int fe);
    }
}
