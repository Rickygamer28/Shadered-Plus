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

/** A tuft of a cat's fur, brushed off: puffed up a little, then drifting slowly down, turning, in its coat's colour. */
public class FurParticle extends TextureSheetParticle {
    /** Each coat's fur (OiiaCatCoat's order); a tuxedo's now and then white. */
    private static final int[] FUR = {0x8A7258, 0xC0702E, 0x8A929C, 0x2E2E33, 0xF0ECE6, 0xE0C49C, 0x6E4A34, 0xEEE4D4, 0x2E2E33};
    private final float spin;

    protected FurParticle(ClientLevel level, double x, double y, double z, int coat, SpriteSet sprites) {
        super(level, x, y, z);
        xd = (random.nextDouble() - 0.5) * 0.04;
        yd = 0.03 + random.nextDouble() * 0.03;
        zd = (random.nextDouble() - 0.5) * 0.04;
        gravity = 0.05F;
        friction = 0.94F;
        lifetime = 40 + random.nextInt(30);
        quadSize = 0.07F + random.nextFloat() * 0.05F;
        int c = FUR[Math.max(0, Math.min(FUR.length - 1, coat))];
        if (coat == 8 && random.nextInt(3) == 0) c = 0xF2F0EC;
        float v = 0.9F + random.nextFloat() * 0.2F;
        setColor(Math.min(1, (c >> 16 & 255) / 255.0F * v), Math.min(1, (c >> 8 & 255) / 255.0F * v), Math.min(1, (c & 255) / 255.0F * v));
        spin = (random.nextFloat() - 0.5F) * 0.15F;
        roll = oRoll = random.nextFloat() * 6.28F;
        pickSprite(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        oRoll = roll;
        roll += spin;
        xd += Math.sin(age * 0.2F + roll) * 0.002;
        if (age > lifetime - 12) alpha = (lifetime - age) / 12.0F;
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
            return new FurParticle(level, x, y, z, (int) Math.round(dx), sprites);
        }
    }
}
