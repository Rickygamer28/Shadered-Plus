package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** A colour (set with a dye) or RGB mode (cycling through the rainbow): the lava lamp's wax, the fires' flames. */
public class GlowColourBlockEntity extends BlockEntity {
    private int colour;
    private boolean rgb;
    /** (Client only: how lit the fire looks now, 0..1, easing on and off; -1 = not yet drawn.) */
    public float shownLit = -1.0F;
    public long shownLitTime;
    /** A lava lamp's pace: 0 lazy, 1 as ever, 2 lively. */
    private int speed = 1;
    /** A lava lamp turned glitter lamp (glowstone dust): sparkling flakes swirling in coloured liquid instead of wax. */
    private boolean glitter;
    /** (Client only, a lava lamp: how warm its wax is, 0..1 - warming up after it's switched on, cooling after it's off; -1 = not yet seen.) */
    public float warmth = -1.0F;
    public long warmthTime;

    public GlowColourBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int defaultColour) {
        super(type, pos, state);
        this.colour = defaultColour;
    }

    public static GlowColourBlockEntity lavaLamp(BlockPos pos, BlockState state) {
        return new GlowColourBlockEntity(ModBlockEntities.LAVA_LAMP.get(), pos, state, 0xFF6A1A);
    }

    public static GlowColourBlockEntity fire(BlockPos pos, BlockState state) {
        return new GlowColourBlockEntity(ModBlockEntities.FIRE.get(), pos, state, 0xFF8A1E);
    }

    public static GlowColourBlockEntity visualizer(BlockPos pos, BlockState state) {
        GlowColourBlockEntity be = new GlowColourBlockEntity(ModBlockEntities.VISUALIZER.get(), pos, state, 0x3FD0FF);
        be.rgb = true; // (rainbow to start with)
        return be;
    }

    public static GlowColourBlockEntity plasmaBall(BlockPos pos, BlockState state) {
        return new GlowColourBlockEntity(ModBlockEntities.PLASMA_BALL.get(), pos, state, 0xC45CFF);
    }

    public static GlowColourBlockEntity magmaBasin(BlockPos pos, BlockState state) {
        return new GlowColourBlockEntity(ModBlockEntities.MAGMA_BASIN.get(), pos, state, 0xFF5A12);
    }

    public static GlowColourBlockEntity blackHole(BlockPos pos, BlockState state, boolean big) {
        return new GlowColourBlockEntity(ModBlockEntities.BLACK_HOLE.get(), pos, state, big ? 0xFFB070 : 0x9A6BFF);
    }

    public static GlowColourBlockEntity jellyTank(BlockPos pos, BlockState state) {
        return new GlowColourBlockEntity(ModBlockEntities.JELLYFISH_TANK.get(), pos, state, 0x7FB8FF);
    }

    public int colour() { return colour; }
    public int speed() { return speed; }

    public void setSpeed(int speed) {
        this.speed = Math.floorMod(speed, 3);
        changed();
    }
    public boolean glitter() { return glitter; }

    public void setGlitter(boolean glitter) {
        this.glitter = glitter;
        changed();
    }

    public boolean rgb() { return rgb; }

    /** A lava lamp's second wax colour (two-colour wax: every other blob, and the pool at the top) - a dye's id, -1 none. */
    private int second = -1;

    public int second() { return second; }

    public void setSecond(int dye) {
        this.second = dye >= 0 && dye < 16 ? dye : -1;
        changed();
    }

    public void setColour(int colour) {
        this.colour = colour & 0xFFFFFF;
        this.rgb = false;
        changed();
    }

    public void setRgb(boolean rgb) {
        this.rgb = rgb;
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("colour", colour);
        tag.putBoolean("rgb", rgb);
        if (speed != 1) tag.putInt("speed", speed);
        if (glitter) tag.putBoolean("glitter", true);
        if (second >= 0) tag.putInt("second", second);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("colour")) {
            colour = tag.getInt("colour") & 0xFFFFFF;
            rgb = tag.getBoolean("rgb");
        }
        speed = tag.contains("speed") ? Math.floorMod(tag.getInt("speed"), 3) : 1;
        glitter = tag.getBoolean("glitter");
        second = tag.contains("second") ? Math.max(-1, Math.min(15, tag.getInt("second"))) : -1;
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

    /** The colour to show now (RGB mode: cycling, each block a little different). */
    public static int shown(GlowColourBlockEntity be, double seconds) {
        return shown(be, seconds, true);
    }

    /** (eachOwn false: every block in step.) */
    public static int shown(GlowColourBlockEntity be, double seconds, boolean eachOwn) {
        if (!be.rgb) {
            return be.colour;
        }
        float hue = (float) ((seconds * 0.07 + (eachOwn ? (be.worldPosition.hashCode() & 255) / 255.0 : 0.0)) % 1.0);
        return net.minecraft.util.Mth.hsvToRgb(hue, 0.85F, 1.0F);
    }
}
