package com.example.skyblocks.mixin;

import com.example.skyblocks.TimeCrystalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.common.FarmlandWaterManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Farmland's water check while a time crystal hurries it (only then: its extra random ticks, on the server's thread),
 * answered faster - the same rule, asked of the same 162 spots (the farmland's own canBeHydrated, any mod's included,
 * then NeoForge's water tickets), each spot's fluid read straight from its chunk (one lookup a column, not one a spot) as
 * the level reads it, stopping at the first that hydrates it.
 */
@Mixin(FarmBlock.class)
public abstract class FarmlandWaterMixin {
    @Inject(method = "isNearWater", at = @At("HEAD"), cancellable = true)
    private static void skyblocks$nearWaterFast(LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (TimeCrystalBlockEntity.hurrying != Thread.currentThread() || !(level instanceof ServerLevel server)) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        // (the order betweenClosed goes in: x fastest, then y, then z - the first spot that hydrates it is the same one)
        LevelChunk chunk = null;
        int chunkX = Integer.MIN_VALUE, chunkZ = Integer.MIN_VALUE;
        for (int dz = -4; dz <= 4; dz++) {
            for (int dy = 0; dy <= 1; dy++) {
                for (int dx = -4; dx <= 4; dx++) {
                    at.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                    FluidState fluid;
                    if (server.isOutsideBuildHeight(at)) {
                        fluid = net.minecraft.world.level.material.Fluids.EMPTY.defaultFluidState();
                    } else {
                        if (at.getX() >> 4 != chunkX || at.getZ() >> 4 != chunkZ) {
                            chunkX = at.getX() >> 4;
                            chunkZ = at.getZ() >> 4;
                            chunk = server.getChunk(chunkX, chunkZ);
                        }
                        fluid = chunk.getFluidState(at.getX(), at.getY(), at.getZ());
                    }
                    if (state.canBeHydrated(level, pos, fluid, at)) {
                        cir.setReturnValue(true);
                        return;
                    }
                }
            }
        }
        cir.setReturnValue(FarmlandWaterManager.hasBlockWaterTicket(level, pos));
    }
}
