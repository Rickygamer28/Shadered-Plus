package com.example.skyblocks;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** A projector screen: on the client, how far down its screen is, and when a projector last threw a picture under it. */
public class ProjectorScreenBlockEntity extends BlockEntity {
    /** The projector screens loaded on the client (where each is). */
    public static final Set<BlockPos> CLIENT_SCREENS = Collections.synchronizedSet(new HashSet<>());
    /** Client only: how far down (0 up - 1 down), when a picture last fell under it (game time), when last moved (ns). */
    public float roll;
    public long wantedAt = Long.MIN_VALUE / 2, movedAt;

    public ProjectorScreenBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PROJECTOR_SCREEN.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) CLIENT_SCREENS.add(worldPosition.immutable());
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) CLIENT_SCREENS.remove(worldPosition);
    }
}
