package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A block's setting (BlockSettings) moved on to its next choice (or back), from its settings screen. */
public record BlockSettingPayload(BlockPos pos, String property, boolean back) implements CustomPacketPayload {
    public static final Type<BlockSettingPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "block_setting"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BlockSettingPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        buf.writeBlockPos(p.pos);
        buf.writeUtf(p.property, 64);
        buf.writeBoolean(p.back);
    }, buf -> new BlockSettingPayload(buf.readBlockPos(), buf.readUtf(64), buf.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(BlockSettingPayload m, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            // (near enough first - before looking at the block, so nobody far off can make the server load its chunk)
            if (player.distanceToSqr(m.pos.getCenter()) > 10.0 * 10.0 || !player.level().isLoaded(m.pos)) {
                return;
            }
            BlockState state = player.level().getBlockState(m.pos);
            if (!(state.getBlock() instanceof BlockSettings settings)) {
                return;
            }
            for (Property<?> p : settings.settings()) {
                if (p.getName().equals(m.property)) {
                    settings.applySetting(player.level(), m.pos, state, BlockSettings.next(state, p, m.back));
                    player.level().playSound(null, m.pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.25F, 1.2F);
                    return;
                }
            }
        });
    }
}
