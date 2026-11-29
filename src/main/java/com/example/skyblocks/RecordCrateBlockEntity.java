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

/** A record crate's records (up to 10, in order; the front one's cover shown full), drawn by client/RecordCrateRenderer. */
public class RecordCrateBlockEntity extends BlockEntity {
    public static final int SIZE = 10;
    private final NonNullList<ItemStack> records = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private int count;

    public RecordCrateBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RECORD_CRATE.get(), pos, state);
    }

    public int count() {
        return count;
    }

    /** Record i (0 the front). */
    public ItemStack get(int i) {
        return i < count ? records.get(i) : ItemStack.EMPTY;
    }

    /** One put in at the front; false if it's full. */
    public boolean add(ItemStack stack) {
        if (count >= SIZE) return false;
        for (int i = count; i > 0; i--) records.set(i, records.get(i - 1));
        records.set(0, stack);
        count++;
        changed();
        return true;
    }

    /** The front one taken out. */
    public ItemStack take() {
        if (count == 0) return ItemStack.EMPTY;
        ItemStack out = records.get(0);
        for (int i = 0; i < count - 1; i++) records.set(i, records.get(i + 1));
        records.set(--count, ItemStack.EMPTY);
        changed();
        return out;
    }

    /** Flipped through: the front one to the back. */
    public void flip() {
        if (count < 2) return;
        ItemStack front = records.get(0);
        for (int i = 0; i < count - 1; i++) records.set(i, records.get(i + 1));
        records.set(count - 1, front);
        changed();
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
