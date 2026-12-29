package com.example.skyblocks;

import com.example.skyblocks.chimes.ChimeSong;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Wind chimes: the song they hold (its notes, as ChimeSong packs them - turned from a link on the chooser's computer and
 * sent here), its name, and whether it's playing: from which game tick (everyone near plays it from there, in step), and
 * whether it starts again at its end. With no song playing, the wind plays them.
 */
public class WindChimesBlockEntity extends BlockEntity {
    /** At most this big, packed (about 12 000 notes). */
    public static final int MAX_BYTES = 64 * 1024;
    private byte[] song = new byte[0];
    private String title = "", by = "";
    private long start;
    private boolean playing, loop = true;
    private int revision;
    /** Client only: the song read (made again when it changes). */
    @Nullable
    private ChimeSong read;
    private int readRevision = -1;
    /** Client only: for the renderer and the sound. */
    public final float[] swing = new float[WindChimesBlock.TUBES], swingV = new float[WindChimesBlock.TUBES], glow = new float[WindChimesBlock.TUBES];
    public long lastFrame;
    /** (Server: when it was last hit - punched or an arrow - so one hit rings it once.) */
    public long lastHit = -100;

    public WindChimesBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WIND_CHIMES.get(), pos, state);
    }

    public String title() {
        return title;
    }

    public String by() {
        return by;
    }

    public boolean hasSong() {
        return song.length > 0;
    }

    public boolean playing() {
        return playing && song.length > 0;
    }

    public boolean loop() {
        return loop;
    }

    public long start() {
        return start;
    }

    public int revision() {
        return revision;
    }

    @Nullable
    public ChimeSong song() {
        if (readRevision != revision) {
            readRevision = revision;
            read = song.length == 0 ? null : ChimeSong.decode(song);
        }
        return read;
    }

    /** A new song: playing from a moment from now (time for everyone near to hear of it). */
    public void setSong(byte[] bytes, String name, String chooser) {
        song = bytes;
        title = name.length() > 120 ? name.substring(0, 120) : name;
        by = chooser;
        play();
    }

    public void play() {
        if (song.length == 0 || level == null) return;
        playing = true;
        start = level.getGameTime() + 10;
        changed();
    }

    public void stop() {
        playing = false;
        changed();
    }

    public void setLoop(boolean l) {
        loop = l;
        changed();
    }

    /** What its tubes are: 0 metal (as ever), 1 bamboo, 2 glass. */
    private int material;

    public int material() {
        return material;
    }

    public void setMaterial(int m) {
        material = Math.floorMod(m, 3);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS); // (its song left as it is)
    }

    public void clear() {
        song = new byte[0];
        title = "";
        playing = false;
        changed();
    }

    private void changed() {
        revision++;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) {
            com.example.skyblocks.client.chimes.ChimesSound.loaded(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            com.example.skyblocks.client.chimes.ChimesSound.unloaded(this);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putByteArray("song", song);
        tag.putString("title", title);
        tag.putString("by", by);
        tag.putLong("start", start);
        tag.putBoolean("playing", playing);
        tag.putBoolean("loop", loop);
        if (material != 0) tag.putInt("material", material);
        tag.putInt("rev", revision);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        song = tag.getByteArray("song");
        if (song.length > MAX_BYTES) song = new byte[0];
        title = tag.getString("title");
        by = tag.getString("by");
        start = tag.getLong("start");
        playing = tag.getBoolean("playing");
        material = Math.floorMod(tag.getInt("material"), 3);
        loop = !tag.contains("loop") || tag.getBoolean("loop");
        revision = tag.getInt("rev") + 1000; // (read again here, whatever it was)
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
