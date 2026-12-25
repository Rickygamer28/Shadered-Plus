package com.example.skyblocks;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * A camera: hold right-click to look through it (a viewfinder; scroll to zoom), let go to take the photo (without your
 * hand or the HUD), printed on a sheet of paper from your inventory - a Photo to hang on a wall, stand on a table or keep in
 * an album. Sneak + scroll: its filter (PhotoFilters, baked into the photo). On a tripod it has a self-timer (TripodBlock).
 * (client/CameraClient: the viewfinder, zoom, filters and taking the picture.)
 */
public class CameraItem extends Item {
    public CameraItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean paper = player.getAbilities().instabuild || player.getInventory().contains(new ItemStack(Items.PAPER));
        if (!paper) {
            if (level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.skyblocks.camera.paper").withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand); // (looking through it until let go: releaseUsing)
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    /** Let go: the photo taken. */
    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) {
            return;
        }
        if (level.isClientSide) {
            player.playSound(SoundEvents.SPYGLASS_STOP_USING, 1.0F, 1.8F);
            com.example.skyblocks.client.ClientAccess.takePhoto(); // (client-only class)
        }
        player.getCooldowns().addCooldown(this, 20);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int filter = PhotoFilters.clamp(stack.getOrDefault(ModComponents.CAMERA_FILTER.get(), 0));
        if (filter != PhotoFilters.NONE) {
            tooltip.add(Component.translatable("tooltip.skyblocks.photo.filter", Component.translatable(PhotoFilters.key(filter))).withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(Component.translatable("tooltip.skyblocks.camera").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.camera.filter").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.camera.paper").withStyle(ChatFormatting.GRAY));
    }
}
