package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * A tesla coil's store of energy (TeslaCoilBlock): fed energy, it's charged - its arcs bigger and wilder, its zaps
 * reaching further and hitting harder - drawing a little all the while it's lit, and a burst for each zap.
 */
public class TeslaCoilBlockEntity extends GlowColourBlockEntity {
    public static final int CAPACITY = 100_000, IN = 2_000, DRAW = 40, PER_ZAP = 600;
    int energy;

    public final IEnergyStorage handler = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            int got = Math.min(Math.min(Math.max(0, amount), IN), CAPACITY - energy);
            if (!simulate && got > 0) {
                energy += got;
                setChanged();
            }
            return got;
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return energy;
        }

        @Override
        public int getMaxEnergyStored() {
            return CAPACITY;
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    };

    public TeslaCoilBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TESLA_COIL.get(), pos, state, 0x9FD8FF);
    }

    /** Takes fe if it has it. */
    boolean use(int fe) {
        if (energy < fe) return false;
        energy -= fe;
        setChanged();
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("energy", energy);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy = Mth.clamp(tag.getInt("energy"), 0, CAPACITY);
    }
}
