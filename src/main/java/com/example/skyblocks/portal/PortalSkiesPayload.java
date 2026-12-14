package com.example.skyblocks.portal;

import com.example.skyblocks.SkyBlocksMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import com.example.skyblocks.compat.ByteBufCodecs;
import com.example.skyblocks.compat.StreamCodec;
import com.example.skyblocks.compat.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import com.example.skyblocks.compat.IPayloadContext;

/** Server -> client: which portals show which sky (changed blocks, or all of a dimension's on joining it). */
public record PortalSkiesPayload(CompoundTag data) implements CustomPacketPayload {
    public static final Type<PortalSkiesPayload> TYPE =
            new Type<>(new ResourceLocation(SkyBlocksMod.MOD_ID, "portal_skies"));

    public static final StreamCodec<ByteBuf, PortalSkiesPayload> STREAM_CODEC =
            ByteBufCodecs.COMPOUND_TAG.map(PortalSkiesPayload::new, PortalSkiesPayload::data);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(PortalSkiesPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.example.skyblocks.client.PortalSkyRenderer.apply(payload.data()));
    }
}
