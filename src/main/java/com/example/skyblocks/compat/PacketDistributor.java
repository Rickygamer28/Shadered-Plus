package com.example.skyblocks.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

/** 1.21's PacketDistributor, for the code ported from 1.21.1 (sent through {@link Net}). */
public final class PacketDistributor {
    private PacketDistributor() {}

    private static Net.Envelope env(CustomPacketPayload p) {
        return new Net.Envelope(Net.id(p), p);
    }

    public static void sendToServer(CustomPacketPayload payload, CustomPacketPayload... more) {
        Net.CHANNEL.sendToServer(env(payload));
        for (CustomPacketPayload p : more) Net.CHANNEL.sendToServer(env(p));
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload, CustomPacketPayload... more) {
        Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player), env(payload));
        for (CustomPacketPayload p : more) Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player), env(p));
    }

    public static void sendToAllPlayers(CustomPacketPayload payload, CustomPacketPayload... more) {
        Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.ALL.noArg(), env(payload));
        for (CustomPacketPayload p : more) Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.ALL.noArg(), env(p));
    }

    public static void sendToPlayersInDimension(ServerLevel level, CustomPacketPayload payload, CustomPacketPayload... more) {
        Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.DIMENSION.with(level::dimension), env(payload));
        for (CustomPacketPayload p : more) Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.DIMENSION.with(level::dimension), env(p));
    }

    public static void sendToPlayersNear(ServerLevel level, @Nullable ServerPlayer excluded, double x, double y, double z, double radius,
            CustomPacketPayload payload, CustomPacketPayload... more) {
        var point = new net.minecraftforge.network.PacketDistributor.TargetPoint(excluded, x, y, z, radius, level.dimension());
        Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.NEAR.with(() -> point), env(payload));
        for (CustomPacketPayload p : more) Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.NEAR.with(() -> point), env(p));
    }

    public static void sendToPlayersTrackingChunk(ServerLevel level, ChunkPos chunk, CustomPacketPayload payload, CustomPacketPayload... more) {
        var c = level.getChunk(chunk.x, chunk.z);
        Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.TRACKING_CHUNK.with(() -> c), env(payload));
        for (CustomPacketPayload p : more) Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.TRACKING_CHUNK.with(() -> c), env(p));
    }

    public static void sendToPlayersTrackingEntity(Entity entity, CustomPacketPayload payload, CustomPacketPayload... more) {
        Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY.with(() -> entity), env(payload));
        for (CustomPacketPayload p : more) Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY.with(() -> entity), env(p));
    }

    public static void sendToPlayersTrackingEntityAndSelf(Entity entity, CustomPacketPayload payload, CustomPacketPayload... more) {
        Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), env(payload));
        for (CustomPacketPayload p : more) Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), env(p));
    }

    /** (a block's chunk) */
    public static void sendToPlayersTrackingChunk(ServerLevel level, BlockPos pos, CustomPacketPayload payload) {
        sendToPlayersTrackingChunk(level, new ChunkPos(pos), payload);
    }
}
