package com.example.skyblocks.mixin;

import com.example.skyblocks.client.CameraClient;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A tripod's picture being taken (client/CameraClient): the game's camera put at the tripod's lens for those few frames,
 * looking its way - and "detached", so the one who started it is drawn too (they're in the picture).
 */
@Mixin(value = Camera.class, remap = false)
public abstract class CameraTripodMixin {
    @Shadow
    private boolean detached;

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Inject(method = "setup", at = @At("TAIL"), require = 0)
    private void skyblocks$tripodView(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo ci) {
        CameraClient.Tripod tripod = CameraClient.tripodView();
        if (tripod == null || (Object) this != Minecraft.getInstance().gameRenderer.getMainCamera()) {
            return;
        }
        setRotation(tripod.yaw(), tripod.pitch());
        setPosition(tripod.eye());
        this.detached = true;
    }
}
