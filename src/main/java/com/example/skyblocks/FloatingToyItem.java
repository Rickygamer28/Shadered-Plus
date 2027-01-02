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
    /** 0 a rubber duck, 1 a surfboard, 2 a beach ball (thrown), 3 an air mattress. */
    private final int kind;

    public FloatingToyItem(Properties properties, int kind) {
        super(properties);
        this.kind = kind;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (kind == 2) { // (a beach ball: thrown, as a yarn ball is)
            level.playSound(null, player.getX(), player.getY(), player.getZ(), net.minecraft.sounds.SoundEvents.SNOWBALL_THROW, net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 0.7F);
            if (!level.isClientSide) {
                BeachBallEntity ball = ModEntities.BEACH_BALL.get().create(level);
                if (ball != null) {
                    net.minecraft.world.phys.Vec3 look = player.getLookAngle();
                    ball.moveTo(player.getX() + look.x * 0.5, player.getEyeY() - 0.35, player.getZ() + look.z * 0.5, player.getYRot(), 0);
                    ball.setDeltaMovement(look.scale(0.6).add(0, 0.15, 0));
                    level.addFreshEntity(ball);
                }
            }
            player.getCooldowns().addCooldown(this, 10);
            stack.consume(1, player);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        boolean duck = kind == 0;
        FloatingToy toy = duck ? ModEntities.RUBBER_DUCK.get().create(level) : kind == 3 ? ModEntities.AIR_MATTRESS.get().create(level)
                : ModEntities.SURFBOARD.get().create(level);
        if (toy == null || !FloatingToy.place(level, player, hand, toy)) return InteractionResultHolder.pass(stack);
        var dyed = stack.get(net.minecraft.core.component.DataComponents.DYED_COLOR);
        if (dyed != null && toy instanceof SurfboardEntity board) board.setColour(dyed.rgb());
        if (dyed != null && toy instanceof AirMattressEntity mattress) mattress.setColour(dyed.rgb());
        level.playSound(null, toy.getX(), toy.getY(), toy.getZ(), net.minecraft.sounds.SoundEvents.GENERIC_SPLASH, net.minecraft.sounds.SoundSource.NEUTRAL, 0.3F, duck ? 1.6F : 1.0F);
        stack.consume(1, player);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(kind == 0 ? "tooltip.skyblocks.rubber_duck" : kind == 1 ? "tooltip.skyblocks.surfboard" : kind == 3 ? "tooltip.skyblocks.air_mattress" : "tooltip.skyblocks.beach_ball").withStyle(ChatFormatting.GRAY));
    }
}
