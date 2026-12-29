package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** A lava lamp pillar block: its wax's and its liquid's colours (the pillar's bottom block's are the ones shown). */
public class LavaPillarBlockEntity extends BlockEntity {
    public static final int DEFAULT_WAX = 0xFF5A1F, DEFAULT_LIQUID = 0x4A1060;
    private int wax = DEFAULT_WAX, liquid = DEFAULT_LIQUID;
    /** On (its wax moving, glowing) or off; RGB: its wax cycling through the rainbow (as a lava lamp's). */
    private boolean lit = true, rgb;
    /** The block its foot and cap are made of (null: iron, the model's). */
    @org.jetbrains.annotations.Nullable
    private BlockState base;

    @org.jetbrains.annotations.Nullable
    public BlockState base() {
        return base;
    }

    public void setBase(@org.jetbrains.annotations.Nullable BlockState state) {
        base = state;
        changed();
    }

    public LavaPillarBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LAVA_PILLAR.get(), pos, state);
    }

    public int wax() {
        return wax;
    }

    public int liquid() {
        return liquid;
    }

    public void setWax(int c) {
        rgb = false;
        wax = c & 0xFFFFFF;
        changed();
    }

    public boolean lit() {
        return lit;
    }

    /** Its wax's pace (the pillar's bottom block's counts): 0 lazy, 1 as ever, 2 lively. */
    private int speed = 1;
    /** (Server: whether a redstone signal reached the pillar last time - a new one switches it on or off.) */
    boolean powered;
    /** (Client, the bottom block: the wax's own clock - running at its pace, slowing to a stop as it cools - how warm it is, and when last moved on.) */
    public double phase = Double.NaN;
    public float warmth = -1.0F;
    public long warmthTime;

    public int speed() {
        return speed;
    }

    /** A glitter pillar (glowstone dust, the bottom block's for the whole pillar): sparkling flakes swirling instead of wax. */
    private boolean glitter;

    public boolean glitter() {
        return glitter;
    }

    public void setGlitter(boolean glitter) {
        this.glitter = glitter;
        changed();
    }

    public void setSpeed(int s) {
        speed = Math.floorMod(s, 3);
        changed();
    }

    public boolean rgb() {
        return rgb;
    }

    public void setLit(boolean on) {
        lit = on;
        changed();
    }

    public void setRgb(boolean on) {
        rgb = on;
        changed();
    }

    public void setLiquid(int c) {
        liquid = c & 0xFFFFFF;
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (speed != 1) tag.putInt("speed", speed);
        if (glitter) tag.putBoolean("glitter", true);
        tag.putInt("wax", wax);
        tag.putInt("liquid", liquid);
        tag.putBoolean("off", !lit);
        tag.putBoolean("rgb", rgb);
        if (base != null) {
            tag.put("base", net.minecraft.nbt.NbtUtils.writeBlockState(base));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        speed = tag.contains("speed") ? Math.floorMod(tag.getInt("speed"), 3) : 1;
        glitter = tag.getBoolean("glitter");
        wax = tag.contains("wax") ? tag.getInt("wax") : DEFAULT_WAX;
        liquid = tag.contains("liquid") ? tag.getInt("liquid") : DEFAULT_LIQUID;
        lit = !tag.getBoolean("off");
        rgb = tag.getBoolean("rgb");
        base = tag.contains("base")
                ? net.minecraft.nbt.NbtUtils.readBlockState(registries.lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK), tag.getCompound("base"))
                : null;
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
