package com.example.skyblocks;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A beat lamp: its light drawn by client/BeatRenderers.Lamp. The music is only heard by the players near (the screens
 * play on their computers), so they tell the server of its beats and how loud it is (BeatLampPayload): on each beat it
 * gives a short redstone pulse, and a comparator reads how loud the music is.
 */
public class BeatLampBlockEntity extends BlockEntity {
    /** (Client: the beat lamps loaded here, for listening.) */
    public static final Set<BlockPos> CLIENT_LAMPS = Collections.synchronizedSet(new HashSet<>());
    /** (Server: giving its pulse now, and how loud the music is, 0-15.) */
    boolean pulsing;
    int loudness;
    long lastBeat;

    public BeatLampBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BEAT_LAMP.get(), pos, state);
    }

    public int loudness() {
        return loudness;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) {
            CLIENT_LAMPS.add(worldPosition.immutable());
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            CLIENT_LAMPS.remove(worldPosition);
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level != null && level.isClientSide) {
            CLIENT_LAMPS.remove(worldPosition);
        }
    }
}
