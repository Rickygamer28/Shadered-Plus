package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** What a player near a beat lamp hears (BeatLampBlockEntity): a beat (-1), or how loud the music is now (0-15). */
public record BeatLampPayload(BlockPos pos, int value) implements CustomPacketPayload {
    public static final Type<BeatLampPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "beat_lamp"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BeatLampPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        buf.writeBlockPos(p.pos);
        buf.writeByte(p.value);
    }, buf -> new BeatLampPayload(buf.readBlockPos(), buf.readByte()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(BeatLampPayload m, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            Level level = player.level();
            // (only from someone near enough to hear it, and only for a beat lamp that's there)
            if (player.distanceToSqr(m.pos.getCenter()) > 40.0 * 40.0 || !level.isLoaded(m.pos)
                    || !(level.getBlockEntity(m.pos) instanceof BeatLampBlockEntity lamp) || !(lamp.getBlockState().getBlock() instanceof BeatLampBlock block)) {
                return;
            }
            if (m.value < 0) {
                long now = level.getGameTime();
                if (lamp.pulsing || now - lamp.lastBeat < 5) {
                    return; // (one pulse a beat, however many players near heard it)
                }
                lamp.lastBeat = now;
                lamp.pulsing = true;
                level.updateNeighborsAt(m.pos, block);
                level.scheduleTick(m.pos, block, 4); // (a fifth of a second)
            } else {
                int loud = Math.min(15, m.value);
                if (loud != lamp.loudness) {
                    lamp.loudness = loud;
                    level.updateNeighbourForOutputSignal(m.pos, block);
                }
            }
        });
    }
}
