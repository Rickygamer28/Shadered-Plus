package com.example.skyblocks;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A core monitor's core (CoreMonitorBlock), and what it last read from it - once a second, while that core's loaded - for
 * its screen to show: how full, energy in and out, its look, its network, and how full it was over the last ten minutes.
 */
public class CoreMonitorBlockEntity extends BlockEntity {
    public static final int NONE = 0, LIVE = 1, NO_SIGNAL = 2;

    @Nullable
    private GlobalPos core;
    private int status;
    private long energy, capacity, rateIn, rateOut, netEnergy, netCapacity;
    private int skin, netSize;
    /** How full it was (0-255 each), the last ten minutes, oldest first. */
    private byte[] recent = new byte[0];

    public CoreMonitorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CORE_MONITOR.get(), pos, state);
    }

    @Nullable
    public GlobalPos core() {
        return core;
    }

    public int status() {
        return status;
    }

    public long energy() {
        return energy;
    }

    public long capacity() {
        return capacity;
    }

    public long rateIn() {
        return rateIn;
    }

    public long rateOut() {
        return rateOut;
    }

    public int skin() {
        return skin;
    }

    public int netSize() {
        return netSize;
    }

    public long netEnergy() {
        return netEnergy;
    }

    public long netCapacity() {
        return netCapacity;
    }

    public byte[] recent() {
        return recent;
    }

    public void setCore(GlobalPos core) {
        this.core = core;
        status = NO_SIGNAL;
        read();
        changed();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, CoreMonitorBlockEntity be) {
        if ((level.getGameTime() + pos.hashCode()) % 20 == 0 && be.core != null && be.read()) {
            be.changed();
        }
    }

    /** Its core read again: whether anything it shows has changed. */
    private boolean read() {
        if (core == null || !(level instanceof ServerLevel sl)) {
            return false;
        }
        PowerCoreBlockEntity c = CoreNetworks.loaded(sl.getServer(), core);
        if (c == null) {
            boolean was = status != NO_SIGNAL;
            status = NO_SIGNAL;
            return was;
        }
        long[] stored = c.history(0)[0];
        byte[] now = new byte[stored.length];
        for (int i = 0; i < stored.length; i++) {
            now[i] = (byte) Math.round(255.0 * Math.min(1.0, stored[i] / (double) Math.max(1, c.capacity())));
        }
        CoreNetworks nets = CoreNetworks.get(sl.getServer());
        Integer id = nets.netOf(core);
        int size = 0;
        long ne = 0, nc = 0;
        if (id != null) {
            for (GlobalPos p : nets.members(id)) {
                size++;
                PowerCoreBlockEntity m = CoreNetworks.loaded(sl.getServer(), p);
                if (m != null) {
                    ne += m.energy();
                    nc += m.capacity();
                }
            }
        }
        boolean changed = status != LIVE || energy != c.energy() || capacity != c.capacity() || rateIn != c.rateIn() || rateOut != c.rateOut()
                || skin != c.skin() || netSize != size || netEnergy != ne || netCapacity != nc || !java.util.Arrays.equals(recent, now);
        status = LIVE;
        energy = c.energy();
        capacity = c.capacity();
        rateIn = c.rateIn();
        rateOut = c.rateOut();
        skin = c.skin();
        netSize = size;
        netEnergy = ne;
        netCapacity = nc;
        recent = now;
        return changed;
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
        if (core != null) {
            tag.putString("core_dim", core.dimension().location().toString());
            tag.putLong("core", core.pos().asLong());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        core = tag.contains("core") ? GlobalPos.of(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tag.getString("core_dim"))),
                BlockPos.of(tag.getLong("core"))) : null;
        if (tag.contains("status")) { // (the client: what it last read)
            status = tag.getInt("status");
            energy = tag.getLong("energy");
            capacity = tag.getLong("capacity");
            rateIn = tag.getLong("in");
            rateOut = tag.getLong("out");
            skin = tag.getInt("skin");
            netSize = tag.getInt("net_size");
            netEnergy = tag.getLong("net_energy");
            netCapacity = tag.getLong("net_capacity");
            recent = tag.getByteArray("recent");
        } else {
            status = core == null ? NONE : NO_SIGNAL;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        tag.putInt("status", core == null ? NONE : status);
        tag.putLong("energy", energy);
        tag.putLong("capacity", capacity);
        tag.putLong("in", rateIn);
        tag.putLong("out", rateOut);
        tag.putInt("skin", skin);
        tag.putInt("net_size", netSize);
        tag.putLong("net_energy", netEnergy);
        tag.putLong("net_capacity", netCapacity);
        tag.putByteArray("recent", recent);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
