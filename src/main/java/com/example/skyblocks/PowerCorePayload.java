package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The power core's screen: its look chosen (value: which); a block near it set to off / take / give (value: where, and which). */
public record PowerCorePayload(BlockPos pos, int action, int value) implements CustomPacketPayload {
    public static final int SKIN = 0, LINK = 1, FRAMES = 2, CHARGE = 3, NET_DIMS = 4, NET_LOSS = 5, UNLINK = 6, HUM = 7;
    public static final Type<PowerCorePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "power_core_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PowerCorePayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        buf.writeBlockPos(p.pos);
        buf.writeVarInt(p.action);
        buf.writeVarInt(p.value);
    }, buf -> new PowerCorePayload(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(PowerCorePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            // (near it: the screen is opened at it or at its chamber, at most a chamber's half plus reach away)
            if (player.distanceToSqr(payload.pos.getCenter()) > 16.0 * 16.0
                    || !(player.level().getBlockEntity(payload.pos) instanceof PowerCoreBlockEntity be)) {
                return;
            }
            switch (payload.action) {
                case SKIN -> be.setSkin(payload.value);
                case FRAMES -> be.togglePlainFrames();
                case HUM -> be.toggleHum();
                case CHARGE, NET_DIMS, NET_LOSS, UNLINK -> {
                    if (!(player.level() instanceof net.minecraft.server.level.ServerLevel sl)) {
                        return;
                    }
                    CoreNetworks nets = CoreNetworks.get(sl.getServer());
                    net.minecraft.core.GlobalPos here = net.minecraft.core.GlobalPos.of(sl.dimension(), payload.pos);
                    Integer id = nets.netOf(here);
                    if (payload.action == CHARGE) {
                        boolean on = nets.toggleCharging(player.getUUID(), here);
                        player.displayClientMessage(net.minecraft.network.chat.Component.translatable(on ? "message.skyblocks.power_core.charging_on"
                                : "message.skyblocks.power_core.charging_off").withStyle(net.minecraft.ChatFormatting.AQUA), true);
                    } else if (id != null && payload.action == UNLINK) {
                        nets.unlink(here);
                    } else if (id != null) {
                        CoreNetworks.Settings s = nets.settings(id);
                        nets.setSettings(id, payload.action == NET_DIMS ? new CoreNetworks.Settings(!s.acrossDimensions(), s.loss())
                                : new CoreNetworks.Settings(s.acrossDimensions(), !s.loss()));
                    }
                    be.relinkSoon();
                    be.syncSoon();
                }
                case LINK -> {
                    int v = payload.value;
                    BlockPos target = payload.pos.offset((v >> 2 & 63) - 32, (v >> 8 & 63) - 32, (v >> 14 & 63) - 32);
                    be.setMode(target, v & 3);
                }
                default -> {}
            }
        });
    }

    /** Player -> server: a core's history over a span (0 .. 2) - the core at pos, or (monitor) the one the monitor at pos shows. */
    public record HistoryRequest(BlockPos pos, int span, boolean monitor) implements CustomPacketPayload {
        public static final Type<HistoryRequest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "power_core_history_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, HistoryRequest> STREAM_CODEC = StreamCodec.of((buf, p) -> {
            buf.writeBlockPos(p.pos);
            buf.writeVarInt(p.span);
            buf.writeBoolean(p.monitor);
        }, buf -> new HistoryRequest(buf.readBlockPos(), buf.readVarInt(), buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(HistoryRequest m, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (!(context.player() instanceof net.minecraft.server.level.ServerPlayer p) || p.distanceToSqr(m.pos.getCenter()) > 24.0 * 24.0
                        || !p.level().isLoaded(m.pos)) {
                    return;
                }
                PowerCoreBlockEntity core = null;
                if (m.monitor) {
                    if (p.level().getBlockEntity(m.pos) instanceof CoreMonitorBlockEntity mon && mon.core() != null) {
                        core = CoreNetworks.loaded(p.server, mon.core());
                    }
                } else if (p.level().getBlockEntity(m.pos) instanceof PowerCoreBlockEntity be) {
                    core = be;
                }
                if (core != null) {
                    long[][] h = core.history(m.span);
                    net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new History(m.pos, Math.max(0, Math.min(2, m.span)), core.capacity(), h[0], h[1], h[2]));
                }
            });
        }
    }

    /** Server -> player: a core's history (asked for at pos), oldest first: what it held, energy in and out (FE/t). */
    public record History(BlockPos pos, int span, long capacity, long[] stored, long[] in, long[] out) implements CustomPacketPayload {
        public static final Type<History> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "power_core_history"));
        public static final StreamCodec<RegistryFriendlyByteBuf, History> STREAM_CODEC = StreamCodec.of((buf, p) -> {
            buf.writeBlockPos(p.pos);
            buf.writeVarInt(p.span);
            buf.writeVarLong(p.capacity);
            buf.writeLongArray(p.stored);
            buf.writeLongArray(p.in);
            buf.writeLongArray(p.out);
        }, buf -> new History(buf.readBlockPos(), buf.readVarInt(), buf.readVarLong(), buf.readLongArray(new long[PowerCoreBlockEntity.POINTS]),
                buf.readLongArray(new long[PowerCoreBlockEntity.POINTS]), buf.readLongArray(new long[PowerCoreBlockEntity.POINTS])));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(History m, IPayloadContext context) {
            context.enqueueWork(() -> com.example.skyblocks.client.EnergyGraph.received(m.pos, m.span, m.capacity, m.stored, m.in, m.out)); // (client-only)
        }
    }
}
