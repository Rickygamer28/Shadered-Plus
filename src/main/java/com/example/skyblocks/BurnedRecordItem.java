package com.example.skyblocks;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * A record burned at a Gaming PC: its cover printed on its label (client/RecordRenderer), what's on it in its
 * tooltip. Played on a Turntable; kept in a Record Crate. It holds the link to the music, not the music: played, it's
 * streamed (so it needs the internet, and the video still up).
 */
public class BurnedRecordItem extends Item {
    public BurnedRecordItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        ModComponents.Burned b = ModComponents.RECORD.get().get(stack);
        return b == null || b.title().isEmpty() ? super.getName(stack) : Component.literal(b.title());
    }

    @Override
    public void appendHoverText(ItemStack stack, @org.jetbrains.annotations.Nullable net.minecraft.world.level.Level context, List<Component> tooltip, TooltipFlag flag) {
        ModComponents.Burned b = ModComponents.RECORD.get().get(stack);
        if (b == null) {
            tooltip.add(Component.translatable("tooltip.skyblocks.burned_record").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (!b.artist().isEmpty()) tooltip.add(Component.literal(b.artist()).withStyle(ChatFormatting.AQUA));
        if (b.tracks().size() > 1) {
            tooltip.add(Component.literal(b.tracks().size() + " tracks" + (b.seconds() > 0 ? "  -  " + time(b.seconds()) : "")).withStyle(ChatFormatting.GRAY));
            int shown = com.example.skyblocks.compat.Compat.shiftDown() ? Math.min(30, b.tracks().size()) : Math.min(5, b.tracks().size());
            for (int i = 0; i < shown; i++) {
                tooltip.add(Component.literal((i + 1) + ". " + b.tracks().get(i)).withStyle(ChatFormatting.DARK_GRAY));
            }
            if (shown < b.tracks().size()) tooltip.add(Component.literal("... (shift for all)").withStyle(ChatFormatting.DARK_GRAY));
        } else if (b.seconds() > 0) {
            tooltip.add(Component.literal(time(b.seconds())).withStyle(ChatFormatting.GRAY));
        }
        if (!b.by().isEmpty()) tooltip.add(Component.literal("Cut by " + b.by()).withStyle(ChatFormatting.DARK_PURPLE));
    }

    private static String time(int s) {
        return s >= 3600 ? s / 3600 + ":" + String.format("%02d:%02d", s / 60 % 60, s % 60) : s / 60 + ":" + String.format("%02d", s % 60);
    }
}
