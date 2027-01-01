package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * A phase block's look: the block it looks like (air: its own sci-fi panel) and how it opens and shuts (MODES). Set
 * for its whole wall at once (PhasePayload, from client/PhaseScreen). On the client, when it last opened or shut.
 */
public class PhaseBlockEntity extends SimpleRenderedBlockEntity {
    /** burn, pixels, scan, hologram, ripple */
    public static final String[] MODES = {"burn", "pixels", "scan", "hologram", "ripple", "shatter", "melt", "glitch"};
    private BlockState disguise = Blocks.AIR.defaultBlockState();
    private int mode;
    /** Whether it opens by itself as a player comes near (else only by redstone); whether one was near last it looked. */
    private boolean sensor, near;
    /** How near a player opens it (blocks). */
    public static final double REACH = 2.0;

    public PhaseBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PHASE_BLOCK.get(), pos, state);
    }

    /** (Client) how long after its wall's first block it's seen going, and when that was heard. */
    public int rippleDelay;
    public long rippleAt = Long.MIN_VALUE;

    public void ripple(int delay, long now) {
        rippleDelay = delay;
        rippleAt = now;
        if (clientTick != 0 && now - clientB < 3 && clientB <= now + 1) clientB += delay; // (it had begun already: held back)
    }

    public BlockState disguise() {
        return disguise;
    }

    public int mode() {
        return mode;
    }

    public boolean sensor() {
        return sensor;
    }

    public void set(BlockState look, int mode, boolean sensor) {
        boolean was = this.sensor;
        this.disguise = look;
        this.mode = Math.floorMod(mode, MODES.length);
        this.sensor = sensor;
        if (was != sensor) {
            near = false;
        }
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!disguise.isAir()) {
            tag.put("look", NbtUtils.writeBlockState(disguise));
        }
        tag.putInt("mode", mode);
        if (sensor) {
            tag.putBoolean("sensor", true);
        }
    }

    /** Whether a player (not a spectator) is within REACH of it. */
    boolean playerNear(Level level) {
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(worldPosition).inflate(REACH);
        for (net.minecraft.world.entity.player.Player p : level.players()) {
            if (!p.isSpectator() && p.isAlive() && p.getBoundingBox().intersects(box)) {
                return true;
            }
        }
        return false;
    }

    /** A sensor's: every few ticks, whether a player's come near or gone; if so, its wall's looked at again (PhaseBlock). */
    public static void serverTick(Level level, BlockPos pos, BlockState state, PhaseBlockEntity be) {
        if (!be.sensor || (level.getGameTime() + pos.asLong()) % 4L != 0) {
            return;
        }
        boolean now = be.playerNear(level);
        if (now != be.near) {
            be.near = now;
            if (state.getBlock() instanceof PhaseBlock block) {
                block.update(level, pos);
            }
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        disguise = tag.contains("look") ? NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("look"))
                : Blocks.AIR.defaultBlockState();
        mode = Math.floorMod(tag.getInt("mode"), MODES.length);
        sensor = tag.getBoolean("sensor");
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
