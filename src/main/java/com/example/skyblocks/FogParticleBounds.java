package com.example.skyblocks;

import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/** The area the next fog particle has to stay in (set by the fog machine just before it adds one; client only). */
public final class FogParticleBounds {
    @Nullable
    public static AABB next;
    /** The next fog particle's tint (RGB), or -1 for plain white fog. */
    public static int tint = -1;

    private FogParticleBounds() {}
}
