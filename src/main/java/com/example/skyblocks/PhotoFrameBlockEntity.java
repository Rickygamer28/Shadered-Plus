package com.example.skyblocks;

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
 * Which photo a frame holds - or a photo album, its photos shown one after another (a slideshow); and whether it glows
 * (glowstone dust: shown at full brightness, even in the dark).
 */
public class PhotoFrameBlockEntity extends BlockEntity {
    @Nullable
    private ModComponents.Photo photo;
    /** Placed from a frame item (it gives the frame back; a frame made straight from a photo goes with its photo). */
    private boolean framed;

    public PhotoFrameBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PHOTO_FRAME.get(), pos, state);
    }

    @Nullable
    public ModComponents.Photo photo() {
        return photo;
    }

    public boolean framed() {
        return framed;
    }

    public void setFramed(boolean framed) {
        this.framed = framed;
        setChanged();
    }

    /** The photo gone with its frame (taken out of a frame that came with it): nothing to give back when it's removed. */
    public void forget() {
        photo = null;
        caption = "";
        album = ItemStack.EMPTY;
        framed = false;
    }

    public ItemStack photoStack() {
        return stack();
    }

    /** The photo's caption ("": none), kept with it in the frame. */
    private String caption = "";
    /** A photo album in it (empty: none): its photos shown in turn, in place of a photo. */
    private ItemStack album = ItemStack.EMPTY;
    /** Whether it glows (shown at full brightness). */
    private boolean glow;

    public String caption() {
        return caption;
    }

    public ItemStack album() {
        return album;
    }

    /** What's in it, to be given back: its album, or its photo. */
    public ItemStack contents() {
        return !album.isEmpty() ? album.copy() : stack();
    }

    /** Whether it holds anything (a photo or an album). */
    public boolean holding() {
        return photo != null || !album.isEmpty();
    }

    /** An album into it, in place of what was there (EMPTY: just emptied). */
    public void setAlbum(ItemStack album) {
        this.album = album.copyWithCount(1);
        this.photo = null;
        this.caption = "";
        sync();
    }

    public boolean glow() {
        return glow;
    }

    public void setGlow(boolean glow) {
        this.glow = glow;
        sync();
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public void setPhoto(@Nullable ModComponents.Photo photo) {
        setPhoto(photo, "");
    }

    public void setPhoto(@Nullable ModComponents.Photo photo, String caption) {
        this.photo = photo;
        this.caption = photo == null ? "" : caption;
        this.album = ItemStack.EMPTY;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public ItemStack stack() {
        ItemStack s = new ItemStack(ModItems.PHOTO.get());
        if (photo != null) {
            s.set(ModComponents.PHOTO.get(), photo);
            PhotoItem.setCaption(s, caption);
        }
        return s;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (photo != null) {
            tag.putInt("photo", photo.id());
            tag.putString("by", photo.by());
            tag.putLong("day", photo.day());
            if (!photo.dim().isEmpty()) {
                tag.putLong("where", photo.where().asLong());
                tag.putString("dim", photo.dim());
            }
            if (photo.filter() != 0) {
                tag.putInt("filter", photo.filter());
            }
            if (photo.shape() != 0) {
                tag.putInt("shape", photo.shape());
            }
            if (photo.printed() != 0) {
                tag.putLong("printed", photo.printed());
            }
            if (!caption.isEmpty()) {
                tag.putString("caption", caption);
            }
        }
        tag.putBoolean("framed", framed);
        if (!album.isEmpty()) {
            tag.put("album", album.save(registries));
        }
        if (glow) {
            tag.putBoolean("glow", true);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        photo = tag.contains("photo") ? new ModComponents.Photo(tag.getInt("photo"), tag.getString("by"), tag.getLong("day"),
                BlockPos.of(tag.getLong("where")), tag.getString("dim"), tag.getInt("filter"), tag.getInt("shape"), tag.getLong("printed")) : null;
        caption = photo == null ? "" : tag.getString("caption");
        framed = tag.getBoolean("framed");
        album = tag.contains("album") ? ItemStack.parseOptional(registries, tag.getCompound("album")) : ItemStack.EMPTY;
        glow = tag.getBoolean("glow");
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
