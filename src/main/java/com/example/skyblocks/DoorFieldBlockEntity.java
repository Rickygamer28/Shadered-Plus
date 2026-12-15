package com.example.skyblocks;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Which door a door field is part of (where its bottom half is, from here). */
public class DoorFieldBlockEntity extends BlockEntity {
    private int dx, dy, dz;
    private boolean set;

    public DoorFieldBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DOOR_FIELD.get(), pos, state);
    }

    @Nullable
    public BlockPos door() {
        return set ? worldPosition.offset(dx, dy, dz) : null;
    }

    public void setDoor(BlockPos door) {
        dx = door.getX() - worldPosition.getX();
        dy = door.getY() - worldPosition.getY();
        dz = door.getZ() - worldPosition.getZ();
        set = true;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    // (the client knows its door too: so using it there goes to the door, as on the server)
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (set) {
            tag.putIntArray("door", new int[] {dx, dy, dz});
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int[] d = tag.getIntArray("door");
        set = d.length == 3;
        if (set) {
            dx = d[0];
            dy = d[1];
            dz = d[2];
        }
    }
}
