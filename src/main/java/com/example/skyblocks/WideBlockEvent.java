package com.example.skyblocks;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * A block event whose number needs more than a byte (Level.blockEvent sends only the lowest 8 bits of it to the
 * players): an item's id, a packed offset. Sent to those near, and run there as a block event would be - the block's
 * (or its block entity's) triggerEvent, with the whole number.
 */
public record WideBlockEvent(BlockPos pos, int id, int param) implements CustomPacketPayload {
    public static final Type<WideBlockEvent> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "wide_block_event"));
    public static final StreamCodec<ByteBuf, WideBlockEvent> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, WideBlockEvent::pos,
            ByteBufCodecs.VAR_INT, WideBlockEvent::id,
            ByteBufCodecs.INT, WideBlockEvent::param,
            WideBlockEvent::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Sends it to the players within 64 blocks (as a block event goes). */
    public static void send(ServerLevel level, BlockPos pos, int id, int param) {
        PacketDistributor.sendToPlayersNear(level, null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 64.0, new WideBlockEvent(pos, id, param));
    }

    public static void handle(WideBlockEvent p, IPayloadContext context) {
        context.enqueueWork(() -> com.example.skyblocks.client.ClientAccess.wideBlockEvent(p.pos(), p.id(), p.param())); // (client-only class)
    }
}
