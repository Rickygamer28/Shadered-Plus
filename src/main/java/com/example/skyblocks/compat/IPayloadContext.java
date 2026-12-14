package com.example.skyblocks.compat;

import java.util.concurrent.CompletableFuture;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.world.entity.player.Player;

/** 1.21's payload context, for the code ported from 1.21.1. */
public interface IPayloadContext {
    /** The sender (on the server), or the client's own player (on the client). */
    Player player();

    CompletableFuture<Void> enqueueWork(Runnable work);

    PacketFlow flow();
}
