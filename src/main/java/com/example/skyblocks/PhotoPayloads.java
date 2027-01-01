package com.example.skyblocks;

import io.netty.buffer.ByteBuf;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Photos over the network: a picture just taken (to the server), asking for one, and one sent (to a client). */
public final class PhotoPayloads {
    private PhotoPayloads() {}

    /** Each player's last photo (game time): one a second at most. */
    private static final Map<UUID, Long> LAST = new ConcurrentHashMap<>();

    /** A picture coming in pieces from each player: which take, the pieces so far. */
    private static final class Incoming {
        final int take;
        final byte[][] pieces;
        int got, bytes;

        Incoming(int take, int total) {
            this.take = take;
            this.pieces = new byte[total][];
        }
    }

    private static final Map<UUID, Incoming> INCOMING = new ConcurrentHashMap<>();

    /** A photo taken by hand, not from a tripod (Take's tripod). */
    public static final long BY_HAND = Long.MIN_VALUE;

    /**
     * Player -> server: piece {@code index} of {@code total} of the picture their camera just took (take: which photo),
     * through which filter, and from which tripod (its position; BY_HAND: their own camera).
     */
    public record Take(int take, int index, int total, int filter, long tripod, int shape, byte[] data) implements CustomPacketPayload {
        public static final Type<Take> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "photo_take"));
        public static final StreamCodec<ByteBuf, Take> STREAM_CODEC = StreamCodec.of(
                (buf, m) -> {
                    ByteBufCodecs.VAR_INT.encode(buf, m.take());
                    ByteBufCodecs.VAR_INT.encode(buf, m.index());
                    ByteBufCodecs.VAR_INT.encode(buf, m.total());
                    ByteBufCodecs.VAR_INT.encode(buf, m.filter());
                    ByteBufCodecs.VAR_LONG.encode(buf, m.tripod());
                    ByteBufCodecs.VAR_INT.encode(buf, m.shape());
                    ByteBufCodecs.byteArray(PhotoStore.PIECE).encode(buf, m.data());
                },
                buf -> new Take(ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_LONG.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.byteArray(PhotoStore.PIECE).decode(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(Take m, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (!(context.player() instanceof ServerPlayer p) || m.total <= 0 || m.total > PhotoStore.MAX_BYTES / PhotoStore.PIECE + 1
                        || m.index < 0 || m.index >= m.total) {
                    return;
                }
                Incoming in = INCOMING.get(p.getUUID());
                if (in == null || in.take != m.take || in.pieces.length != m.total) {
                    in = new Incoming(m.take, m.total);
                    INCOMING.put(p.getUUID(), in);
                }
                if (in.pieces[m.index] == null) {
                    in.pieces[m.index] = m.data;
                    in.got++;
                    in.bytes += m.data.length;
                }
                if (in.bytes > PhotoStore.MAX_BYTES) {
                    INCOMING.remove(p.getUUID());
                    return;
                }
                if (in.got < in.pieces.length) {
                    return;
                }
                INCOMING.remove(p.getUUID());
                byte[] all = new byte[in.bytes];
                int at = 0;
                for (byte[] piece : in.pieces) {
                    System.arraycopy(piece, 0, all, at, piece.length);
                    at += piece.length;
                }
                print(p, all, PhotoFilters.clamp(m.filter), m.tripod, PhotoShapes.clamp(m.shape));
            });
        }
    }

    /**
     * A whole picture in: printed, if they've a camera in hand (or it's from a tripod that's just gone off for them),
     * paper, and haven't just taken one.
     */
    private static void print(ServerPlayer p, byte[] data, int filter, long tripod, int shape) {
        BlockPos where = p.blockPosition();
        PhotoSource source = null;
        if (tripod != BY_HAND) {
            BlockPos at = BlockPos.of(tripod);
            if (!(p.serverLevel().getBlockEntity(at) instanceof PhotoSource t) || !t.firedFor(p) || at.distToCenterSqr(p.position()) > TripodBlockEntity.REACH * TripodBlockEntity.REACH) {
                return;
            }
            t.printed();
            source = t;
            where = at;
        } else if (data.length == 0 || cameraHand(p) == null) {
            return;
        }
        if (data.length == 0) {
            return;
        }
        long now = p.serverLevel().getGameTime();
        Long last = LAST.get(p.getUUID());
        if (last != null && now - last < 15) {
            return;
        }
        if (!p.getAbilities().instabuild) { // (a sheet of paper for each print)
            int slot = p.getInventory().findSlotMatchingItem(new ItemStack(Items.PAPER));
            if (slot < 0) {
                p.displayClientMessage(Component.translatable("message.skyblocks.camera.paper").withStyle(ChatFormatting.RED), true);
                return;
            }
            p.getInventory().removeItem(slot, 1);
        }
        LAST.put(p.getUUID(), now);
        int id = PhotoStore.get(p.server).add(data);
        ItemStack photo = new ItemStack(ModItems.PHOTO.get());
        photo.set(ModComponents.PHOTO.get(), new ModComponents.Photo(id, p.getGameProfile().getName(), p.serverLevel().getDayTime() / 24000L + 1,
                where, p.serverLevel().dimension().location().toString(), filter, shape, p.serverLevel().getGameTime()));
        if (source != null && source.keep(photo)) { // (a time-lapse's: into its album)
            return;
        }
        if (!p.getInventory().add(photo)) {
            p.drop(photo, false);
        }
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 0.8F, 1.2F);
    }

    /** Client -> server: send me photo number id. */
    public record Want(int id) implements CustomPacketPayload {
        public static final Type<Want> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "photo_want"));
        public static final StreamCodec<ByteBuf, Want> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(Want::new, Want::id);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(Want m, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer p) {
                    byte[] data = PhotoStore.get(p.server).get(m.id);
                    PacketDistributor.sendToPlayer(p, new Picture(m.id, data == null ? new byte[0] : data));
                }
            });
        }
    }

    /** Server -> client: photo number id (empty: there's none). */
    public record Picture(int id, byte[] data) implements CustomPacketPayload {
        public static final Type<Picture> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "photo_picture"));
        public static final StreamCodec<ByteBuf, Picture> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Picture::id,
                ByteBufCodecs.byteArray(PhotoStore.MAX_BYTES), Picture::data, Picture::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(Picture m, IPayloadContext context) {
            context.enqueueWork(() -> com.example.skyblocks.client.ClientAccess.photo(m.id, m.data)); // (client-only class)
        }
    }

    /** Player -> server: the camera in their hand set to filter {@code filter} (PhotoFilters). */
    public record Filter(int filter) implements CustomPacketPayload {
        public static final Type<Filter> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "camera_filter"));
        public static final StreamCodec<ByteBuf, Filter> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(Filter::new, Filter::filter);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(Filter m, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer p) {
                    InteractionHand hand = cameraHand(p);
                    if (hand != null) {
                        p.getItemInHand(hand).set(ModComponents.CAMERA_FILTER.get(), PhotoFilters.clamp(m.filter));
                    }
                }
            });
        }
    }

    /** Player -> server: their camera's portrait focus on or off. */
    public record Focus(boolean on) implements CustomPacketPayload {
        public static final Type<Focus> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "camera_focus"));
        public static final StreamCodec<ByteBuf, Focus> STREAM_CODEC = ByteBufCodecs.BOOL.map(Focus::new, Focus::on);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(Focus m, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer p) {
                    InteractionHand hand = cameraHand(p);
                    if (hand != null) {
                        p.getItemInHand(hand).set(ModComponents.CAMERA_FOCUS.get(), m.on);
                    }
                }
            });
        }
    }

    /** Looking at a cat through the camera: it poses (OiiaCatEntity.seenThroughCamera). */
    public record CatPose(int cat) implements CustomPacketPayload {
        public static final Type<CatPose> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "camera_cat_pose"));
        public static final StreamCodec<ByteBuf, CatPose> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(CatPose::new, CatPose::cat);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(CatPose m, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer p && cameraHand(p) != null
                        && p.level().getEntity(m.cat) instanceof OiiaCatEntity cat && cat.distanceToSqr(p) < 40 * 40) {
                    cat.seenThroughCamera(p);
                }
            });
        }
    }

    /** The hand holding a camera (main first), or null. */
    static InteractionHand cameraHand(net.minecraft.world.entity.player.Player p) {
        return p.getMainHandItem().getItem() instanceof CameraItem ? InteractionHand.MAIN_HAND
                : p.getOffhandItem().getItem() instanceof CameraItem ? InteractionHand.OFF_HAND : null;
    }
}
