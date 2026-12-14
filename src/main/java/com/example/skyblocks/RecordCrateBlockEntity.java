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
    protected void saveAdditional(CompoundTag tag) {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        super.saveAdditional(tag);
        ContainerHelper.saveAllItems(tag, records, true, registries);
        tag.putInt("shown", shown);
    }

    @Override
    public void load(CompoundTag tag) {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        super.load(tag);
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
    public CompoundTag getUpdateTag() {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
