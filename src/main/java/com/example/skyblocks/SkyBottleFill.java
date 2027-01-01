package com.example.skyblocks;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** A glass bottle used on a sky liquid (where it lies still, a source): a bottle of that sky. */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class SkyBottleFill {
    private SkyBottleFill() {}

    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickItem event) {
        ItemStack stack = event.getItemStack();
        if (!stack.is(Items.GLASS_BOTTLE)) return;
        Player player = event.getEntity();
        Vec3 eye = player.getEyePosition();
        Vec3 to = eye.add(player.getLookAngle().scale(player.blockInteractionRange()));
        BlockHitResult hit = player.level().clip(new ClipContext(eye, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.SOURCE_ONLY, player));
        if (hit.getType() != HitResult.Type.BLOCK) return;
        FluidState fluid = player.level().getFluidState(hit.getBlockPos());
        ModFluids.SkyLiquid liquid = fluid.isSource() ? ModFluids.of(fluid.getFluidType()) : null;
        if (liquid == null) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
        if (player.level().isClientSide) return;
        ItemStack bottle = new ItemStack(ModItems.SKY_BOTTLE.get());
        bottle.set(ModComponents.SKY_BOTTLE.get(), liquid.sky.name());
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOTTLE_FILL, SoundSource.NEUTRAL, 1.0F, 1.2F);
        stack.consume(1, player);
        if (stack.isEmpty()) {
            player.setItemInHand(event.getHand(), bottle);
        } else if (!player.getInventory().add(bottle)) {
            player.drop(bottle, false);
        }
    }
}
