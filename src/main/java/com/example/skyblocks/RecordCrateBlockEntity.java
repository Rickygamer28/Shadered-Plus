package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A record crate's records (up to 10, front to back) and which one is showing: those in front of it flipped forward,
 * it and those behind it leaning back - as a crate's flipped through. Drawn by client/RecordCrateRenderer.
 */
public class RecordCrateBlockEntity extends BlockEntity {
    public static final int SIZE = 10;
    private final NonNullList<ItemStack> records = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private int count, shown;

    /** (Client: its renderer's moving parts - kept with it, not looked up each frame.) */
    public final float[] anim = new float[3];
    public long animLast;
    public Object animState;

    public RecordCrateBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RECORD_CRATE.get(), pos, state);
    }

    public int count() {
        return count;
    }

    /** Which one's showing (those before it flipped forward). */
    public int shown() {
        return Math.min(shown, Math.max(0, count - 1));
    }

    /** Record i (0 the front). */
    public ItemStack get(int i) {
        return i < count ? records.get(i) : ItemStack.EMPTY;
    }

    /** One put in where the crate's open (in front of the one showing - and so showing); false if it's full. */
    public boolean add(ItemStack stack) {
        if (count >= SIZE) return false;
        int at = shown();
        for (int i = count; i > at; i--) records.set(i, records.get(i - 1));
        records.set(at, stack);
        shown = at;
        count++;
        changed();
        return true;
    }

    /** The one showing taken out (the next one then showing). */
    public ItemStack take() {
        if (count == 0) return ItemStack.EMPTY;
        int at = shown();
        ItemStack out = records.get(at);
        for (int i = at; i < count - 1; i++) records.set(i, records.get(i + 1));
        records.set(--count, ItemStack.EMPTY);
        if (shown >= count) shown = 0;
        changed();
        return out;
    }

    /** Flipped through: the one showing flipped forward, the next one showing - past the last, all of them back. */
    public void flip() {
        if (count < 2) return;
        shown = (shown() + 1) % count;
        changed();
    }

    /** (A record changer's:) whether it holds a record to play (burned with music, not a blank). */
    public boolean hasToPlay() {
        for (int i = 0; i < count; i++) if (playable(records.get(i))) return true;
        return false;
    }

    private static boolean playable(ItemStack s) {
        ModComponents.Burned b = s.get(ModComponents.RECORD.get());
        return b != null && !b.source().isEmpty();
    }

    /** (A record changer's:) the next record to play, from the one showing on, taken out - the one after it then showing. */
    public ItemStack takeNextToPlay() {
        for (int k = 0; k < count; k++) {
            int at = (shown() + k) % count;
            if (playable(records.get(at))) {
                ItemStack out = records.get(at);
                for (int i = at; i < count - 1; i++) records.set(i, records.get(i + 1));
                records.set(--count, ItemStack.EMPTY);
                shown = count == 0 ? 0 : at % count;
                changed();
                return out;
            }
        }
        return ItemStack.EMPTY;
    }

    /** (A record changer's:) one put back in at the back, to come round again after the rest; false if it's full. */
    public boolean addBack(ItemStack stack) {
        if (count >= SIZE) return false;
        records.set(count++, stack);
        changed();
        return true;
    }

    /** The one showing. */
    public ItemStack showing() {
        return get(shown());
    }

    public NonNullList<ItemStack> all() {
        return records;
    }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, records, true, registries);
        tag.putInt("shown", shown);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        for (int i = 0; i < SIZE; i++) records.set(i, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, records, registries);
        count = 0;
        // (kept in order, the gaps closed)
        NonNullList<ItemStack> packed = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        for (ItemStack s : records) if (!s.isEmpty()) packed.set(count++, s);
        for (int i = 0; i < SIZE; i++) records.set(i, packed.get(i));
        shown = tag.getInt("shown");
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
