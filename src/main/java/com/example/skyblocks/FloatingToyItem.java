package com.example.skyblocks;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** A rubber duck or a surfboard, as an item: right-click water (or the ground) to put it down there. */
public class FloatingToyItem extends Item {
    private final boolean duck;

    public FloatingToyItem(Properties properties, boolean duck) {
        super(properties);
        this.duck = duck;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        FloatingToy toy = duck ? ModEntities.RUBBER_DUCK.get().create(level) : ModEntities.SURFBOARD.get().create(level);
        if (toy == null || !FloatingToy.place(level, player, hand, toy)) return InteractionResultHolder.pass(stack);
        level.playSound(null, toy.getX(), toy.getY(), toy.getZ(), net.minecraft.sounds.SoundEvents.GENERIC_SPLASH, net.minecraft.sounds.SoundSource.NEUTRAL, 0.3F, duck ? 1.6F : 1.0F);
        stack.consume(1, player);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(duck ? "tooltip.skyblocks.rubber_duck" : "tooltip.skyblocks.surfboard").withStyle(ChatFormatting.GRAY));
    }
}
