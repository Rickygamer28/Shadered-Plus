package com.example.skyblocks.mixin;

import com.example.skyblocks.ModComponents;
import com.example.skyblocks.SkyGlow;
import net.minecraft.core.HolderLookup;
import com.example.skyblocks.compat.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Trimmed with a Sky Crystal: the armour takes the crystal's sky (SkyGlow), for its trim to show. */
@Mixin(SmithingTrimRecipe.class)
public abstract class SmithingTrimSkyMixin {
    @Inject(method = "assemble(Lnet/minecraft/world/Container;Lnet/minecraft/core/RegistryAccess;)Lnet/minecraft/world/item/ItemStack;",
            at = @At("RETURN"), require = 0)
    private void skyblocks$skyTrim(net.minecraft.world.Container input, net.minecraft.core.RegistryAccess registries, CallbackInfoReturnable<ItemStack> cir) {
        ItemStack out = cir.getReturnValue();
        String sky = SkyGlow.of(input.getItem(2));
        ArmorTrim trim = out.isEmpty() ? null : ArmorTrim.getTrim(registries, out).orElse(null);
        if (sky == null || trim == null) {
            return;
        }
        if (trim.material().unwrapKey().map(k -> k.location().equals(SkyGlow.TRIM_MATERIAL)).orElse(false)) {
            ModComponents.SKY_GLOW.get().set(out, sky);
        }
    }
}
