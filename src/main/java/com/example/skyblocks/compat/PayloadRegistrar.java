package com.example.skyblocks.compat;

import net.minecraft.network.FriendlyByteBuf;

/** 1.21's payload registrar, for the code ported from 1.21.1 (all go through {@link Net}). */
public final class PayloadRegistrar {
    private boolean network;

    PayloadRegistrar() {}

    /** "network": the handlers registered after this run on the network's thread (1.21's HandlerThread.NETWORK). */
    public PayloadRegistrar executesOn(String thread) {
        network = "network".equals(thread);
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar playToServer(CustomPacketPayload.Type<T> type, StreamCodec<? super FriendlyByteBuf, T> codec,
            IPayloadHandler<T> handler) {
        Net.add(type, codec, handler, true, false, network);
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar playToClient(CustomPacketPayload.Type<T> type, StreamCodec<? super FriendlyByteBuf, T> codec,
            IPayloadHandler<T> handler) {
        Net.add(type, codec, handler, false, true, network);
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar playBidirectional(CustomPacketPayload.Type<T> type, StreamCodec<? super FriendlyByteBuf, T> codec,
            IPayloadHandler<T> handler) {
        Net.add(type, codec, handler, true, true, network);
        return this;
    }
}
