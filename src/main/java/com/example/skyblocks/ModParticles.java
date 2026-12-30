package com.example.skyblocks;

import java.util.function.Supplier;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> TYPES = DeferredRegister.create(Registries.PARTICLE_TYPE, SkyBlocksMod.MOD_ID);

    /** The fog machine's fog (client/FogParticle). */
    public static final Supplier<SimpleParticleType> FOG = TYPES.register("fog", () -> new SimpleParticleType(false));

    /** A hot spring's steam (client/SteamParticle). */
    public static final Supplier<SimpleParticleType> STEAM = TYPES.register("steam", () -> new SimpleParticleType(false));

    /** A time crystal's growth sparkle (client/TimeSparkleParticle). */
    public static final Supplier<SimpleParticleType> TIME_SPARKLE = TYPES.register("time_sparkle", () -> new SimpleParticleType(false));

    /** A firefly circling a pond bridge's lantern at night (client/FireflyParticle). */
    public static final Supplier<SimpleParticleType> FIREFLY = TYPES.register("firefly", () -> new SimpleParticleType(false));

    /** A glowing blob of lava spat up by an erupting magma basin (client/LavaBlobParticle). */
    public static final Supplier<SimpleParticleType> LAVA_BLOB = TYPES.register("lava_blob", () -> new SimpleParticleType(false));

    /** A scrap of confetti in a bright colour, fluttering down (client/ConfettiParticle): a trophy's celebration. */
    public static final Supplier<SimpleParticleType> CONFETTI = TYPES.register("confetti", () -> new SimpleParticleType(false));

    /** A tuft of a cat's fur, brushed off, in its coat's colour (client/FurParticle; its speed x: the coat). */
    public static final Supplier<SimpleParticleType> FUR = TYPES.register("fur", () -> new SimpleParticleType(false));

    private ModParticles() {}
}
