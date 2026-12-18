package com.example.skyblocks;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** An upgrade for the quarry, put in one of its upgrade slots. */
public class QuarryUpgradeItem extends Item {
    public enum Kind {
        SPEED("speed"), FORTUNE("fortune"), SILK_TOUCH("silk_touch"), CHUNK_LOADER("chunk_loader"), ORE_RADAR("ore_radar"), QUIET("quiet"), ENERGY("energy");

        public final String id;

        Kind(String id) {
            this.id = id;
        }
    }

    private final Kind kind;

    public QuarryUpgradeItem(Kind kind, Properties properties) {
        super(properties.stacksTo(kind == Kind.SPEED ? 3 : 1));
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.quarry_upgrade." + kind.id).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.quarry_upgrade").withStyle(ChatFormatting.DARK_GRAY));
    }
}
