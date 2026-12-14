package com.example.skyblocks.compat;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/** How big a block entity is drawn: what its renderer says (1.21 asks the renderer; 1.20.1 the block entity). */
public final class RenderBoxes {
    private RenderBoxes() {}

    /** Only ever asked on the client (by what draws it). */
    @Nullable
    public static AABB box(BlockEntity be) {
        return Client.box(be);
    }

    private static final class Client {
        @SuppressWarnings({"unchecked", "rawtypes"})
        static AABB box(BlockEntity be) {
            var renderer = net.minecraft.client.Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(be);
            return renderer instanceof HasRenderBox h ? h.getRenderBoundingBox(be) : null;
        }
    }
}
