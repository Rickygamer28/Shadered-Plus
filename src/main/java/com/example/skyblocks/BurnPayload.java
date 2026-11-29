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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A blank record burned at a Gaming PC: what's to go on it (found by the burner's game); the record made. */
public record BurnPayload(BlockPos pc, boolean offHand, ModComponents.Burned record) implements CustomPacketPayload {
    public static final Type<BurnPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "burn_record"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BurnPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, BurnPayload::pc,
            ByteBufCodecs.BOOL, BurnPayload::offHand,
            ByteBufCodecs.fromCodec(ModComponents.Burned.CODEC), BurnPayload::record,
            BurnPayload::new);

    public static void handle(BurnPayload p, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (player.distanceToSqr(p.pc().getCenter()) > 8 * 8
                    || !(player.level().getBlockState(p.pc()).getBlock() instanceof GamingGearBlock g) || g.keyboard) return;
            InteractionHand hand = p.offHand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            ItemStack blank = player.getItemInHand(hand);
            if (!blank.is(ModItems.BLANK_RECORD.get())) return;
            ModComponents.Burned r = p.record();
            if (r.source().isEmpty() || r.source().length() > 2048) return;
            java.util.List<String> tracks = r.tracks().size() > 30 ? r.tracks().subList(0, 30) : r.tracks();
            ModComponents.Burned clean = new ModComponents.Burned(r.source(), cut(r.title(), 120), cut(r.artist(), 120), cut(r.cover(), 1024),
                    tracks.stream().map(t -> cut(t, 120)).toList(), Math.max(0, r.seconds()), player.getGameProfile().getName());
            ItemStack burned = new ItemStack(ModItems.BURNED_RECORD.get());
            burned.set(ModComponents.RECORD.get(), clean);
            blank.shrink(1);
            if (blank.isEmpty()) {
                player.setItemInHand(hand, burned);
            } else if (!player.getInventory().add(burned)) {
                player.drop(burned, false);
            }
            player.level().playSound(null, p.pc(), SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.5F, 1.6F);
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
