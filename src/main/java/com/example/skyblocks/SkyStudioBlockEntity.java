package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** A Sky Studio: which studio sky it last worked on (its screen and its orb show that one). */
public class SkyStudioBlockEntity extends BlockEntity {
    private int slot;

    public SkyStudioBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SKY_STUDIO.get(), pos, state);
    }

    public int slot() {
        return slot;
    }

    public void setSlot(int slot) {
        if (slot != this.slot && slot >= 0 && slot < StudioSkies.SLOTS) {
            this.slot = slot;
            setChanged();
            if (level != null) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            }
        }
    }

    @Override
    public void saveAdditional(CompoundTag tag) {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        super.saveAdditional(tag);
        tag.putInt("slot", slot);
    }

    @Override
    public void load(CompoundTag tag) {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        super.load(tag);
        slot = Math.max(0, Math.min(StudioSkies.SLOTS - 1, tag.getInt("slot")));
    }

    @Override
    public CompoundTag getUpdateTag() {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        CompoundTag tag = super.getUpdateTag();
        tag.putInt("slot", slot);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** 1.20.1: how big it's drawn - its renderer says (1.21 asks the renderer). */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        net.minecraft.world.phys.AABB box = com.example.skyblocks.compat.RenderBoxes.box(this);
        return box != null ? box : super.getRenderBoundingBox();
    }
}
