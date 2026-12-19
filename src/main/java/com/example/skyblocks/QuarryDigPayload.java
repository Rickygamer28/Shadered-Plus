package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * A block a quarry's just dug, to those near: where in its area (along, across, the layer) and what it was - for its
 * look. (Not a block event: those carry a byte each, and the place came over cut short - every block seen dug at the
 * area's edge.)
 */
public record QuarryDigPayload(BlockPos quarry, int i, int j, int y, int state) implements CustomPacketPayload {
    public static final Type<QuarryDigPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "quarry_dig"));
    public static final StreamCodec<RegistryFriendlyByteBuf, QuarryDigPayload> STREAM_CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, QuarryDigPayload::quarry,
            ByteBufCodecs.VAR_INT, QuarryDigPayload::i, ByteBufCodecs.VAR_INT, QuarryDigPayload::j, ByteBufCodecs.VAR_INT, QuarryDigPayload::y,
            ByteBufCodecs.VAR_INT, QuarryDigPayload::state, QuarryDigPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(QuarryDigPayload p, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().level().getBlockEntity(p.quarry()) instanceof QuarryBlockEntity q) q.clientDug(p.i(), p.j(), p.y(), p.state());
        });
    }
}
