package com.example.skyblocks;

import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Joining someone's pocket player party (host: them), or leaving one's party (host: none). */
public record PartyPayload(UUID host) implements CustomPacketPayload {
    public static final Type<PartyPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "party"));
    public static final StreamCodec<FriendlyByteBuf, PartyPayload> STREAM_CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, PartyPayload::host, PartyPayload::new);

    public static void handle(PartyPayload p, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (p.host().getMostSignificantBits() == 0 && p.host().getLeastSignificantBits() == 0) {
                NowPlaying.leave(player);
            } else {
                ServerPlayer host = player.server.getPlayerList().getPlayer(p.host());
                if (host != null && host.level() == player.level() && host.distanceToSqr(player) < 64 * 64) {
                    NowPlaying.join(player, p.host());
                }
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
