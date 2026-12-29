package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * A key pressed while typing in a Gaming Keyboard's search (client/tv/SearchScreen): to the server, then on to everyone
 * near it - its key lights up on the keyboard (client/GamingGearRenderer), so all can see someone typing.
 */
public record KeyPressPayload(BlockPos pos, int key) implements CustomPacketPayload {
    /** The keyboard's keys: 14 across, 5 rows (row 0 the spacebar's, nearest the one typing). */
    public static final int KEYS = 14 * 5;
    public static final Type<KeyPressPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "key_press"));
    public static final StreamCodec<RegistryFriendlyByteBuf, KeyPressPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, KeyPressPayload::pos,
            ByteBufCodecs.VAR_INT, KeyPressPayload::key,
            KeyPressPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(KeyPressPayload p, IPayloadContext context) {
        if (p.key() < 0 || p.key() >= KEYS) return;
        context.enqueueWork(() -> {
            if (context.flow().isServerbound()) {
                if (!(context.player() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level) || !level.isLoaded(p.pos())
                        || player.distanceToSqr(p.pos().getCenter()) > 12 * 12 || !(level.getBlockEntity(p.pos()) instanceof GamingGearBlockEntity)) {
                    return;
                }
                PacketDistributor.sendToPlayersTrackingChunk(level, new net.minecraft.world.level.ChunkPos(p.pos()), p);
            } else if (context.player().level().getBlockEntity(p.pos()) instanceof GamingGearBlockEntity be) {
                be.pressedAt[p.key()] = System.nanoTime(); // (client: lit, fading)
            }
        });
    }
}
