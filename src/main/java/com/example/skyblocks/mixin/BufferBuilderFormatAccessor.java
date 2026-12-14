package com.example.skyblocks.mixin;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A buffer builder's vertex format (compat/V puts a vertex's parts in its order). */
@Mixin(BufferBuilder.class)
public interface BufferBuilderFormatAccessor {
    @Accessor("format")
    VertexFormat skyblocks$format();
}
