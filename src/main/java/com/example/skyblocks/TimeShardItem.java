package com.example.skyblocks;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * A time crystal's upgrade shard, for one of its three slots (TimeCrystalMenu): range (4 blocks further round and 3 higher -
 * two at most), focus (only plants, or only machines), harvest (ripe crops picked and planted again, into a chest beside
 * it) or quiet (no dome, no clock face: a smaller show).
 */
public class TimeShardItem extends Item {
    public enum Kind { RANGE, FOCUS, HARVEST, QUIET }

    private final Kind kind;

    public TimeShardItem(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.time_shard." + kind.name().toLowerCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.time_shard").withStyle(ChatFormatting.DARK_GRAY));
    }
}
