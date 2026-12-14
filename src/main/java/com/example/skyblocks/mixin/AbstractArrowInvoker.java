package com.example.skyblocks.mixin;

import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** What an arrow (or trident) gives back when picked up - the stack it was shot as (SkyGlow reads its sky). */
@Mixin(AbstractArrow.class)
public interface AbstractArrowInvoker {
    @Invoker("getPickupItem")
    ItemStack skyblocks$pickupItem();
}
