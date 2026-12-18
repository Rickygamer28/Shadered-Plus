package com.example.skyblocks;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The wind chimes' screen, to the server: a song (its notes, packed, sent in pieces - a payload can't be too big - with its
 * name), or play / stop / repeat on or off / clear.
 */
public record WindChimesPayload(BlockPos pos, int action, int part, int parts, String title, byte[] data) implements CustomPacketPayload {
    public static final int SONG = 0, PLAY = 1, STOP = 2, LOOP_ON = 3, LOOP_OFF = 4, CLEAR = 5;
    /** A piece of a song at most this big (bytes). */
    public static final int PIECE = 24 * 1024;
    public static final Type<WindChimesPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "wind_chimes"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WindChimesPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, WindChimesPayload::pos,
            ByteBufCodecs.VAR_INT, WindChimesPayload::action,
            ByteBufCodecs.VAR_INT, WindChimesPayload::part,
            ByteBufCodecs.VAR_INT, WindChimesPayload::parts,
            ByteBufCodecs.stringUtf8(512), WindChimesPayload::title,
            ByteBufCodecs.byteArray(PIECE + 64), WindChimesPayload::data,
            WindChimesPayload::new);

    /** Songs coming in pieces, by who's sending (and where to). */
    private static final Map<UUID, Upload> UPLOADS = new HashMap<>();

    private record Upload(BlockPos pos, byte[][] pieces) {}

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(WindChimesPayload p, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !player.level().isLoaded(p.pos())
                    || player.distanceToSqr(p.pos().getCenter()) > 16 * 16
                    || !(player.level().getBlockEntity(p.pos()) instanceof WindChimesBlockEntity be)) {
                return;
            }
            switch (p.action()) {
                case SONG -> {
                    if (p.parts() < 1 || p.parts() > WindChimesBlockEntity.MAX_BYTES / PIECE + 1 || p.part() < 0 || p.part() >= p.parts()) return;
                    Upload u = UPLOADS.get(player.getUUID());
                    if (u == null || !u.pos().equals(p.pos()) || u.pieces().length != p.parts() || p.part() == 0) {
                        u = new Upload(p.pos(), new byte[p.parts()][]);
                        UPLOADS.put(player.getUUID(), u);
                    }
                    u.pieces()[p.part()] = p.data();
                    for (byte[] b : u.pieces()) if (b == null) return;
                    UPLOADS.remove(player.getUUID());
                    int size = 0;
                    for (byte[] b : u.pieces()) size += b.length;
                    if (size > WindChimesBlockEntity.MAX_BYTES) return;
                    byte[] all = new byte[size];
                    int at = 0;
                    for (byte[] b : u.pieces()) {
                        System.arraycopy(b, 0, all, at, b.length);
                        at += b.length;
                    }
                    if (com.example.skyblocks.chimes.ChimeSong.decode(all) == null) return; // (not a song)
                    be.setSong(all, p.title(), player.getGameProfile().getName());
                }
                case PLAY -> be.play();
                case STOP -> be.stop();
                case LOOP_ON -> be.setLoop(true);
                case LOOP_OFF -> be.setLoop(false);
                case CLEAR -> be.clear();
                default -> {}
            }
        });
    }
}
