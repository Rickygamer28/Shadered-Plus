package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The quarry's screen setting its area: how wide, how long, how deep (0: to the bottom). */
public record QuarryPayload(BlockPos pos, int width, int length, int depth) implements CustomPacketPayload {
    public static final Type<QuarryPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "quarry"));
    public static final StreamCodec<RegistryFriendlyByteBuf, QuarryPayload> STREAM_CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, QuarryPayload::pos,
            ByteBufCodecs.VAR_INT, QuarryPayload::width, ByteBufCodecs.VAR_INT, QuarryPayload::length, ByteBufCodecs.VAR_INT, QuarryPayload::depth, QuarryPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(QuarryPayload p, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && player.distanceToSqr(p.pos().getCenter()) < 12 * 12
                    && player.level().getBlockEntity(p.pos()) instanceof QuarryBlockEntity q) {
                q.setArea(p.width(), p.length(), p.depth());
            }
        });
    }
}
