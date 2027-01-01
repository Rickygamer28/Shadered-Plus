package com.example.skyblocks;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Where a photo not taken by hand comes from (a tripod, a photo booth): its picture's printed for whoever it went off for. */
public interface PhotoSource {
    /** Whether it's just gone off for this player (and their picture's not in yet). */
    boolean firedFor(ServerPlayer p);

    /** Their picture's in: no second print from the same go. */
    void printed();

    /** The print, kept by it (a time-lapse's, in its album): true if so - else it's the player's. */
    default boolean keep(ItemStack photo) {
        return false;
    }
}
