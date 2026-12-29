package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A turntable: a television without a screen - it plays the record on it (its sound only, from where it stands,
 * heard by everyone near in step), and keeps the record.
 */
public class TurntableBlockEntity extends TelevisionBlockEntity {
    private ItemStack record = ItemStack.EMPTY;

    /** How long from a record put on (or started over) to the needle in its groove: the platter getting up to speed, the arm swinging over and lowering. */
    public static final long LEAD = 2200;

    /** (Client: its renderer's moving parts - kept with it, not looked up each frame.) */
    public final float[] anim = new float[3];
    public long animLast;
    public Object animState;

    public TurntableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TURNTABLE.get(), pos, state);
        early = true;
    }

    /** Back to its start: the arm lifted and brought down again - its lead-in first. */
    @Override
    public void seek(long ms) {
        if (ms <= 0 && !paused()) {
            leadIn(LEAD);
        } else {
            super.seek(ms);
        }
    }

    public ItemStack record() {
        return record;
    }

    /** The record on it - set (and played), or taken off (and stopped). */
    public void setRecord(ItemStack stack, String by) {
        record = stack;
        ModComponents.Burned b = stack.get(ModComponents.RECORD.get());
        if (b != null && !b.source().isEmpty()) {
            choose(b.source(), by);
            setLoop(false); // (a record plays through once - an album, its last track - then the arm comes back)
            leadIn(LEAD); // (the music starting as the needle lands - not while the arm's still on its way)
        } else {
            stop();
        }
        changed();
    }

    /**
     * A record changer (TurntableBlock.CHANGER) with a record crate beside it holding a record to play: something to
     * come next, as if queued - so whoever's listening asks for it at the record's end (nextInQueue).
     */
    @Override
    public int queueSize() {
        int q = super.queueSize();
        return q > 0 || changerCrate() == null ? q : 1;
    }

    /** At the record's end: what's queued - or, a changer, this record back into the crate (at the back) and the next from it on. */
    @Override
    public void nextInQueue(String current) {
        if (super.queueSize() > 0 || !current.equals(source())) {
            super.nextInQueue(current);
            return;
        }
        RecordCrateBlockEntity crate = changerCrate();
        if (crate == null || level == null || level.isClientSide) return;
        ItemStack next = crate.takeNextToPlay();
        if (next.isEmpty()) return;
        ItemStack done = record;
        String by = chosenBy();
        setRecord(next, by);
        if (!done.isEmpty() && !crate.addBack(done)) {
            net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.6, worldPosition.getZ() + 0.5, done);
        }
        level.playSound(null, crate.getBlockPos(), net.minecraft.sounds.SoundEvents.BOOK_PUT, net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 1.0F);
        level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.ITEM_FRAME_ADD_ITEM, net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 0.8F);
    }

    /** A changer's crate: one beside it (or under it) with a record to play; null if none - or it's not a changer. */
    @org.jetbrains.annotations.Nullable
    public RecordCrateBlockEntity changerCrate() {
        if (level == null || record.isEmpty() || !getBlockState().hasProperty(TurntableBlock.CHANGER) || !getBlockState().getValue(TurntableBlock.CHANGER)) {
            return null;
        }
        for (net.minecraft.core.Direction d : CRATE_SIDES) {
            if (level.getBlockEntity(worldPosition.relative(d)) instanceof RecordCrateBlockEntity crate && crate.hasToPlay()) return crate;
        }
        return null;
    }

    private static final net.minecraft.core.Direction[] CRATE_SIDES = {net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.EAST,
            net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.DOWN};

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!record.isEmpty()) tag.put("record", record.save(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        record = tag.contains("record") ? ItemStack.parse(registries, tag.getCompound("record")).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
    }
}
