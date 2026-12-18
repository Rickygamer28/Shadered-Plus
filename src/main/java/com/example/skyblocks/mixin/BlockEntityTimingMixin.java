package com.example.skyblocks.mixin;

import com.example.skyblocks.client.WorldTiming;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Times each block entity drawn in the normal view, by kind, for the F3 screen (WorldTiming). */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityTimingMixin {
    /** With a shader pack: ours with shaders of their own are drawn over the pack's image instead (client/iris/IrisDefer). */
    @Inject(method = "render(Lnet/minecraft/world/level/block/entity/BlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void skyblocks$overShaderPack(BlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, CallbackInfo ci) {
        // (one of ours just broken: the game draws its chunk's old list till the chunk's rebuilt - a lamp's glow, a
        // machine's light shone on a moment after it was gone)
        if (be.isRemoved() && com.example.skyblocks.SkyBlocksMod.MOD_ID.equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()).getNamespace())) {
            ci.cancel();
            return;
        }
        if (com.example.skyblocks.client.iris.IrisDefer.defer(be, partialTick, pose, buffers)) {
            ci.cancel();
        }
    }

    @Inject(method = "render(Lnet/minecraft/world/level/block/entity/BlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;)V",
            at = @At("HEAD"), require = 0)
    private void skyblocks$timeStart(BlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, CallbackInfo ci) {
        WorldTiming.blockEntityStart();
    }

    @Inject(method = "render(Lnet/minecraft/world/level/block/entity/BlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;)V",
            at = @At("RETURN"), require = 0)
    private void skyblocks$timeEnd(BlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, CallbackInfo ci) {
        WorldTiming.blockEntityEnd(be);
    }
}
