package com.example.skyblocks.compat;

import net.minecraft.resources.ResourceLocation;

/** 1.21's CustomPacketPayload, for the code ported from 1.21.1: sent through {@link Net}'s channel. */
public interface CustomPacketPayload {
    Type<? extends CustomPacketPayload> type();

    record Type<T extends CustomPacketPayload>(ResourceLocation id) {
    }
}
