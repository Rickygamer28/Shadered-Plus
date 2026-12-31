package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** An elevator's floor buttons and screen: a floor to go to, its look or its speed chosen (value: which), or its side turned. */
public record ElevatorPayload(BlockPos base, int action, int value) implements CustomPacketPayload {
    public static final int GO = 0, SKIN = 1, SPEED = 2, SIDE = 3, REDSTONE = 4, DOORS = 5, SIZE = 6, HEIGHT = 7, FLOOR_LIST = 8, SOUNDS = 9, MUSIC = 10;
    public static final Type<ElevatorPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "elevator_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ElevatorPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        buf.writeBlockPos(p.base);
        buf.writeVarInt(p.action);
        buf.writeVarInt(p.value);
    }, buf -> new ElevatorPayload(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ElevatorPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (!player.level().isLoaded(payload.base) || !(player.level().getBlockEntity(payload.base) instanceof ElevatorBaseBlockEntity be)) {
                return;
            }
            // (anywhere along its shaft, near it)
            if (!be.shaft().inflate(6.0).contains(player.position())) {
                return;
            }
            switch (payload.action) {
                case GO -> be.call(payload.value, player);
                case SKIN -> be.setSkin(payload.value);
                case SPEED -> be.setSpeed(payload.value);
                case SIDE -> be.nextSide();
                case REDSTONE -> be.toggleRedstone();
                case DOORS -> be.toggleDoors();
                case SIZE -> be.setSize(payload.value);
                case HEIGHT -> be.setCabinHeight(payload.value);
                case FLOOR_LIST -> be.toggleFloorList();
                case SOUNDS -> be.toggleSounds();
                case MUSIC -> be.toggleMusic();
                default -> {}
            }
        });
    }

    /** A floor's own settings, from the elevator's screen: its name, locked to you (or not), who else it lets in. */
    public record Floor(BlockPos base, int floor, int action, String text) implements CustomPacketPayload {
        public static final int NAME = 0, LOCK = 1, ALLOWED = 2;
        public static final Type<Floor> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "elevator_floor"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Floor> STREAM_CODEC = StreamCodec.of((buf, p) -> {
            buf.writeBlockPos(p.base);
            buf.writeVarInt(p.floor);
            buf.writeVarInt(p.action);
            buf.writeUtf(p.text, 400);
        }, buf -> new Floor(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(400)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(Floor m, IPayloadContext context) {
            context.enqueueWork(() -> {
                Player player = context.player();
                if (!player.level().isLoaded(m.base) || !(player.level().getBlockEntity(m.base) instanceof ElevatorBaseBlockEntity be)
                        || !be.shaft().inflate(6.0).contains(player.position()) || m.floor < 0 || m.floor >= be.floors().length) {
                    return;
                }
                if (!be.mayChange(player, m.floor)) {
                    ElevatorBaseBlockEntity.Lock l = be.lock(m.floor);
                    player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.skyblocks.elevator.not_yours",
                            l == null ? "" : l.ownerName()).withStyle(net.minecraft.ChatFormatting.RED), true);
                    return;
                }
                switch (m.action) {
                    case NAME -> be.setName(be.floors()[m.floor], m.text);
                    case LOCK -> be.setLocked(player, m.floor, "1".equals(m.text));
                    case ALLOWED -> be.setAllowed(m.floor, m.text);
                    default -> {}
                }
            });
        }
    }
}
