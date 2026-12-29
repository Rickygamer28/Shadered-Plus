package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * A record lathe: the record on its platter (blank, or cut), and - while it cuts - what's being cut onto it and since
 * when. Ten seconds after it starts, the blank is that record.
 */
public class RecordLatheBlockEntity extends BlockEntity {
    /** How long a cut takes (ticks). */
    public static final int CUT = 200;
    private ItemStack record = ItemStack.EMPTY;
    @Nullable
    private ModComponents.Burned cutting;
    private long cutStart;

    /** (Client: its renderer's moving parts - kept with it, not looked up each frame.) */
    public final float[] anim = new float[3];
    public long animLast;
    public Object animState;

    public RecordLatheBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RECORD_LATHE.get(), pos, state);
    }

    public ItemStack record() {
        return record;
    }

    public boolean cutting() {
        return cutting != null;
    }

    /** How far through its cut it is (0-1), now. */
    public float progress(float pt) {
        if (cutting == null || level == null) return 0;
        return Math.min(1, (level.getGameTime() - cutStart + pt) / CUT);
    }

    /** What's being cut (for its screen: the song's name). */
    @Nullable
    public ModComponents.Burned what() {
        return cutting;
    }

    public void setRecord(ItemStack stack) {
        record = stack;
        changed();
    }

    /** A cut started (if a blank's on it and it's not cutting already): true if it did. */
    public boolean start(ModComponents.Burned what) {
        if (cutting != null || !record.is(ModItems.BLANK_RECORD.get()) || level == null) return false;
        cutting = what;
        cutStart = level.getGameTime();
        changed();
        return true;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, RecordLatheBlockEntity be) {
        if (be.cutting == null) return;
        long t = level.getGameTime() - be.cutStart;
        if (t % 30 == 5) {
            level.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.18F, 1.9F); // (the cutter at work)
        }
        if (t >= CUT) {
            ItemStack out = new ItemStack(ModItems.BURNED_RECORD.get());
            out.set(ModComponents.RECORD.get(), be.cutting);
            Integer vinyl = be.record.get(ModComponents.VINYL.get()); // (cut on coloured vinyl: that colour)
            if (vinyl != null) out.set(ModComponents.VINYL.get(), vinyl);
            if (Boolean.TRUE.equals(be.record.get(ModComponents.PICTURE.get()))) out.set(ModComponents.PICTURE.get(), true); // (a picture disc)
            be.record = out;
            be.cutting = null;
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, 1.2F);
            be.changed();
        }
    }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!record.isEmpty()) tag.put("record", record.save(registries));
        if (cutting != null) {
            ModComponents.Burned.CODEC.encodeStart(NbtOps.INSTANCE, cutting).result().ifPresent(t -> tag.put("cutting", t));
            tag.putLong("cutStart", cutStart);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        record = tag.contains("record") ? ItemStack.parse(registries, tag.getCompound("record")).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
        cutting = tag.contains("cutting") ? ModComponents.Burned.CODEC.parse(NbtOps.INSTANCE, tag.get("cutting")).result().orElse(null) : null;
        cutStart = tag.getLong("cutStart");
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
