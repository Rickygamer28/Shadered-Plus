package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/**
 * A koi pond (client/KoiPondRenderer draws its water). A vanilla koi pond also keeps the blocks its rim and floor are
 * made of (chosen in its menu, client/VanillaPondScreen, for the whole pond at once; shown by client/PondModel).
 */
public class KoiPondBlockEntity extends BlockEntity {
    public static final ModelProperty<BlockState> RIM = new ModelProperty<>();
    public static final ModelProperty<BlockState> FLOOR = new ModelProperty<>();
    @Nullable private BlockState rim, floor;

    public KoiPondBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.KOI_POND.get(), pos, state);
    }

    @Nullable public BlockState rim() { return rim; }
    @Nullable public BlockState floor() { return floor; }

    public void setMaterials(@Nullable BlockState rim, @Nullable BlockState floor) {
        if (this.rim == rim && this.floor == floor) {
            return;
        }
        this.rim = rim;
        this.floor = floor;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    /**
     * Who's fed the koi here, and how they know them: each person's feeds (one a minute counts - on three separate
     * times they know you) and when last; not fed for three days, they forget.
     */
    private final java.util.Map<java.util.UUID, long[]> fedBy = new java.util.HashMap<>();
    public static final int KNOW_FEEDS = 3, FORGET = 72000;

    public void fed(java.util.UUID who, long now) {
        long[] f = fedBy.get(who);
        if (f == null) {
            if (fedBy.size() >= 8) fedBy.entrySet().removeIf(e -> now - e.getValue()[1] > FORGET); // (only those still remembered kept)
            if (fedBy.size() >= 8) return;
            fedBy.put(who, f = new long[] {0, now - 100000});
        }
        if (now - f[1] >= 1200 || now < f[1]) f[0] = Math.min(10, feeds(f, now) + 1);
        f[1] = now;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    private static long feeds(long[] f, long now) {
        return now - f[1] > FORGET || now < f[1] ? 0 : f[0];
    }

    /** Whether its koi know this person (fed here often, lately). */
    public boolean knows(java.util.UUID who, long now) {
        long[] f = fedBy.get(who);
        return f != null && feeds(f, now) >= KNOW_FEEDS;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (rim != null) tag.put("rim", NbtUtils.writeBlockState(rim));
        if (floor != null) tag.put("floor", NbtUtils.writeBlockState(floor));
        if (!fedBy.isEmpty()) {
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            fedBy.forEach((who, f) -> {
                CompoundTag t = new CompoundTag();
                t.putUUID("who", who);
                t.putLong("feeds", f[0]);
                t.putLong("last", f[1]);
                list.add(t);
            });
            tag.put("fed_by", list);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        BlockState r0 = rim, f0 = floor;
        var blocks = registries.lookupOrThrow(Registries.BLOCK);
        rim = tag.contains("rim") ? NbtUtils.readBlockState(blocks, tag.getCompound("rim")) : null;
        floor = tag.contains("floor") ? NbtUtils.readBlockState(blocks, tag.getCompound("floor")) : null;
        fedBy.clear();
        for (net.minecraft.nbt.Tag t : tag.getList("fed_by", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            if (c.hasUUID("who")) fedBy.put(c.getUUID("who"), new long[] {c.getLong("feeds"), c.getLong("last")});
        }
        if (level != null && level.isClientSide && (r0 != rim || f0 != floor)) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE); // (redraw the chunk)
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        saveAdditional(tag, registries);
        tag.putBoolean("pond", true); // (never empty: the game skips an empty update, so going back to the defaults wouldn't show)
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        requestModelDataUpdate();
    }

    @Override
    public ModelData getModelData() {
        ModelData.Builder b = ModelData.builder();
        if (rim != null) b.with(RIM, rim);
        if (floor != null) b.with(FLOOR, floor);
        return b.build();
    }
}
