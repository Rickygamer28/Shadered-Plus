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
 * A firefly round a pond bridge's lantern at night (PondBridgeBlock.animateTick): a tiny yellow-green light circling the
 * lantern, rising and falling a little, blinking on and off in its own time, for a few seconds.
 */
public class FireflyParticle extends TextureSheetParticle {
    private final double cx, cy, cz;
    private final float radius, speed, phase;
    private float angle;

    protected FireflyParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
        super(level, x, y, z);
        cx = x;
        cy = y;
        cz = z;
        radius = 0.28F + random.nextFloat() * 0.3F;
        speed = (0.035F + random.nextFloat() * 0.035F) * (random.nextBoolean() ? 1.0F : -1.0F); // (radians a tick, either way round)
        phase = random.nextFloat() * Mth.TWO_PI;
        angle = random.nextFloat() * Mth.TWO_PI;
        lifetime = 120 + random.nextInt(80);
        hasPhysics = false;
        gravity = 0.0F;
        xd = yd = zd = 0.0;
        setColor(0.85F, 1.0F, 0.35F);
        pickSprite(sprites);
        place();
        xo = this.x;
        yo = this.y;
        zo = this.z;
        alpha = 0.0F;
    }

    private void place() {
        double r = radius * (1.0 + 0.15 * Mth.sin(age * 0.05F + phase));
        setPos(cx + Mth.cos(angle) * r, cy + 0.16 * Mth.sin(age * 0.07F + phase), cz + Mth.sin(angle) * r * 0.85);
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        angle += speed;
        place();
        float blink = Mth.sin(age * 0.11F + phase);
        blink = blink > 0.0F ? blink * blink : 0.0F;
        float fade = Math.min(1.0F, Math.min(age, lifetime - age) / 20.0F);
        alpha = fade * (0.2F + 0.8F * blink);
        quadSize = 0.035F + 0.03F * blink;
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
            return new FireflyParticle(level, x, y, z, sprites);
        }
    }
}
