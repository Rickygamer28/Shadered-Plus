package com.example.skyblocks;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * A photo album: up to 64 photos (ModComponents.Album). Right-click: opened, a two-page spread at a time
 * (client/AlbumScreen). In the inventory it takes photos like a bundle (right-click a photo onto it, or it onto a photo;
 * right-click it on an empty slot: the last one out). It can lie on a lectern for anyone to look through (AlbumPayloads).
 */
public class AlbumItem extends Item {
    public AlbumItem(Properties properties) {
        super(properties);
    }

    public static ModComponents.Album album(ItemStack stack) {
        return stack.getOrDefault(ModComponents.ALBUM.get(), ModComponents.Album.EMPTY);
    }

    public static boolean isPhoto(ItemStack stack) {
        return stack.getItem() instanceof PhotoItem && stack.has(ModComponents.PHOTO.get());
    }

    /** As many of {@code photos} as there's room for put in (each a photo of its own); how many went in. */
    public static int insert(ItemStack album, ItemStack photos) {
        if (!isPhoto(photos)) {
            return 0;
        }
        List<ItemStack> list = new ArrayList<>(album(album).photos());
        int n = Math.min(photos.getCount(), ModComponents.Album.MAX - list.size());
        for (int i = 0; i < n; i++) {
            list.add(photos.copyWithCount(1));
        }
        if (n > 0) {
            album.set(ModComponents.ALBUM.get(), new ModComponents.Album(list));
        }
        return n;
    }

    /** Photo {@code index} taken out (EMPTY if there's none). */
    public static ItemStack remove(ItemStack album, int index) {
        List<ItemStack> list = new ArrayList<>(album(album).photos());
        if (index < 0 || index >= list.size()) {
            return ItemStack.EMPTY;
        }
        ItemStack out = list.remove(index);
        album.set(ModComponents.ALBUM.get(), new ModComponents.Album(list));
        return out;
    }

    /** Photo {@code index}'s caption set (blank: none). */
    public static void caption(ItemStack album, int index, String text) {
        List<ItemStack> list = new ArrayList<>(album(album).photos());
        if (index < 0 || index >= list.size()) {
            return;
        }
        ItemStack photo = list.get(index).copy();
        PhotoItem.setCaption(photo, text);
        list.set(index, photo);
        album.set(ModComponents.ALBUM.get(), new ModComponents.Album(list));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            com.example.skyblocks.client.ClientAccess.openAlbum(hand); // (client-only class)
        }
        player.playSound(SoundEvents.BOOK_PAGE_TURN, 1.0F, 1.0F);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** It, carried, right-clicked onto a slot: the photo(s) there put in, or (an empty slot) the last one out into it. */
    @Override
    public boolean overrideStackedOnOther(ItemStack album, Slot slot, ClickAction action, Player player) {
        if (action != ClickAction.SECONDARY) {
            return false;
        }
        ItemStack there = slot.getItem();
        if (there.isEmpty()) {
            ModComponents.Album a = album(album);
            if (!a.photos().isEmpty()) {
                ItemStack out = remove(album, a.photos().size() - 1);
                ItemStack left = slot.safeInsert(out);
                if (!left.isEmpty()) {
                    insert(album, left); // (back where it was)
                } else {
                    player.playSound(SoundEvents.BUNDLE_REMOVE_ONE, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
                }
            }
            return true;
        }
        if (isPhoto(there)) {
            int room = ModComponents.Album.MAX - album(album).photos().size();
            if (room > 0) {
                ItemStack taken = slot.safeTake(there.getCount(), room, player);
                int in = insert(album, taken);
                taken.shrink(in);
                if (!taken.isEmpty()) {
                    slot.safeInsert(taken);
                }
                if (in > 0) {
                    player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
                }
            }
            return true;
        }
        return false;
    }

    /** Something carried right-clicked onto it: photos put in; nothing carried: the last photo taken out. */
    @Override
    public boolean overrideOtherStackedOnMe(ItemStack album, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess access) {
        if (action != ClickAction.SECONDARY || !slot.allowModification(player)) {
            return false;
        }
        if (other.isEmpty()) {
            ModComponents.Album a = album(album);
            if (!a.photos().isEmpty()) {
                access.set(remove(album, a.photos().size() - 1));
                player.playSound(SoundEvents.BUNDLE_REMOVE_ONE, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
            }
            return true;
        }
        if (isPhoto(other)) {
            int in = insert(album, other);
            if (in > 0) {
                other.shrink(in);
                player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return !album(stack).photos().isEmpty();
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.min(13, 1 + 12 * album(stack).photos().size() / ModComponents.Album.MAX);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xD9B45A;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.photo_album.count", album(stack).photos().size(), ModComponents.Album.MAX)
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.skyblocks.photo_album").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.photo_album.lectern").withStyle(ChatFormatting.GRAY));
    }
}
