package com.example.skyblocks.compat;

import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** 1.21's STREAM_CODEC fields of vanilla types (BlockPos.STREAM_CODEC ...), for the code ported from 1.21.1. */
public final class StreamCodecs {
    private StreamCodecs() {}

    private static FriendlyByteBuf f(ByteBuf b) {
        return b instanceof FriendlyByteBuf fb ? fb : new FriendlyByteBuf(b);
    }

    public static final StreamCodec<ByteBuf, BlockPos> BLOCK_POS = StreamCodec.of((b, v) -> f(b).writeBlockPos(v), b -> f(b).readBlockPos());
    public static final StreamCodec<ByteBuf, UUID> UUID_CODEC = StreamCodec.of((b, v) -> f(b).writeUUID(v), b -> f(b).readUUID());
    public static final StreamCodec<ByteBuf, ResourceLocation> RESOURCE_LOCATION = StreamCodec.of((b, v) -> f(b).writeResourceLocation(v),
            b -> f(b).readResourceLocation());
    /** (1.20.1 writes an empty stack too) */
    public static final StreamCodec<ByteBuf, ItemStack> OPTIONAL_ITEM = StreamCodec.of((b, v) -> f(b).writeItem(v), b -> f(b).readItem());
    public static final StreamCodec<ByteBuf, ItemStack> ITEM = OPTIONAL_ITEM;
    public static final StreamCodec<ByteBuf, Component> COMPONENT = StreamCodec.of((b, v) -> f(b).writeComponent(v), b -> f(b).readComponent());
    public static final StreamCodec<ByteBuf, Vec3> VEC3 = StreamCodec.of((b, v) -> {
        b.writeDouble(v.x);
        b.writeDouble(v.y);
        b.writeDouble(v.z);
    }, b -> new Vec3(b.readDouble(), b.readDouble(), b.readDouble()));
}
