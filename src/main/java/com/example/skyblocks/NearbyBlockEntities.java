package com.example.skyblocks;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * The block entities of one kind in a box round a spot: found in the block-entity lists of the chunks the box touches
 * (the ones there are) rather than by asking every spot in it - the same ones, a few dozen looked at instead of thousands.
 * (A frame put down nudges the cores, machines and so on near it to look at their frames again.)
 */
public final class NearbyBlockEntities {
    private NearbyBlockEntities() {}

    /** Each block entity of this kind within r of pos (each way, a box), handed to what. */
    public static <T> void each(Level level, BlockPos pos, int r, Class<T> kind, Consumer<T> what) {
        int x0 = pos.getX() - r, y0 = pos.getY() - r, z0 = pos.getZ() - r, x1 = pos.getX() + r, y1 = pos.getY() + r, z1 = pos.getZ() + r;
        List<T> found = new ArrayList<>();
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                // (the chunk got as level.getBlockEntity got it for each spot: loaded if it wasn't)
                for (BlockEntity be : level.getChunk(cx, cz).getBlockEntities().values()) {
                    BlockPos b = be.getBlockPos();
                    if (!be.isRemoved() && kind.isInstance(be) && b.getX() >= x0 && b.getX() <= x1 && b.getY() >= y0 && b.getY() <= y1
                            && b.getZ() >= z0 && b.getZ() <= z1) {
                        found.add(kind.cast(be));
                    }
                }
            }
        }
        found.forEach(what); // (after looking: nothing changes the lists while they're gone through)
    }
}
