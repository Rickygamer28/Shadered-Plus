package com.example.skyblocks;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * A pocket player: music in your pocket (a tablet without its picture - client/tv) - songs, playlists, Spotify and
 * YouTube Music links, files - its song's words floating in the world round you as they're sung (client/LyricsWorld),
 * in the style you choose (client/LyricsSettings). Others near you hear it and see its words; join their party and
 * you all play the same, in step. Dye it any colour.
 */
public class PocketPlayerItem extends TabletItem {
    public PocketPlayerItem(Properties properties) {
        super(properties);
    }

    /** Whether this plays like a tablet (its state on it, played wherever it's held or carried). */
    public static boolean handheld(ItemStack stack) {
        return stack.is(ModItems.TABLET.get()) || stack.is(ModItems.POCKET_PLAYER.get());
    }

    @Override
    public void appendHoverText(ItemStack stack, @org.jetbrains.annotations.Nullable net.minecraft.world.level.Level context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.pocket_player").withStyle(ChatFormatting.GRAY));
        TabletState s = ModComponents.TABLET.get().get(stack);
        if (s != null && !s.source().isEmpty()) {
            String src = s.source();
            tooltip.add(Component.literal(src.startsWith("file") ? "Playing a file" : src.length() > 48 ? src.substring(0, 48) + "..." : src)
                    .withStyle(ChatFormatting.DARK_AQUA));
        }
    }
}
