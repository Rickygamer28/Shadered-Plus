package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Something done to an aquarium, for the fish of everyone near to answer: a tap on the glass (kind 0: they dart away
 * from where it was knocked) or food sprinkled in (kind 1: flakes drifting down, the fish rising to them). x, y, z:
 * where on the block, in hundredths of a block; seed: how the flakes fall.
 * <p>
 * A tap comes from the player who knocked (who's already seen it) to the server, which passes it on to the others near;
 * food is put in on the server (AquariumBlock) and sent from there to all near.
 */
public record AquariumEventPayload(BlockPos pos, int kind, int x, int y, int z, int seed) implements CustomPacketPayload {
    public static final Type<AquariumEventPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "aquarium_event"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AquariumEventPayload> STREAM_CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC,
            AquariumEventPayload::pos, ByteBufCodecs.VAR_INT, AquariumEventPayload::kind, ByteBufCodecs.VAR_INT, AquariumEventPayload::x,
            ByteBufCodecs.VAR_INT, AquariumEventPayload::y, ByteBufCodecs.VAR_INT, AquariumEventPayload::z, ByteBufCodecs.VAR_INT,
            AquariumEventPayload::seed, AquariumEventPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** On the server: a tap, passed on to the others near (only a real aquarium, only within reach). */
    public static void toServer(AquariumEventPayload p, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp) || p.kind() != 0) return;
            if (sp.distanceToSqr(p.pos().getCenter()) > 10 * 10) return;
            net.minecraft.world.level.block.Block block = sp.level().getBlockState(p.pos()).getBlock();
            if (!(block instanceof AquariumBlock) && !(block instanceof JellyfishTankBlock) && !(block instanceof SmallTankBlock)) return;
            for (ServerPlayer other : sp.serverLevel().getChunkSource().chunkMap.getPlayers(new net.minecraft.world.level.ChunkPos(p.pos()), false)) {
                if (other != sp) PacketDistributor.sendToPlayer(other, p);
            }
        });
    }

    /** On a client: the fish there answer. */
    public static void toClient(AquariumEventPayload p, IPayloadContext context) {
        context.enqueueWork(() -> com.example.skyblocks.client.ClientAccess.aquariumEvent(p.pos(), p.kind(), p.x() / 100.0F, p.y() / 100.0F, p.z() / 100.0F, p.seed()));
    }
}
