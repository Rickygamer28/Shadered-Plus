package com.example.skyblocks;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A block's shape for each of its states, worked out once: the game asks for shapes all the time (collisions, light,
 * which faces show) - put together anew each time (Shapes.or), they cost time and memory on every frame and tick.
 * Only for shapes that depend on the state alone.
 */
public final class ShapeCache {
    private final Map<BlockState, VoxelShape> shapes = new ConcurrentHashMap<>();
    private final Function<BlockState, VoxelShape> make;

    public ShapeCache(Function<BlockState, VoxelShape> make) {
        this.make = make;
    }

    public VoxelShape get(BlockState state) {
        VoxelShape shape = shapes.get(state);
        if (shape == null) {
            shape = make.apply(state);
            shapes.put(state, shape);
        }
        return shape;
    }
}
