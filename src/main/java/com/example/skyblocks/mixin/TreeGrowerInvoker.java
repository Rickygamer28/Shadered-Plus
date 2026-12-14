package com.example.skyblocks.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.grower.AbstractTreeGrower;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A tree grower's tree (BonsaiTrees grows it in a pot). */
@Mixin(AbstractTreeGrower.class)
public interface TreeGrowerInvoker {
    @Invoker("getConfiguredFeature")
    ResourceKey<ConfiguredFeature<?, ?>> skyblocks$feature(RandomSource random, boolean flowers);
}
