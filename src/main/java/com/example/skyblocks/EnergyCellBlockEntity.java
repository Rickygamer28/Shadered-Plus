package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

/**
 * An energy cell's store: taken in by its taking sides, handed on out of its giving sides each tick (EnergyPush), and how
 * full it is told to the clients as it changes (a 64th at a time, at most twice a second) for its liquid to show.
 */
public class EnergyCellBlockEntity extends BlockEntity {
    public static final int CAPACITY = 500_000, TRANSFER = 2_000;
    private int energy;
    private final EnergyPush push = new EnergyPush();
    private int shownStep = -1, syncIn;
    /** Client: how full it was last frame (eased towards what it is). */
    public float shownFill = -1.0F;

    private final class Side implements IEnergyStorage {
        private final boolean in, out;

        Side(boolean in, boolean out) {
            this.in = in;
            this.out = out;
        }

        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            if (!in) return 0;
            int got = Math.min(Math.min(Math.max(0, amount), TRANSFER), CAPACITY - energy);
            if (!simulate && got > 0) {
                energy += got;
                setChanged();
            }
            return got;
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            if (!out) return 0;
            int got = Math.min(Math.min(Math.max(0, amount), TRANSFER), energy);
            if (!simulate && got > 0) {
                energy -= got;
                setChanged();
            }
            return got;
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
            return out;
        }

        @Override
        public boolean canReceive() {
            return in;
        }
    }

    private final Side both = new Side(true, true), takes = new Side(true, false), gives = new Side(false, true);

    public EnergyCellBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ENERGY_CELL.get(), pos, state);
    }

    /** What a side shows (null: no side - a power core's link, which works either way). */
    public IEnergyStorage handler(@Nullable Direction side) {
        if (side == null) return both;
        return getBlockState().getValue(EnergyCellBlock.OUT[side.ordinal()]) ? gives : takes;
    }

    public int stored() {
        return energy;
    }

    public float fill() {
        return energy / (float) CAPACITY;
    }

    public void setEnergy(int e) {
        energy = Mth.clamp(e, 0, CAPACITY);
        setChanged();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, EnergyCellBlockEntity be) {
        int sides = EnergyCellBlock.outSides(state);
        if (sides != 0 && be.energy > 0) {
            be.push.give((ServerLevel) level, pos, sides, TRANSFER, new EnergyPush.Source() {
                @Override
                public int stored() {
                    return be.energy;
                }

                @Override
                public void drain(int fe) {
                    be.energy -= fe;
                    be.setChanged();
                }
            });
        }
        int step = be.energy <= 0 ? 0 : 1 + (int) ((long) be.energy * 63 / CAPACITY);
        if (--be.syncIn <= 0 && step != be.shownStep) {
            be.syncIn = 10;
            boolean comparator = be.shownStep < 0 || step * 14 / 64 != be.shownStep * 14 / 64 || (step == 0) != (be.shownStep == 0);
            be.shownStep = step;
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
            if (comparator) level.updateNeighbourForOutputSignal(pos, state.getBlock());
        }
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

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putInt("energy", energy);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
