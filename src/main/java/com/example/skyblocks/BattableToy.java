package com.example.skyblocks;

/** A toy a cat plays with on the ground (OiiaCatEntity's yarn goal): the yarn ball, a rubber duck, a beach ball. */
public interface BattableToy {
    /** A cat's paw: off it goes. */
    void bat(double x, double y, double z);

    /** Has it come to a stop? */
    boolean still();

    /** Can a cat play with it now (not out on the water)? */
    default boolean playable() {
        return !((net.minecraft.world.entity.Entity) this).isInWater();
    }
}
