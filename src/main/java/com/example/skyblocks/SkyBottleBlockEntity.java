package com.example.skyblocks;

import com.noodlegamer76.shadered.client.util.SkyblockType;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.state.BlockState;

/** A bottle of sky: which sky (Shadered's SkyblockType, by name; none: an empty-looking bottle). */
public class SkyBottleBlockEntity extends SimpleRenderedBlockEntity {
    private String sky = "";

    public SkyBottleBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SKY_BOTTLE.get(), pos, state);
    }

    /** Its sky (one never filled, as from the creative menu: the first sky there is). */
    public SkyblockType sky() {
        SkyblockType t = sky.isEmpty() ? null : SkyGlow.sky(sky);
        return t != null ? t : SkyblockType.values()[0];
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        String s = input.get(ModComponents.SKY_BOTTLE.get());
        sky = s == null ? "" : s;
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (!sky.isEmpty()) components.set(ModComponents.SKY_BOTTLE.get(), sky);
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
