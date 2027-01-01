package com.example.skyblocks;

import io.netty.buffer.ByteBuf;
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
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A tripod over the network: its screen's buttons (to the server), and the moment it goes off (to who started it). */
public final class TripodPayloads {
    private TripodPayloads() {}

    public static final int TIMER = 0, START = 1, TURN = 2, TILT = 3, TAKE_CAMERA = 4, LAPSE = 5, TAKE_ALBUM = 6;

    /** Player -> server: one of the tripod screen's buttons (value: the timer's seconds, or degrees to turn or tilt). */
    public record Action(BlockPos pos, int action, int value) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "tripod_action"));
        public static final StreamCodec<ByteBuf, Action> STREAM_CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Action::pos,
                ByteBufCodecs.VAR_INT, Action::action, ByteBufCodecs.VAR_INT, Action::value, Action::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(Action m, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (!(context.player() instanceof ServerPlayer p) || !p.canInteractWithBlock(m.pos, 1.0)
                        || !(p.level().getBlockEntity(m.pos) instanceof TripodBlockEntity be)) {
                    return;
                }
                switch (m.action) {
                    case TIMER -> be.setSeconds(m.value);
                    case START -> TripodBlock.startOrCancel(be, p);
                    case TURN -> be.turn(Math.max(-90, Math.min(90, m.value)));
                    case TILT -> be.tilt(Math.max(-90, Math.min(90, m.value)));
                    case LAPSE -> {
                        be.cycleLapse(p);
                        if (be.lapse() > 0 && be.album().isEmpty()) p.displayClientMessage(message("lapse_album"), true);
                    }
                    case TAKE_ALBUM -> {
                        ItemStack album = be.takeAlbum();
                        if (!album.isEmpty() && !p.getInventory().add(album)) {
                            p.drop(album, false);
                        }
                    }
                    case TAKE_CAMERA -> {
                        ItemStack camera = be.unmount();
                        if (!camera.isEmpty()) {
                            if (!p.getInventory().add(camera)) {
                                p.drop(camera, false);
                            }
                            p.level().playSound(null, m.pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.2F);
                        }
                    }
                    default -> {
                    }
                }
            });
        }
    }

    /** Server -> the one who started it: the tripod at pos has gone off - its picture, from (x, y, z) facing yaw, pitch. */
    public record Shoot(BlockPos pos, double x, double y, double z, float yaw, float pitch, int filter, int shape, int part) implements CustomPacketPayload {
        /** A tripod's ordinary picture (part), a time-lapse's. */
        public Shoot(BlockPos pos, double x, double y, double z, float yaw, float pitch, int filter) {
            this(pos, x, y, z, yaw, pitch, filter, 0, -1);
        }

        public static final Type<Shoot> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "tripod_shoot"));
        public static final StreamCodec<ByteBuf, Shoot> STREAM_CODEC = StreamCodec.of((buf, m) -> {
            BlockPos.STREAM_CODEC.encode(buf, m.pos);
            buf.writeDouble(m.x);
            buf.writeDouble(m.y);
            buf.writeDouble(m.z);
            buf.writeFloat(m.yaw);
            buf.writeFloat(m.pitch);
            ByteBufCodecs.VAR_INT.encode(buf, m.filter);
            ByteBufCodecs.VAR_INT.encode(buf, m.shape);
            buf.writeInt(m.part);
        }, buf -> new Shoot(BlockPos.STREAM_CODEC.decode(buf), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(),
                ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), buf.readInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(Shoot m, IPayloadContext context) {
            context.enqueueWork(() -> com.example.skyblocks.client.ClientAccess.tripodShoot(m.pos, m.x, m.y, m.z, m.yaw, m.pitch, m.filter, m.shape, m.part)); // (client-only)
        }
    }

    static Component message(String key, Object... args) {
        return Component.translatable("message.skyblocks.tripod." + key, args).withStyle(ChatFormatting.YELLOW);
    }
}
