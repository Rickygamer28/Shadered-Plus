package com.example.skyblocks.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Fishing in a koi pond (PondFishing): a bite there is a bite as in water - the hook's nibble (reeling in now catches
 * something) and its biting flag (the float dipping, for everyone watching).
 */
@Mixin(FishingHook.class)
public interface FishingHookAccessor {
    @Accessor("nibble")
    int skyblocks$nibble();

    @Accessor("nibble")
    void skyblocks$setNibble(int value);

    @Accessor("DATA_BITING")
    static EntityDataAccessor<Boolean> skyblocks$biting() {
        throw new AssertionError();
    }
}
