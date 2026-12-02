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
