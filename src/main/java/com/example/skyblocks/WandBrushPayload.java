package com.example.skyblocks;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Sneak + scroll with the sky wand: its next brush (dir above 0) or the one before (SkyWandItem.cycleBrush). */
public record WandBrushPayload(int dir) implements CustomPacketPayload {
    public static final Type<WandBrushPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "wand_brush"));
    public static final StreamCodec<ByteBuf, WandBrushPayload> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(WandBrushPayload::new, WandBrushPayload::dir);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(WandBrushPayload m, IPayloadContext context) {
        context.enqueueWork(() -> SkyWandItem.cycleBrush(context.player(), m.dir));
    }
}
