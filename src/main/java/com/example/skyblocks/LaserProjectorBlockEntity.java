package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** A party laser: on or off (a redstone signal turns it on too), its pattern, its colour (-1: rainbow). */
public class LaserProjectorBlockEntity extends BlockEntity {
    public static final String[] PATTERNS = {"fan", "cone", "tunnel", "scan", "music", "waves", "starburst"};
    /** How fast its patterns move: 0 slow, 1 as ever, 2 fast. */
    private int speed = 1;

    public int speed() {
        return speed;
    }

    public void setSpeed(int s) {
        speed = Math.floorMod(s, 3);
        changed();
    }
    private boolean on = true, powered;
    private int pattern;
    private int colour = -1;
    /** Text it writes on the wall in lasers, from a named name tag ("" none: its patterns). */
    private String text = "";
    public static final int MAX_TEXT = 24;

    public String text() {
        return text;
    }

    public void setText(String t) {
        text = t == null ? "" : t.length() > MAX_TEXT ? t.substring(0, MAX_TEXT) : t;
        changed();
    }

    public LaserProjectorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LASER_PROJECTOR.get(), pos, state);
    }

    /** Shining now: switched on, or powered. */
    public boolean shining() {
        return on || powered;
    }

    public boolean on() {
        return on;
    }

    public int pattern() {
        return pattern;
    }

    public int colour() {
        return colour;
    }

    public void setOn(boolean v) {
        on = v;
        changed();
    }

    public void setPowered(boolean v) {
        if (v != powered) {
            powered = v;
            changed();
        }
    }

    public void nextPattern() {
        pattern = (pattern + 1) % PATTERNS.length;
        changed();
    }

    public void setColour(int c) {
        colour = c;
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
        tag.putBoolean("on", on);
        tag.putBoolean("powered", powered);
        tag.putInt("pattern", pattern);
        tag.putInt("colour", colour);
        if (speed != 1) tag.putInt("speed", speed);
        if (!text.isEmpty()) tag.putString("text", text);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        on = !tag.contains("on") || tag.getBoolean("on");
        powered = tag.getBoolean("powered");
        pattern = Math.floorMod(tag.getInt("pattern"), PATTERNS.length);
        colour = tag.contains("colour") ? tag.getInt("colour") : -1;
        speed = tag.contains("speed") ? Math.floorMod(tag.getInt("speed"), 3) : 1;
        text = tag.getString("text");
        if (text.length() > MAX_TEXT) text = text.substring(0, MAX_TEXT);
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
