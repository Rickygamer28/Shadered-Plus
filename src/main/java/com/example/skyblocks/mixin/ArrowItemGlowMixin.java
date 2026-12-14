package com.example.skyblocks.mixin;

import com.example.skyblocks.SkyGlow;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.20.1: an arrow shot from a sky-glowing arrow stack keeps its sky (1.21's arrows remember the stack they were; 1.20.1's
 * don't), for SkyGlow's trail.
 */
@Mixin(ArrowItem.class)
public abstract class ArrowItemGlowMixin {
    @Inject(method = "createArrow", at = @At("RETURN"), require = 0)
    private void skyblocks$glow(Level level, ItemStack stack, LivingEntity shooter, CallbackInfoReturnable<AbstractArrow> cir) {
        String sky = SkyGlow.of(stack);
        if (sky != null && cir.getReturnValue() != null) {
            SkyGlow.mark(cir.getReturnValue(), sky);
        }
    }
}
