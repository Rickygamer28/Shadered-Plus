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
 * A scrap of confetti (a trophy's celebration): thrown up in a bright colour, tumbling and fluttering down slowly,
 * swaying side to side as paper does, then lying a moment where it lands.
 */
public class ConfettiParticle extends TextureSheetParticle {
    private static final int[] COLOURS = {0xFF4A5A, 0xFFC93C, 0x4ADE80, 0x3CA0FF, 0xC86BFF, 0xFF8A3C, 0xFFFFFF};
    private final float spin, sway, phase;

    protected ConfettiParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites) {
        super(level, x, y, z);
        xd = dx;
        yd = dy;
        zd = dz;
        gravity = 0.32F;
        friction = 0.9F;
        hasPhysics = true;
        lifetime = 60 + random.nextInt(40);
        quadSize = 0.06F + random.nextFloat() * 0.03F;
        int c = COLOURS[random.nextInt(COLOURS.length)];
        setColor((c >> 16 & 255) / 255.0F, (c >> 8 & 255) / 255.0F, (c & 255) / 255.0F);
        spin = (random.nextFloat() - 0.5F) * 0.5F;
        sway = 0.012F + random.nextFloat() * 0.01F;
        phase = random.nextFloat() * 6.28F;
        roll = oRoll = random.nextFloat() * 6.28F;
        pickSprite(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        oRoll = roll;
        if (!onGround) {
            roll += spin;
            if (yd < 0) { // (falling: fluttering side to side, slowly)
                yd = Math.max(yd, -0.06);
                xd += Math.sin(age * 0.35F + phase) * sway;
                zd += Math.cos(age * 0.3F + phase) * sway;
            }
        }
        if (age > lifetime - 10) alpha = (lifetime - age) / 10.0F;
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
            return new ConfettiParticle(level, x, y, z, dx, dy, dz, sprites);
        }
    }
}
