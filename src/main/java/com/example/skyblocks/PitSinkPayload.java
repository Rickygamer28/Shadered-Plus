package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Something dropped on a void-bin bottomless pit, sinking away (BottomlessPitBlock): which pit, where it lay, what it
 * was, and its age and bob (so it goes on turning and bobbing just as it was) - to those near, to see it go
 * (client/PitSinks).
 */
public record PitSinkPayload(BlockPos pit, double x, double y, double z, ItemStack stack, int age, float bob, int id) implements CustomPacketPayload {
    public static final Type<PitSinkPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "pit_sink"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PitSinkPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        BlockPos.STREAM_CODEC.encode(buf, p.pit);
        buf.writeDouble(p.x);
        buf.writeDouble(p.y);
        buf.writeDouble(p.z);
        ItemStack.STREAM_CODEC.encode(buf, p.stack);
        buf.writeVarInt(p.age);
        buf.writeFloat(p.bob);
        buf.writeVarInt(p.id);
    }, buf -> new PitSinkPayload(BlockPos.STREAM_CODEC.decode(buf), buf.readDouble(), buf.readDouble(), buf.readDouble(), ItemStack.STREAM_CODEC.decode(buf),
            buf.readVarInt(), buf.readFloat(), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(PitSinkPayload p, IPayloadContext context) {
        context.enqueueWork(() -> com.example.skyblocks.client.PitSinks.add(p));
    }
}
