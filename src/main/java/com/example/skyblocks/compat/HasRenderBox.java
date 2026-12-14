package com.example.skyblocks.compat;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

/** 1.21's BlockEntityRenderer.getRenderBoundingBox (1.20.1 asks the block entity: see {@link RenderBoxes}). */
public interface HasRenderBox<T extends BlockEntity> {
    AABB getRenderBoundingBox(T be);
}
