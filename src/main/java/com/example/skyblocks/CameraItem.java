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
 * an album. Sneak + scroll: its filter (PhotoFilters, baked into the photo). Sneak + right-click: its shape (classic 4:3,
 * wide, tall: PhotoShapes). Looking through it, left-click: portrait focus (what it's pointed at sharp, the rest blurred by
 * how far it is from it). In the dark it flashes, lighting what's near. On a tripod it has a self-timer (TripodBlock).
 * (client/CameraClient: the viewfinder, zoom, filters and taking the picture.)
 */
public class CameraItem extends Item {
    public CameraItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) { // (its shape: classic, wide, tall)
            int shape = (PhotoShapes.clamp(stack.getOrDefault(ModComponents.CAMERA_SHAPE.get(), 0)) + 1) % PhotoShapes.CAMERA_COUNT;
            if (!level.isClientSide) {
                stack.set(ModComponents.CAMERA_SHAPE.get(), shape);
                player.displayClientMessage(Component.translatable("message.skyblocks.camera.shape", Component.translatable(PhotoShapes.key(shape))), true);
                level.playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), net.minecraft.sounds.SoundSource.PLAYERS, 0.4F, 1.4F);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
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
        int shape = PhotoShapes.clamp(stack.getOrDefault(ModComponents.CAMERA_SHAPE.get(), 0));
        if (shape != PhotoShapes.CLASSIC) {
            tooltip.add(Component.translatable("tooltip.skyblocks.camera.shape_now", Component.translatable(PhotoShapes.key(shape))).withStyle(ChatFormatting.AQUA));
        }
        if (stack.getOrDefault(ModComponents.CAMERA_FOCUS.get(), false)) {
            tooltip.add(Component.translatable("tooltip.skyblocks.camera.focus_now").withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(Component.translatable("tooltip.skyblocks.camera").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.camera.filter").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.camera.shape").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.camera.focus").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.camera.paper").withStyle(ChatFormatting.GRAY));
    }
}
