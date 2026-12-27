package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** A shader light's colour (ShaderLightBlock): RGB; at first a light sky blue. */
public class ShaderLightBlockEntity extends BlockEntity {
    public static final int FIRST = 0x55CCFF;
    private int colour = FIRST;

    public ShaderLightBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SHADER_LIGHT.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) com.example.skyblocks.client.ShaderLightRenderer.loaded(this);
    }

    public int colour() {
        return colour;
    }

    /** How its light behaves: 0 steady, 1 a candle's flicker, 2 a slow pulse, 3 colours cycling, 4 to the beat. */
    private int mode;
    public static final int MODES = 5;

    public int mode() {
        return mode;
    }

    public void setMode(int m) {
        mode = Math.floorMod(m, MODES);
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public void setColour(int colour) {
        this.colour = colour;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("colour", colour);
        if (mode != 0) tag.putInt("mode", mode);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        colour = tag.contains("colour") ? tag.getInt("colour") : FIRST;
        mode = Math.floorMod(tag.getInt("mode"), MODES);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
