package com.example.skyblocks;

import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import com.example.skyblocks.compat.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import com.example.skyblocks.compat.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import com.example.skyblocks.compat.IPayloadContext;

/** Joining someone's pocket player party (host: them), or leaving one's party (host: none). */
public record PartyPayload(UUID host) implements CustomPacketPayload {
    public static final Type<PartyPayload> TYPE = new Type<>(new ResourceLocation(SkyBlocksMod.MOD_ID, "party"));
    public static final StreamCodec<FriendlyByteBuf, PartyPayload> STREAM_CODEC = StreamCodec.composite(com.example.skyblocks.compat.StreamCodecs.UUID_CODEC, PartyPayload::host, PartyPayload::new);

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
