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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The wave machine: its waves (WavePool.Waves), the water's colour, how hard they push, its sound, what redstone does -
 * all chosen on its screen (client/WaveMachineScreen, WaveMachinePayload); the pool in front of it (looked for again now
 * and then); what floats pushed along.
 */
public class WaveMachineBlockEntity extends BlockEntity {
    public static final String[] PUSH = {"Off", "Gentle", "Normal", "Strong"};
    public static final String[] SOUND = {"Off", "Soft", "Loud"};
    public static final String[] REDSTONE = {"Ignored", "Stops it", "Runs it"};
    private static final float[] PUSH_K = {0.0F, 0.5F, 1.0F, 2.0F};

    private WavePool.Waves waves = WavePool.Waves.DEFAULT;
    private boolean on = true;
    private int colour, push = 2, sound, redstone = 1;
    /** How far (blocks from it, any way) the water it moves goes. */
    private int reach = 24;
    @Nullable
    private WavePool.Surface surface;
    private long scanned;
    private boolean everScanned;

    public WaveMachineBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WAVE_MACHINE.get(), pos, state);
    }

    public WavePool.Waves waves() {
        return waves;
    }

    public boolean on() {
        return on;
    }

    public int colour() {
        return colour;
    }

    public int push() {
        return push;
    }

    public int sound() {
        return sound;
    }

    public int redstone() {
        return redstone;
    }

    public int reach() {
        return reach;
    }

    /** Making waves now: switched on, redstone letting it, and some height to them. */
    public boolean running() {
        if (!on || waves.height() <= 0.0F || level == null) return false;
        boolean signal = level.hasNeighborSignal(worldPosition);
        return redstone == 0 || (redstone == 1) != signal;
    }

    public Direction facing() {
        return getBlockState().getValue(WaveMachineBlock.FACING);
    }

    /** Its settings from its screen (checked: in range). */
    public void apply(CompoundTag t) {
        waves = WavePool.Waves.load(t.getCompound("waves"));
        on = t.getBoolean("on");
        colour = Mth.clamp(t.getInt("colour"), 0, WavePool.COLOURS.length - 1);
        push = Mth.clamp(t.getInt("push"), 0, PUSH.length - 1);
        sound = Mth.clamp(t.getInt("sound"), 0, SOUND.length - 1);
        redstone = Mth.clamp(t.getInt("redstone"), 0, REDSTONE.length - 1);
        int r = t.contains("reach") ? Mth.clamp(t.getInt("reach"), 2, WavePool.REACH) : reach;
        if (r != reach) everScanned = false; // (looked for again: further or nearer)
        reach = r;
        sync();
    }

    public CompoundTag settings() {
        CompoundTag t = new CompoundTag();
        t.put("waves", waves.save());
        t.putBoolean("on", on);
        t.putInt("colour", colour);
        t.putInt("push", push);
        t.putInt("sound", sound);
        t.putInt("redstone", redstone);
        t.putInt("reach", reach);
        return t;
    }

    /** The wave machines loaded (either side): for what floats on their waves to find them. */
    private static final java.util.Set<WaveMachineBlockEntity> LOADED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    @Override
    public void onLoad() {
        super.onLoad();
        synchronized (LOADED) {
            LOADED.add(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        synchronized (LOADED) {
            LOADED.remove(this);
        }
    }

    /**
     * The top of a wave machine's running pool at x z (its waves' height there now, at game time t), or NaN: no such
     * pool here.
     */
    public static double waveTopAt(Level level, double x, double z, double t) {
        synchronized (LOADED) {
            for (WaveMachineBlockEntity be : LOADED) {
                if (be.level != level || be.isRemoved() || !be.running()
                        || be.worldPosition.distToCenterSqr(x, be.worldPosition.getY(), z) > (be.reach + 4.0) * (be.reach + 4.0)) continue;
                WavePool.Surface s = be.surface();
                if (s == null || !s.has(Mth.floor(x), Mth.floor(z))) continue;
                return s.y() + 0.889 + 0.015 + be.waves.height(be.worldPosition, be.facing(), x, z, t, WavePool.calm(s, x, z));
            }
        }
        return Double.NaN;
    }

    /** The pool (looked for again every two seconds: water poured in or taken out). */
    @Nullable
    public WavePool.Surface surface() {
        if (level == null) return null;
        long now = level.getGameTime();
        if (!everScanned || now - scanned >= 40 || now < scanned) {
            everScanned = true;
            scanned = now;
            surface = WavePool.scan(level, worldPosition, facing(), reach);
        }
        return surface;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, WaveMachineBlockEntity be) {
        if (!be.running()) return;
        WavePool.Surface s = be.surface();
        if (s == null) return;
        long t = level.getGameTime();
        Direction f = be.facing();
        WavePool.Waves w = be.waves;
        // a wave's swash now and then, at the machine (if it's wanted)
        if (be.sound > 0) {
            double k = 2.0 * Math.PI / w.length();
            int period = Math.max(30, (int) Math.round(2.0 * Math.PI / (0.08 * w.speed() * Math.sqrt(k * 1.05))));
            if (t % period == 0) level.playSound(null, pos, SoundEvents.GENERIC_SWIM, SoundSource.BLOCKS, be.sound == 1 ? 0.12F : 0.35F, 0.5F + 0.1F * w.speed());
        }
        // what floats on it (boats, swimmers, dropped things): riding the surface as it's drawn, carried along its way
        double[] way = w.way(f);
        float pushK = PUSH_K[be.push];
        AABB box = new AABB(s.minX(), s.y() - 1, s.minZ(), s.minX() + s.sizeX(), s.y() + 2.0, s.minZ() + s.sizeZ());
        for (Entity e : level.getEntities((Entity) null, box, e -> e.isInWater() || e instanceof Boat || e instanceof FloatingToy)) {
            if (e instanceof Player p && (p.isSpectator() || p.getAbilities().flying)) continue;
            double x = e.getX(), z = e.getZ();
            if (!s.has(Mth.floor(x), Mth.floor(z))) continue;
            float calm = WavePool.calm(s, x, z);
            float h0 = w.height(pos, f, x, z, t, calm), h1 = w.height(pos, f, x, z, t + 1, calm);
            float ahead = w.height(pos, f, x + way[0] * 0.3, z + way[1] * 0.3, t, calm);
            double rise = h1 - h0;
            double push = (Math.max(0.0, h0 - ahead) * 0.12 + (rise > 0 ? rise * 0.25 : 0.0)) * pushK;
            if (e instanceof FloatingToy toy) push *= toy.waveCarry(); // (a surfboard carried far harder; a rubber duck a little less)
            boolean ring = e instanceof Player p && SwimRingItem.wearing(p);
            if (ring) push *= 1.6; // (a swim ring: floating high, carried along)
            Vec3 v = e.getDeltaMovement();
            double vy = v.y + Math.max(0.0, rise * 0.9);
            if (e instanceof FloatingToy toy) {
                // (a floating toy: kept on the wave there, riding up and down it)
                double want = s.y() + 0.889 + 0.015 + h1 + toy.floatHeight();
                vy = (want - e.getY()) * 0.5 + rise;
                toy.rodeWave(t);
            } else if (e instanceof Boat || e instanceof ItemEntity) {
                // (a boat floats a little under the still water's top, as the game floats it: kept so on the wave there)
                double want = s.y() + 0.889 + 0.015 + h1 - (e instanceof Boat ? 0.15 : 0.08);
                if (e.getY() > want - 0.6) vy = (want - e.getY()) * 0.5 + 0.04;
            }
            if (ring) vy = SwimRingItem.floatSpeed((Player) e, v.y, s.y() + 0.889 + 0.015 + h1); // (kept on the wave's face, as its own client keeps it)
            e.setDeltaMovement(v.x + way[0] * push, vy, v.z + way[1] * push);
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
        tag.merge(settings());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("waves")) {
            waves = WavePool.Waves.load(tag.getCompound("waves"));
            on = tag.getBoolean("on");
            colour = Mth.clamp(tag.getInt("colour"), 0, WavePool.COLOURS.length - 1);
            push = Mth.clamp(tag.getInt("push"), 0, PUSH.length - 1);
            sound = Mth.clamp(tag.getInt("sound"), 0, SOUND.length - 1);
            redstone = Mth.clamp(tag.getInt("redstone"), 0, REDSTONE.length - 1);
            int r = tag.contains("reach") ? Mth.clamp(tag.getInt("reach"), 2, WavePool.REACH) : 24;
            if (r != reach) everScanned = false;
            reach = r;
        } else if (tag.contains("size")) {
            // (its first version: a size and a speed)
            float[] hs = {0.0F, 0.07F, 0.2F, 0.34F}, sp = {0.7F, 1.0F, 1.4F};
            int size = Mth.clamp(tag.getInt("size"), 0, 3);
            waves = new WavePool.Waves(hs[size], sp[Mth.clamp(tag.getInt("speed"), 0, 2)], 6.0F, 0.0F, 0.35F, 0.6F);
            on = size > 0;
        }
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
