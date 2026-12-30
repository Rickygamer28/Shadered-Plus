package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** A small fish tank (fishbowl, tall cylinder tank, slim wall tank): which fish live in it (one of three sets). */
public class SmallTankBlockEntity extends BlockEntity {
    public static final int VARIANTS = 3;
    private int variant;
    /** A fishbowl's ornament (0 none, 1 a castle, 2 sea pickles, 3 a treasure chest, 4 seagrass) - and how many sea pickles (1 .. 4). */
    private int ornament, pickles = 1;
    public static final int ORNAMENTS = 5;

    /** The item each ornament is put in with (and given back as). */
    public static net.minecraft.world.item.Item ornamentItem(int ornament) {
        return switch (ornament) {
            case 1 -> net.minecraft.world.item.Items.STONE_BRICKS;
            case 2 -> net.minecraft.world.item.Items.SEA_PICKLE;
            case 3 -> net.minecraft.world.item.Items.CHEST;
            case 4 -> net.minecraft.world.item.Items.SEAGRASS;
            default -> net.minecraft.world.item.Items.AIR;
        };
    }

    /** The ornament this item puts in (0: none). */
    public static int ornamentOf(net.minecraft.world.item.ItemStack stack) {
        for (int k = 1; k < ORNAMENTS; k++) if (stack.is(ornamentItem(k))) return k;
        return 0;
    }

    public int ornament() {
        return ornament;
    }

    public int pickles() {
        return pickles;
    }

    /** What it gives back taken out (its sea pickles, all of them). */
    public net.minecraft.world.item.ItemStack ornamentStack() {
        return ornament == 0 ? net.minecraft.world.item.ItemStack.EMPTY : new net.minecraft.world.item.ItemStack(ornamentItem(ornament), ornament == 2 ? pickles : 1);
    }

    public void setOrnament(int ornament, int pickles) {
        this.ornament = ornament;
        this.pickles = Math.max(1, Math.min(4, pickles));
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
    }

    public SmallTankBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SMALL_TANK.get(), pos, state);
    }

    public int variant() {
        return variant;
    }

    public void cycle() {
        variant = (variant + 1) % VARIANTS;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("variant", variant);
        if (ornament != 0) {
            tag.putInt("ornament", ornament);
            tag.putInt("pickles", pickles);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        variant = Math.floorMod(tag.getInt("variant"), VARIANTS);
        ornament = Math.floorMod(tag.getInt("ornament"), ORNAMENTS);
        pickles = Math.max(1, Math.min(4, tag.getInt("pickles")));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
