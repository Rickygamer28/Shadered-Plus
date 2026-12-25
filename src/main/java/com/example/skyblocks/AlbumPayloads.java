package com.example.skyblocks;

import io.netty.buffer.ByteBuf;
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
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * A photo album over the network: a photo taken out or captioned (from the album in your hand), an album on a lectern
 * opened for whoever right-clicks it (the client doesn't know what a lectern holds), and taken off it.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class AlbumPayloads {
    private AlbumPayloads() {}

    public static final int TAKE_OUT = 0, CAPTION = 1;

    /** Player -> server: photo {@code index} of the album in their hand (0 main, 1 off) taken out, or given a caption. */
    public record Edit(int hand, int action, int index, String text) implements CustomPacketPayload {
        public static final Type<Edit> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "album_edit"));
        public static final StreamCodec<ByteBuf, Edit> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Edit::hand,
                ByteBufCodecs.VAR_INT, Edit::action, ByteBufCodecs.VAR_INT, Edit::index, ByteBufCodecs.stringUtf8(PhotoItem.MAX_CAPTION * 4), Edit::text, Edit::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(Edit m, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (!(context.player() instanceof ServerPlayer p)) {
                    return;
                }
                ItemStack album = p.getItemInHand(m.hand == 1 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
                if (!(album.getItem() instanceof AlbumItem)) {
                    return;
                }
                if (m.action == TAKE_OUT) {
                    ItemStack photo = AlbumItem.remove(album, m.index);
                    if (!photo.isEmpty()) {
                        if (!p.getInventory().add(photo)) {
                            p.drop(photo, false);
                        }
                        p.level().playSound(null, p.blockPosition(), SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.PLAYERS, 0.8F, 1.0F);
                    }
                } else if (m.action == CAPTION) {
                    AlbumItem.caption(album, m.index, m.text);
                }
            });
        }
    }

    /** Server -> client: the album on the lectern at pos, to look through. */
    public record Open(BlockPos pos, ModComponents.Album album) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "album_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> STREAM_CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Open::pos,
                ModComponents.Album.STREAM_CODEC, Open::album, Open::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(Open m, IPayloadContext context) {
            context.enqueueWork(() -> com.example.skyblocks.client.ClientAccess.openAlbumOnLectern(m.pos, m.album)); // (client-only class)
        }
    }

    /** Player -> server: the album on the lectern at pos taken. */
    public record TakeFromLectern(BlockPos pos) implements CustomPacketPayload {
        public static final Type<TakeFromLectern> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "album_lectern_take"));
        public static final StreamCodec<ByteBuf, TakeFromLectern> STREAM_CODEC = BlockPos.STREAM_CODEC.map(TakeFromLectern::new, TakeFromLectern::pos);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(TakeFromLectern m, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (!(context.player() instanceof ServerPlayer p) || !p.mayBuild() || !p.canInteractWithBlock(m.pos, 1.0)
                        || !(p.level().getBlockEntity(m.pos) instanceof LecternBlockEntity lectern) || !(lectern.getBook().getItem() instanceof AlbumItem)) {
                    return;
                }
                ItemStack album = lectern.getBook().copy();
                lectern.setBook(ItemStack.EMPTY);
                BlockState state = p.level().getBlockState(m.pos);
                if (state.getBlock() instanceof LecternBlock) {
                    LecternBlock.resetBookState(p, p.level(), m.pos, state, false);
                }
                if (!p.getInventory().add(album)) {
                    p.drop(album, false);
                }
            });
        }
    }

    /** An album on a lectern: opened (ours, not the book's screen). */
    @SubscribeEvent
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof ServerPlayer p)
                || !(event.getLevel().getBlockEntity(event.getPos()) instanceof LecternBlockEntity lectern) || !(lectern.getBook().getItem() instanceof AlbumItem)) {
            return;
        }
        if (p.isSecondaryUseActive() && !p.getItemInHand(event.getHand()).isEmpty()) {
            return; // (using what's in hand on it, as ever)
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() == InteractionHand.MAIN_HAND) {
            PacketDistributor.sendToPlayer(p, new Open(event.getPos(), AlbumItem.album(lectern.getBook())));
        }
    }
}
