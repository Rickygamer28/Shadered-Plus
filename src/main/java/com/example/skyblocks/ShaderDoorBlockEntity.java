package com.example.skyblocks;

import com.noodlegamer76.shadered.client.util.SkyblockType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * A door's lower half (ShaderDoorBlock): what it shows - a sky (the sky door, a painted door given a sky), the block a
 * painted door looks like, whether an arcade door is locked to its high scorers - and, on the client, how far open it's
 * drawn and when it last opened (client/ShaderDoorRenderer).
 */
public class ShaderDoorBlockEntity extends BlockEntity {
    private String sky = "";
    @Nullable
    private BlockState look;
    private boolean locked;

    /** Client only: how far open it's drawn (0 shut .. 1 open), what it was last, when it last opened / a cat came through (game ticks). */
    public float anim = -1.0F;
    public boolean wasOpen;
    public long openedAt = Long.MIN_VALUE / 2, flapAt = Long.MIN_VALUE / 2, lastFrame;

    public ShaderDoorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SHADER_DOOR.get(), pos, state);
    }

    @Nullable
    public SkyblockType sky() {
        if (sky.isEmpty()) {
            return null;
        }
        try {
            return SkyblockType.valueOf(sky);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Nullable
    public BlockState look() {
        return look;
    }

    public boolean locked() {
        return locked;
    }

    /** A sky to show (and no block look). */
    public void setSky(SkyblockType type) {
        sky = type.name();
        look = null;
        changed();
    }

    /** A block to look like (and no sky). */
    public void setLook(BlockState state) {
        look = state;
        sky = "";
        changed();
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        super.saveAdditional(tag);
        if (!sky.isEmpty()) {
            tag.putString("sky", sky);
        }
        if (look != null) {
            tag.put("look", NbtUtils.writeBlockState(look));
        }
        if (locked) {
            tag.putBoolean("locked", true);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        super.load(tag);
        sky = tag.getString("sky");
        look = tag.contains("look") ? NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("look")) : null;
        if (look != null && look.isAir()) {
            look = null;
        }
        locked = tag.getBoolean("locked");
    }

    @Override
    public CompoundTag getUpdateTag() {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Block event 1: a cat came through the flap (its flap swings). */
    @Override
    public boolean triggerEvent(int id, int param) {
        if (id == 1) {
            if (level != null && level.isClientSide) {
                flapAt = level.getGameTime();
            }
            return true;
        }
        return super.triggerEvent(id, param);
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        net.minecraft.world.phys.AABB box = com.example.skyblocks.compat.RenderBoxes.box(this);
        return box != null ? box : super.getRenderBoundingBox();
    }
}
