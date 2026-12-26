package com.example.skyblocks;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The galaxy projector: its renderer (client/GalaxyProjectorRenderer), and two of its settings - its constellations and
 * its planets shown or not (on or off and which sky are in its state).
 */
public class GalaxyProjectorBlockEntity extends BlockEntity {
    private boolean constellations = true, planets = true;

    public GalaxyProjectorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.GALAXY_PROJECTOR.get(), pos, state);
    }

    public boolean constellations() {
        return constellations;
    }

    public boolean planets() {
        return planets;
    }

    public void toggleConstellations() {
        constellations = !constellations;
        changed();
    }

    public void togglePlanets() {
        planets = !planets;
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("no_constellations", !constellations);
        tag.putBoolean("no_planets", !planets);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        constellations = !tag.getBoolean("no_constellations");
        planets = !tag.getBoolean("no_planets");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
