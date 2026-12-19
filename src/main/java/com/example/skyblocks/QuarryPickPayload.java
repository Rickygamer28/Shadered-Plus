package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The quarry's pickaxe screen: the pickaxe its little miner swings (any pickaxe there is - an item id). */
public record QuarryPickPayload(BlockPos pos, String item) implements CustomPacketPayload {
    public static final Type<QuarryPickPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "quarry_pick"));
    public static final StreamCodec<RegistryFriendlyByteBuf, QuarryPickPayload> STREAM_CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, QuarryPickPayload::pos,
            ByteBufCodecs.stringUtf8(256), QuarryPickPayload::item, QuarryPickPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(QuarryPickPayload p, IPayloadContext context) {
        context.enqueueWork(() -> {
            ResourceLocation id = ResourceLocation.tryParse(p.item());
            if (id == null || !(context.player() instanceof ServerPlayer player) || player.distanceToSqr(p.pos().getCenter()) > 12 * 12
                    || !(player.level().getBlockEntity(p.pos()) instanceof QuarryBlockEntity q)) {
                return;
            }
            BuiltInRegistries.ITEM.getOptional(id).filter(QuarryBlockEntity::isPickaxe).ifPresent(q::setPick);
        });
    }
}
