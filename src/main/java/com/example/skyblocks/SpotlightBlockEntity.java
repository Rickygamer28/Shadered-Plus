package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** A spotlight: its colour, on / off, and aimed one way (aimYaw, aimPitch) or following players; on the client, where its lamp points now (turning smoothly). */
public class SpotlightBlockEntity extends BlockEntity {
    private int colour = 0xFFF4D8;
    private boolean on = true;
    private boolean aimed;
    private float aimYaw, aimPitch;
    public float yaw, pitch = -0.6F;
    public long turnedAt;

    public SpotlightBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SPOTLIGHT.get(), pos, state);
        if (state.getBlock() instanceof BeamLightBlock) {
            colour = 0xFFFFFF; // (a beam light: pure white)
        }
    }

    public int colour() {
        return colour;
    }

    /** Its pattern (a gobo, cut from paper) in the pool of light: 0 plain, 1 stars, 2 dots, 3 a ring, 4 leaves. */
    private int pattern;
    /** How wide its beam spreads: 0 narrow, 1 as ever, 2 wide. */
    private int width = 1;
    public static final int PATTERNS = 5;
    /** Strobe: flashing on the music's hardest beats (no music: shining steadily). Off at first. */
    private boolean strobe;
    /** (Client: where its sway to the music has got to.) */
    public float swayPhase;
    public long swayedAt;

    public boolean strobe() {
        return strobe;
    }

    public void setStrobe(boolean s) {
        strobe = s;
        changed();
    }

    public int pattern() {
        return pattern;
    }

    public int width() {
        return width;
    }

    public void setPattern(int p) {
        pattern = Math.floorMod(p, PATTERNS);
        changed();
    }

    public void setWidth(int w) {
        width = Math.floorMod(w, 3);
        changed();
    }

    public boolean on() {
        return on;
    }

    public void setColour(int c) {
        colour = c;
        changed();
    }

    public void setOn(boolean o) {
        on = o;
        changed();
    }

    public boolean aimed() {
        return aimed;
    }

    public float aimYaw() {
        return aimYaw;
    }

    public float aimPitch() {
        return aimPitch;
    }

    /** Points it that way and keeps it there (yaw round from south, pitch up; radians). */
    public void aim(float yaw, float pitch) {
        aimed = true;
        aimYaw = yaw;
        aimPitch = Math.max(-1.5707F, Math.min(1.5707F, pitch));
        changed();
    }

    /** Back to following the nearest player. */
    public void follow() {
        aimed = false;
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
        tag.putInt("colour", colour);
        tag.putBoolean("off", !on);
        if (pattern != 0) tag.putInt("pattern", pattern);
        if (width != 1) tag.putInt("width", width);
        if (strobe) tag.putBoolean("strobe", true);
        if (aimed) {
            tag.putFloat("aim_yaw", aimYaw);
            tag.putFloat("aim_pitch", aimPitch);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        colour = tag.contains("colour") ? tag.getInt("colour") : getBlockState().getBlock() instanceof BeamLightBlock ? 0xFFFFFF : 0xFFF4D8;
        on = !tag.getBoolean("off");
        pattern = Math.floorMod(tag.getInt("pattern"), PATTERNS);
        width = tag.contains("width") ? Math.floorMod(tag.getInt("width"), 3) : 1;
        strobe = tag.getBoolean("strobe");
        aimed = tag.contains("aim_yaw");
        aimYaw = tag.getFloat("aim_yaw");
        aimPitch = tag.getFloat("aim_pitch");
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
