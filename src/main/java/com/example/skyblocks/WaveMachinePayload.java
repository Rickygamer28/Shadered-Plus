package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A wave machine's settings, from its screen (the one using it near it; each checked when applied). */
public record WaveMachinePayload(BlockPos pos, CompoundTag settings) implements CustomPacketPayload {
    public static final Type<WaveMachinePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "wave_machine"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WaveMachinePayload> STREAM_CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, WaveMachinePayload::pos,
            ByteBufCodecs.COMPOUND_TAG, WaveMachinePayload::settings, WaveMachinePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(WaveMachinePayload p, IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            if (player.distanceToSqr(p.pos().getCenter()) > 12 * 12) return;
            if (player.level().getBlockEntity(p.pos()) instanceof WaveMachineBlockEntity be) be.apply(p.settings());
        });
    }
}
