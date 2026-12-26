package com.example.skyblocks.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/**
 * A time crystal's growth sparkle: a tiny glowing star, green to gold, rising and twinkling out over a second or so -
 * a few from each plant the crystal made grow a stage, a burst from one that's grown up (TimeCrystalPayload.Sparkles).
 */
public class TimeSparkleParticle extends TextureSheetParticle {
    private final SpriteSet sprites;
    private final float size, twinkle;

    protected TimeSparkleParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites) {
        super(level, x, y, z, dx, dy, dz);
        this.sprites = sprites;
        xd = dx;
        yd = dy;
        zd = dz;
        lifetime = 18 + random.nextInt(16);
        gravity = -0.004F; // (rising)
        friction = 0.9F;
        hasPhysics = false;
        size = 0.045F + random.nextFloat() * 0.04F;
        quadSize = size;
        twinkle = random.nextFloat() * Mth.TWO_PI;
        // green to gold
        float t = random.nextFloat();
        setColor(Mth.lerp(t, 0.55F, 1.0F), Mth.lerp(t, 1.0F, 0.85F), Mth.lerp(t, 0.45F, 0.3F));
        setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        float life = age / (float) lifetime;
        quadSize = size * (1.0F - life * 0.6F) * (0.75F + 0.25F * Mth.sin(twinkle + age * 0.9F));
        alpha = Math.min(1.0F, age / 3.0F) * (1.0F - life * life);
        setSpriteFromAge(sprites);
    }

    @Override
    protected int getLightColor(float partialTick) {
        return 0xF000F0; // (it glows)
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new TimeSparkleParticle(level, x, y, z, dx, dy, dz, sprites);
        }
    }

    /** The plants that grew (a few sparkles each) and grew up (a burst each), near enough to see. */
    public static void burst(long[] grew, long[] done) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.particles().get() == net.minecraft.client.ParticleStatus.MINIMAL) {
            return;
        }
        var rand = mc.level.random;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (long l : grew) {
            p.set(l);
            if (p.distToCenterSqr(mc.player.position()) > 48 * 48) {
                continue;
            }
            for (int i = 0; i < 3; i++) {
                mc.level.addParticle(com.example.skyblocks.ModParticles.TIME_SPARKLE.get(), p.getX() + 0.2 + rand.nextDouble() * 0.6, p.getY() + 0.1 + rand.nextDouble() * 0.5,
                        p.getZ() + 0.2 + rand.nextDouble() * 0.6, (rand.nextDouble() - 0.5) * 0.01, 0.01 + rand.nextDouble() * 0.015, (rand.nextDouble() - 0.5) * 0.01);
            }
        }
        for (long l : done) {
            p.set(l);
            if (p.distToCenterSqr(mc.player.position()) > 48 * 48) {
                continue;
            }
            for (int i = 0; i < 12; i++) {
                double a = rand.nextDouble() * Mth.TWO_PI, s = 0.03 + rand.nextDouble() * 0.04;
                mc.level.addParticle(com.example.skyblocks.ModParticles.TIME_SPARKLE.get(), p.getX() + 0.5, p.getY() + 0.4, p.getZ() + 0.5,
                        Math.cos(a) * s, 0.02 + rand.nextDouble() * 0.04, Math.sin(a) * s);
            }
        }
    }
}
