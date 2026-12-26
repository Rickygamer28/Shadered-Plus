package com.example.skyblocks;

import com.noodlegamer76.shadered.client.util.SkyblockType;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.state.BlockState;

/** A waterfall: water, or a sky pouring down instead (right-click it with a sky block; a water bucket: water again). */
public class WaterfallBlockEntity extends SimpleRenderedBlockEntity {
    private String sky = "";

    public WaterfallBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WATERFALL.get(), pos, state);
    }

    /** Its sky, or null: water. */
    @Nullable
    public SkyblockType sky() {
        return sky.isEmpty() ? null : SkyGlow.sky(sky);
    }

    public void setSky(@Nullable SkyblockType type) {
        sky = type == null ? "" : type.name();
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!sky.isEmpty()) tag.putString("sky", sky);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        sky = tag.getString("sky");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putString("sky", sky);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
