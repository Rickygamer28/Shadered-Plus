package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** The wave machine: its waves' size and speed; the pool in front of it (looked for again now and then); what floats pushed along. */
public class WaveMachineBlockEntity extends BlockEntity {
    private int size = 2, speed = 1;
    @Nullable
    private WavePool.Surface surface;
    private long scanned;
    private boolean everScanned;

    public WaveMachineBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WAVE_MACHINE.get(), pos, state);
    }

    public int size() {
        return powered() ? 0 : size;
    }

    public int setting() {
        return size;
    }

    public int speed() {
        return speed;
    }

    /** A redstone signal stops it. */
    public boolean powered() {
        return level != null && level.hasNeighborSignal(worldPosition);
    }

    public Direction facing() {
        return getBlockState().getValue(WaveMachineBlock.FACING);
    }

    public void cycleSize() {
        size = (size + 1) % 4;
        sync();
    }

    public void cycleSpeed() {
        speed = (speed + 1) % 3;
        sync();
    }

    /** The pool (looked for again every two seconds: water poured in or taken out). */
    @Nullable
    public WavePool.Surface surface() {
        if (level == null) return null;
        long now = level.getGameTime();
        if (!everScanned || now - scanned >= 40 || now < scanned) {
            everScanned = true;
            scanned = now;
            surface = WavePool.scan(level, worldPosition, facing());
        }
        return surface;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, WaveMachineBlockEntity be) {
        int size = be.size();
        if (size == 0) return;
        WavePool.Surface s = be.surface();
        if (s == null) return;
        long t = level.getGameTime();
        Direction f = be.facing();
        // a wave's thump now and then, at the machine
        float period = (float) (2.0 * Math.PI / (0.08 * WavePool.SPEED[be.speed]));
        if (t % Math.max(20, Math.round(period)) == 0) {
            level.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.25F + 0.15F * size, 0.6F + 0.1F * be.speed);
        }
        if (System.getenv("SKYBLOCKS_RENDER_TEST") != null && t % 40 == 0) SkyBlocksMod.LOGGER.info("WAVELOG tick size={} cells={}", size, s.count());
        if (size < 2) return;
        // what floats on it (boats, swimmers, dropped things): lifted as a crest passes, carried along its way
        AABB box = new AABB(s.minX(), s.y(), s.minZ(), s.minX() + s.sizeX(), s.y() + 2.0, s.minZ() + s.sizeZ());
        for (Entity e : level.getEntities((Entity) null, box, e -> e.isInWater() || e instanceof Boat)) {
            if (e instanceof Player p && (p.isSpectator() || p.getAbilities().flying)) continue;
            double x = e.getX(), z = e.getZ();
            if (!s.has(Mth.floor(x), Mth.floor(z))) continue;
            float calm = WavePool.calm(s, x, z);
            float h0 = WavePool.height(pos, f, size, be.speed, x, z, t, calm);
            float h1 = WavePool.height(pos, f, size, be.speed, x, z, t + 1, calm);
            float ahead = WavePool.height(pos, f, size, be.speed, x + f.getStepX() * 0.3, z + f.getStepZ() * 0.3, t, calm);
            double rise = (h1 - h0) * 0.9;           // up the front of a crest
            double push = Math.max(0.0, h0 - ahead) * 0.12 + (rise > 0 ? rise * 0.25 : 0.0);
            Vec3 v = e.getDeltaMovement();
            double vy = v.y + Math.max(0.0, rise);
            if (e instanceof Boat || e instanceof net.minecraft.world.entity.item.ItemEntity) {
                // (boats and dropped things ride the surface as it's drawn: lifted to the wave there - a boat floats a little
                // under the still water's top, as the game floats it)
                double top = s.y() + 0.889 + 0.015 + WavePool.height(pos, f, size, be.speed, x, z, t + 1, calm);
                double want = top - (e instanceof Boat ? 0.15 : 0.08);
                if (e.getY() > want - 0.6) vy = (want - e.getY()) * 0.5 + 0.04;
                if (System.getenv("SKYBLOCKS_RENDER_TEST") != null && t % 40 == 0) SkyBlocksMod.LOGGER.info("WAVELOG {} y={} want={} vy={}", e, e.getY(), want, vy);
            }
            e.setDeltaMovement(v.x + f.getStepX() * push, vy, v.z + f.getStepZ() * push);
            e.hurtMarked = true;
        }
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("size", size);
        tag.putInt("speed", speed);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("size")) size = Mth.clamp(tag.getInt("size"), 0, 3);
        if (tag.contains("speed")) speed = Mth.clamp(tag.getInt("speed"), 0, 2);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
