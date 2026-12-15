package com.example.skyblocks;

import com.noodlegamer76.shadered.client.util.SkyblockType;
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
import org.jetbrains.annotations.Nullable;

/**
 * A door's lower half (ShaderDoorBlock): what it shows - a sky (the sky door, a painted door given a sky), the block a
 * painted door looks like, whether an arcade door is locked to its high scorers - and, on the client, how far open it's
 * drawn and when it last opened (client/ShaderDoorRenderer).
 */
public class ShaderDoorBlockEntity extends BlockEntity {
    private String sky = "";
    @Nullable
    private BlockState look;
    private boolean locked;
    /** The hole it's stretched across (0 wide: none - it stands by itself, 1 by 2): its size, where its bottom left is from the door
     * (blocks to the door's right, as you look at its front, and up), and which of its blocks are in the hole (bit x + 8 y). */
    private int fitW, fitH, fitX, fitY;
    private long fitMask;

    /** Client only: how far open it's drawn (0 shut .. 1 open), what it was last, when it last opened / a cat came through (game ticks). */
    public float anim = -1.0F;
    public boolean wasOpen;
    public long openedAt = Long.MIN_VALUE / 2, flapAt = Long.MIN_VALUE / 2, lastFrame;

    public ShaderDoorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SHADER_DOOR.get(), pos, state);
    }

    @Nullable
    public SkyblockType sky() {
        if (sky.isEmpty()) {
            return null;
        }
        try {
            return SkyblockType.valueOf(sky);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Nullable
    public BlockState look() {
        return look;
    }

    public boolean fitted() {
        return fitW > 0;
    }

    public int fitW() {
        return fitted() ? fitW : 1;
    }

    public int fitH() {
        return fitted() ? fitH : 2;
    }

    public int fitX() {
        return fitted() ? fitX : 0;
    }

    public int fitY() {
        return fitted() ? fitY : 0;
    }

    /** Which blocks of the hole are in it: bit x + 8 y. */
    public long fitMask() {
        return fitted() ? fitMask : 1L | 1L << 8;
    }

    public void setFit(int w, int h, int x, int y, long mask) {
        fitW = w;
        fitH = h;
        fitX = x;
        fitY = y;
        fitMask = mask;
        changed();
    }

    /** Where each of the hole's blocks is (the door's own two too). */
    public java.util.List<BlockPos> cells(net.minecraft.core.Direction front) {
        java.util.List<BlockPos> out = new java.util.ArrayList<>();
        net.minecraft.core.Direction right = front.getCounterClockWise();
        long mask = fitMask();
        for (int j = 0; j < fitH(); j++) {
            for (int i = 0; i < fitW(); i++) {
                if ((mask >>> (i + 8 * j) & 1L) != 0) {
                    out.add(worldPosition.relative(right, fitX() + i).above(fitY() + j));
                }
            }
        }
        return out;
    }

    public boolean locked() {
        return locked;
    }

    /** A sky to show (and no block look). */
    public void setSky(SkyblockType type) {
        sky = type.name();
        look = null;
        changed();
    }

    /** A block to look like (and no sky). */
    public void setLook(BlockState state) {
        look = state;
        sky = "";
        changed();
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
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
        if (!sky.isEmpty()) {
            tag.putString("sky", sky);
        }
        if (look != null) {
            tag.put("look", NbtUtils.writeBlockState(look));
        }
        if (locked) {
            tag.putBoolean("locked", true);
        }
        if (fitW > 0) {
            tag.putIntArray("fit", new int[] {fitW, fitH, fitX, fitY});
            tag.putLong("fitMask", fitMask);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        sky = tag.getString("sky");
        look = tag.contains("look") ? NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("look")) : null;
        if (look != null && look.isAir()) {
            look = null;
        }
        locked = tag.getBoolean("locked");
        int[] fit = tag.getIntArray("fit");
        if (fit.length == 4) {
            fitW = fit[0];
            fitH = fit[1];
            fitX = fit[2];
            fitY = fit[3];
            fitMask = tag.getLong("fitMask");
        } else {
            fitW = 0;
        }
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

    /** Block event 1: a cat came through the flap (its flap swings). */
    @Override
    public boolean triggerEvent(int id, int param) {
        if (id == 1) {
            if (level != null && level.isClientSide) {
                flapAt = level.getGameTime();
            }
            return true;
        }
        return super.triggerEvent(id, param);
    }
}
