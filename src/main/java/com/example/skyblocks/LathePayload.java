package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A cut started at a Record Lathe: what's to go on its blank (found by the cutter's game). */
public record LathePayload(BlockPos pos, ModComponents.Burned record) implements CustomPacketPayload {
    public static final Type<LathePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "cut_record"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LathePayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, LathePayload::pos,
            ByteBufCodecs.fromCodec(ModComponents.Burned.CODEC), LathePayload::record,
            LathePayload::new);

    public static void handle(LathePayload p, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (player.distanceToSqr(p.pos().getCenter()) > 8 * 8 || !(player.level().getBlockEntity(p.pos()) instanceof RecordLatheBlockEntity lathe)) return;
            ModComponents.Burned r = p.record();
            if (r.source().isEmpty() || r.source().length() > 2048) return;
            java.util.List<String> tracks = r.tracks().size() > 30 ? r.tracks().subList(0, 30) : r.tracks();
            ModComponents.Burned clean = new ModComponents.Burned(r.source(), cut(r.title(), 120), cut(r.artist(), 120), cut(r.cover(), 1024),
                    tracks.stream().map(t -> cut(t, 120)).toList(), Math.max(0, r.seconds()), player.getGameProfile().getName());
            if (lathe.start(clean)) {
                player.level().playSound(null, p.pos(), SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.4F, 1.6F);
            }
        });
    }

    private static String cut(String s, int n) {
        return s.length() > n ? s.substring(0, n) : s;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
