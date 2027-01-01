package com.example.skyblocks;

import com.noodlegamer76.shadered.client.util.SkyblockType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** A block that shows one sky (the Sky Rift, the Sky Beacon): which one, by its name ("sky"). */
public class SkyHolderBlockEntity extends BlockEntity {
    private String sky = "SPACE";
    /** (client: how high the beacon's beam goes, and when that was last looked at) */
    public int beamTop = Integer.MIN_VALUE;
    public long beamChecked = Long.MIN_VALUE;
    /** (client: the beam's tinted stretches - from what height (blocks above it) each starts, its colour, how many) */
    public final int[] tintFrom = new int[8], tint = new int[8];
    public int tints;
    /** A rift's size (0 small, 1 as it always was, 2 large) and the way it's fixed facing (degrees; NaN: turning to face you). */
    public int size = 1;
    public float fixedYaw = Float.NaN;
    /** A beacon's beam (0 straight, 1 twisting spiral, 2 searchlight sweeping the sky); (client) when a redstone pulse last made it flare. */
    public int beam;
    public long flaredAt = Long.MIN_VALUE;
    /** (server: whether it had a redstone signal, last it looked) */
    public boolean powered;
    public static final String[] SIZES = {"small", "medium", "large"}, BEAMS = {"straight", "spiral", "searchlight"};

    /** Its settings changed: kept, and sent to everyone seeing it. */
    public void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    public SkyHolderBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static SkyHolderBlockEntity rift(BlockPos pos, BlockState state) {
        return new SkyHolderBlockEntity(ModBlockEntities.SKY_RIFT.get(), pos, state);
    }

    public static SkyHolderBlockEntity fountain(BlockPos pos, BlockState state) {
        return new SkyHolderBlockEntity(ModBlockEntities.SKY_FOUNTAIN.get(), pos, state);
    }

    public static SkyHolderBlockEntity beacon(BlockPos pos, BlockState state) {
        return new SkyHolderBlockEntity(ModBlockEntities.SKY_BEACON.get(), pos, state);
    }

    @Nullable
    public SkyblockType sky() {
        try {
            return SkyblockType.valueOf(sky);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public void setSky(SkyblockType type) {
        sky = type.name();
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("sky", sky);
        putSettings(tag);
    }

    private void putSettings(CompoundTag tag) {
        if (size != 1) tag.putInt("size", size);
        if (!Float.isNaN(fixedYaw)) tag.putFloat("yaw", fixedYaw);
        if (beam != 0) tag.putInt("beam", beam);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("sky")) {
            sky = tag.getString("sky");
        }
        size = tag.contains("size") ? Math.floorMod(tag.getInt("size"), SIZES.length) : 1;
        fixedYaw = tag.contains("yaw") ? tag.getFloat("yaw") : Float.NaN;
        beam = Math.floorMod(tag.getInt("beam"), BEAMS.length);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putString("sky", sky);
        putSettings(tag);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
