package com.example.skyblocks;

import net.minecraft.network.FriendlyByteBuf;
import com.example.skyblocks.compat.StreamCodec;
import com.example.skyblocks.compat.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import com.example.skyblocks.compat.IPayloadContext;

/** A left-click in the air with the sky wand: rub out the lines of sky it's pointed at (SkyWandItem.erase). */
public record EraseTrailPayload() implements CustomPacketPayload {
    public static final EraseTrailPayload INSTANCE = new EraseTrailPayload();
    public static final Type<EraseTrailPayload> TYPE = new Type<>(new ResourceLocation(SkyBlocksMod.MOD_ID, "erase_trail"));
    public static final StreamCodec<FriendlyByteBuf, EraseTrailPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(EraseTrailPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> SkyWandItem.erase(context.player()));
    }
}
