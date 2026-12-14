package com.example.skyblocks;

import com.example.skyblocks.island.IslandData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * A weather globe: the Sky Island put in it (shown inside, in place of the little house), and when it was last shaken
 * (a flurry of snow inside for a few seconds).
 */
public class WeatherGlobeBlockEntity extends BlockEntity {
    private ItemStack island = ItemStack.EMPTY;
    private long shakenAt = Long.MIN_VALUE / 2;
    /** Client only: the decoded island and its model (client/island/IslandInGlobe). */
    @Nullable
    public Object clientView;

    public WeatherGlobeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WEATHER_GLOBE.get(), pos, state);
    }

    public ItemStack islandItem() {
        return island;
    }

    @Nullable
    public IslandData island() {
        return island.isEmpty() ? null : ModComponents.ISLAND.get().get(island);
    }

    public long shakenAt() {
        return shakenAt;
    }

    /** The block its base is made of (null: its own, the model's). */
    @Nullable
    private BlockState base;

    @Nullable
    public BlockState base() {
        return base;
    }

    public void setBase(@Nullable BlockState state) {
        base = state;
        changed();
    }

    public void shake() {
        shakenAt = level != null ? level.getGameTime() : 0L;
        changed();
    }

    /** Puts a Sky Island in (empty: takes it out); gives back the one that was in. */
    public ItemStack swapIsland(ItemStack stack) {
        ItemStack old = island;
        island = stack.copyWithCount(stack.isEmpty() ? 0 : 1);
        changed();
        return old;
    }

    private void changed() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        super.saveAdditional(tag);
        if (!island.isEmpty()) {
            tag.put("island", island.save(new net.minecraft.nbt.CompoundTag()));
        }
        if (base != null) {
            tag.put("base", net.minecraft.nbt.NbtUtils.writeBlockState(base));
        }
        tag.putBoolean("has_base", base != null);
        tag.putBoolean("has_island", !island.isEmpty()); // (always something: an emptied globe reaches clients)
        tag.putLong("shaken", shakenAt);
    }

    @Override
    public void load(CompoundTag tag) {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        super.load(tag);
        ItemStack loaded = tag.contains("island") ? ItemStack.of(tag.getCompound("island")) : ItemStack.EMPTY;
        if (!ItemStack.matches(loaded, island)) {
            island = loaded;
        }
        base = tag.contains("base")
                ? net.minecraft.nbt.NbtUtils.readBlockState(registries.lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK), tag.getCompound("base"))
                : null;
        shakenAt = tag.contains("shaken") ? tag.getLong("shaken") : Long.MIN_VALUE / 2;
    }

    @Override
    public CompoundTag getUpdateTag() {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (clientView instanceof AutoCloseable c) {
            try {
                c.close();
            } catch (Exception ignored) {
                // (nothing to do)
            }
            clientView = null;
        }
    }
}
