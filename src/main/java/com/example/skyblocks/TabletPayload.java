package com.example.skyblocks;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Tablet window -> server: the same asks as a television's (TelevisionPayload's actions), for the tablet in this hand. */
public record TabletPayload(int hand, int action, String text, long value) implements CustomPacketPayload {
    public static final Type<TabletPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "tablet"));

    public static final StreamCodec<ByteBuf, TabletPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TabletPayload::hand,
            ByteBufCodecs.VAR_INT, TabletPayload::action,
            ByteBufCodecs.stringUtf8(TelevisionBlockEntity.MAX_SOURCE * 4), TabletPayload::text,
            ByteBufCodecs.VAR_LONG, TabletPayload::value,
            TabletPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(TabletPayload p, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            // (0 main hand, 1 off hand, 2 on: a slot of its inventory - a tablet put away; 10000 on: a curio slot - a pocket
            // player worn)
            ItemStack stack;
            if (p.hand() >= CuriosCompat.FIRST) {
                java.util.List<ItemStack> worn = CuriosCompat.stacks(player);
                stack = p.hand() - CuriosCompat.FIRST < worn.size() ? worn.get(p.hand() - CuriosCompat.FIRST) : ItemStack.EMPTY;
            } else {
                stack = p.hand() >= 2 ? (p.hand() - 2 < player.getInventory().getContainerSize() ? player.getInventory().getItem(p.hand() - 2) : ItemStack.EMPTY)
                        : player.getItemInHand(p.hand() == 1 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            }
            if (!PocketPlayerItem.handheld(stack)) {
                return;
            }
            TabletState s = stack.getOrDefault(ModComponents.TABLET.get(), TabletState.EMPTY);
            if (p.action() == TelevisionPayload.CAST) {
                // (what it plays, where it is, onto a television: value its position)
                net.minecraft.core.BlockPos at = net.minecraft.core.BlockPos.of(p.value());
                if (player.distanceToSqr(at.getCenter()) < 48 * 48 && player.level().isLoaded(at)
                        && player.level().getBlockEntity(TelevisionBlock.anchor(player.level(), at)) instanceof TelevisionBlockEntity tv && !s.source().isEmpty()) {
                    tv.castFrom(s, player.getGameProfile().getName());
                }
                return;
            }
            if ((p.action() == TelevisionPayload.GOTO || p.action() == TelevisionPayload.SEEK || p.action() == TelevisionPayload.READY
                    || p.action() == TelevisionPayload.PLAY || p.action() == TelevisionPayload.PAUSE)
                    && stack.is(ModItems.POCKET_PLAYER.get())
                    && player instanceof net.minecraft.server.level.ServerPlayer member && NowPlaying.isMember(member)) {
                // (a party member's own player asking on - a video it couldn't play, one that ended - or seeking for
                // itself: the host's player decides; taken, it'd only be put back to the host's a moment later and
                // asked again, over and over)
                return;
            }
            stack.set(ModComponents.TABLET.get(), s.apply(p.action(), p.text(), p.value(), player.level().getGameTime(),
                    player.getGameProfile().getName(), player.getRandom()));
            if (stack.is(ModItems.POCKET_PLAYER.get()) && player instanceof net.minecraft.server.level.ServerPlayer sp) {
                NowPlaying.changedOwn(sp, p.action()); // (out of a party they'd joined, or - a host - passed on to theirs)
            }
        });
    }
}
