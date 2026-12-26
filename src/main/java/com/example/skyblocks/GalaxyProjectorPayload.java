package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The galaxy projector's screen: which sky (value), on / off, its constellations and its planets shown or not. */
public record GalaxyProjectorPayload(BlockPos pos, int action, int value) implements CustomPacketPayload {
    public static final int MODE = 0, LIT = 1, CONSTELLATIONS = 2, PLANETS = 3;
    public static final Type<GalaxyProjectorPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "galaxy_projector"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GalaxyProjectorPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        buf.writeBlockPos(p.pos);
        buf.writeVarInt(p.action);
        buf.writeVarInt(p.value);
    }, buf -> new GalaxyProjectorPayload(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(GalaxyProjectorPayload m, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            BlockState state = player.level().getBlockState(m.pos);
            if (player.distanceToSqr(m.pos.getCenter()) > 10.0 * 10.0 || !(state.getBlock() instanceof GalaxyProjectorBlock)
                    || !(player.level().getBlockEntity(m.pos) instanceof GalaxyProjectorBlockEntity be)) {
                return;
            }
            switch (m.action) {
                case MODE -> {
                    player.level().setBlock(m.pos, state.setValue(GalaxyProjectorBlock.MODE, Math.floorMod(m.value, GalaxyProjectorBlock.MODES))
                            .setValue(GalaxyProjectorBlock.LIT, true), Block.UPDATE_ALL);
                    player.level().playSound(null, m.pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8F, 1.0F + 0.08F * m.value);
                }
                case LIT -> player.level().setBlock(m.pos, state.cycle(GalaxyProjectorBlock.LIT), Block.UPDATE_ALL);
                case CONSTELLATIONS -> be.toggleConstellations();
                case PLANETS -> be.togglePlanets();
                default -> {}
            }
        });
    }
}
