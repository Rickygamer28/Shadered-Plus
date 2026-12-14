package com.example.skyblocks;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import com.example.skyblocks.compat.ByteBufCodecs;
import com.example.skyblocks.compat.StreamCodec;
import com.example.skyblocks.compat.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import com.example.skyblocks.compat.IPayloadContext;

/** What the pocket players near you play (and whose parties their players are in): told once a second. */
public record NowPlayingPayload(List<Entry> entries) implements CustomPacketPayload {
    public record Entry(UUID player, String name, TabletState state, UUID host) {
        static final StreamCodec<FriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
                com.example.skyblocks.compat.StreamCodecs.UUID_CODEC, Entry::player,
                ByteBufCodecs.STRING_UTF8, Entry::name,
                TabletState.STREAM_CODEC, Entry::state,
                com.example.skyblocks.compat.StreamCodecs.UUID_CODEC, Entry::host,
                Entry::new);
    }

    public static final Type<NowPlayingPayload> TYPE = new Type<>(new ResourceLocation(SkyBlocksMod.MOD_ID, "now_playing"));
    public static final StreamCodec<FriendlyByteBuf, NowPlayingPayload> STREAM_CODEC = StreamCodec.composite(
            Entry.CODEC.apply(ByteBufCodecs.list(64)), NowPlayingPayload::entries, NowPlayingPayload::new);

    public static void handle(NowPlayingPayload p, IPayloadContext context) {
        context.enqueueWork(() -> com.example.skyblocks.client.ClientAccess.nowPlaying(p)); // (client-only class, never loaded on a server)
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
