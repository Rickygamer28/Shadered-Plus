package com.example.skyblocks;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A music box: when its tune started (game time, kept and sent to every player, so each computer plays it from the
 * same moment). On the client it plays the notes, puffs out a music note for each, and keeps itself in a list of the
 * music boxes playing near you, for the fish and fireflies to move in time with ({@link #beat}).
 */
public class MusicBoxBlockEntity extends BlockEntity {
    private long start;
    /** (Wound up - MusicBoxBlock.WIND: when it runs down, game time; 0 not wound, playing till stopped.) */
    private long windEnd;
    /** How long a winding plays (ticks), and how long of its end it slows down. */
    public static final long WOUND = 1200, SLOWING = 240;
    /** (client) the last of its tune's ticks heard. */
    private long heardTo = Long.MIN_VALUE / 2;
    /** (client) how far open its lid is, eased each frame by client/MusicBoxRenderer. */
    public float open;

    /** (client) the music boxes playing now. */
    private static final Map<BlockPos, MusicBoxBlockEntity> PLAYING = new HashMap<>();

    /** (Client: its renderer's moving parts - kept with it, not looked up each frame.) */
    public final float[] anim = new float[3];
    public long animLast;
    public Object animState;

    public MusicBoxBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MUSIC_BOX.get(), pos, state);
    }

    public long start() {
        return start;
    }

    void start(long gameTime, long wound) {
        start = gameTime;
        windEnd = wound > 0 ? gameTime + wound : 0;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    public boolean playing() {
        return getBlockState().getBlock() instanceof MusicBoxBlock && getBlockState().getValue(MusicBoxBlock.PLAYING);
    }

    public int song() {
        return getBlockState().getBlock() instanceof MusicBoxBlock ? getBlockState().getValue(MusicBoxBlock.SONG) : 0;
    }

    /** How far into its tune it is (ticks, round and round), or -1 before it starts. */
    public int tick(long gameTime) {
        long e = gameTime - start;
        return e < 0 ? -1 : (int) ((long) music(e) % MusicBoxSongs.length(song()));
    }

    /**
     * How far its tune has gone (ticks of the tune), this long (game ticks) after it started: as long, not wound; wound
     * up, slowing down over the end of its winding to a stop.
     */
    public double music(double e) {
        if (windEnd <= 0) return e;
        double d = windEnd - start, u = e - (d - SLOWING);
        if (u <= 0) return e;
        double x = Math.min(u, SLOWING) / SLOWING;
        return d - SLOWING + SLOWING * (x - 0.325 * x * x);
    }

    /** How fast its tune is going (1 its pace .. 0.35 almost run down). */
    public float pace(double e) {
        if (windEnd <= 0) return 1.0F;
        double u = e - (windEnd - start - SLOWING);
        return u <= 0 ? 1.0F : (float) (1.0 - 0.65 * Math.min(u, SLOWING) / SLOWING);
    }

    /** (Client:) its tune's place for the figure turning and the key - frozen where it ran down; 0 stopped by hand. */
    public float turned(long gameTime, float partialTick) {
        if (!playing() && windEnd <= 0) return 0.0F;
        return (float) music(Math.max(0, gameTime - start + partialTick));
    }

    /** (Server, wound up:) run down - it stops, the lid shutting. */
    static void serverTick(Level level, BlockPos pos, BlockState state, MusicBoxBlockEntity be) {
        if (be.windEnd > 0 && state.getValue(MusicBoxBlock.PLAYING) && level.getGameTime() >= be.windEnd) {
            level.setBlock(pos, state.setValue(MusicBoxBlock.PLAYING, false), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.2F, 1.7F);
        }
    }

    static void clientTick(Level level, BlockPos pos, BlockState state, MusicBoxBlockEntity be) {
        if (!state.getValue(MusicBoxBlock.PLAYING)) {
            PLAYING.remove(pos);
            return;
        }
        PLAYING.put(pos.immutable(), be);
        int song = state.getValue(MusicBoxBlock.SONG);
        long e = level.getGameTime() - be.start;
        if (e < 0) {
            return;
        }
        // (each of its tune's ticks passed since last time, heard: one a tick, or fewer as a wound-up box runs down)
        long now = (long) Math.floor(be.music(e));
        if (now < be.heardTo || now - be.heardTo > 4) be.heardTo = now - 1; // (just started, or started over)
        float pace = be.pace(e);
        int len = MusicBoxSongs.length(song);
        for (long t = be.heardTo + 1; t <= now; t++) {
            play(level, pos, MusicBoxSongs.noteAt(song, (int) (t % len)), pace);
        }
        be.heardTo = now;
    }

    /** (Client:) a note, on bells - a little flat as a wound-up box runs down. */
    private static void play(Level level, BlockPos pos, int note, float pace) {
        if (note < 0) {
            return;
        }
        float pitch = (float) Math.pow(2.0, (note - 12) / 12.0) * (0.9F + 0.1F * pace);
        double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
        level.playLocalSound(x, y, z, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.RECORDS, 0.55F, pitch, false);
        if (note % 12 == 0 || note % 12 == 7) { // (a softer chime under some notes: a fuller sound, like a real comb)
            level.playLocalSound(x, y, z, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.RECORDS, 0.12F, pitch, false);
        }
        level.addParticle(ParticleTypes.NOTE, x + (level.random.nextDouble() - 0.5) * 0.3, y + 0.35, z + (level.random.nextDouble() - 0.5) * 0.3,
                note / 24.0, 0.0, 0.0);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            PLAYING.remove(worldPosition);
        }
    }

    /**
     * (client) The music near this spot: {how strongly to move in time (0 none: no music box playing within the
     * radius .. 1 right on a note, fading till the next), which note it is (counting up: for taking turns), how near
     * the music box is (0 none .. 1 close: how much to follow it at all)}.
     */
    public static float[] beat(Level level, double x, double y, double z, double radius, float partialTick) {
        float best = 0.0F, which = 0.0F, nearest = 0.0F;
        var it = PLAYING.entrySet().iterator();
        while (it.hasNext()) {
            MusicBoxBlockEntity be = it.next().getValue();
            if (be.isRemoved() || be.level != level || !be.playing()) {
                it.remove();
                continue;
            }
            BlockPos p = be.worldPosition;
            double d2 = p.distToCenterSqr(x, y, z);
            if (d2 > radius * radius) {
                continue;
            }
            int tick = be.tick(level.getGameTime());
            if (tick < 0) {
                continue;
            }
            int[] last = MusicBoxSongs.lastNote(be.song(), tick);
            float since = tick - last[0] + partialTick;
            float near = Math.min(1.0F, (float) (1.0 - Math.sqrt(d2) / radius) * 3.0F);
            float k = (float) Math.exp(-since * 0.22) * near;
            nearest = Math.max(nearest, near);
            if (k > best) {
                best = k;
                which = last[1] + (float) ((level.getGameTime() - be.start) / MusicBoxSongs.length(be.song())) * 1000.0F;
            }
        }
        return new float[] {best, which, nearest};
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("start", start);
        if (windEnd > 0) tag.putLong("wind_end", windEnd);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        start = tag.getLong("start");
        windEnd = tag.getLong("wind_end");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
