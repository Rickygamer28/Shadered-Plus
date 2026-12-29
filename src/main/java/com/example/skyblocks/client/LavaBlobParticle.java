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
 * A glowing blob of lava spat up by an erupting magma basin (MagmaBasinBlock): thrown up, arcing over and falling back,
 * glowing yellow-hot and cooling to deep red as it goes, gone with a puff of smoke where it lands.
 */
public class LavaBlobParticle extends TextureSheetParticle {
    private final float size0;

    protected LavaBlobParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites) {
        super(level, x, y, z);
        xd = dx;
        yd = dy;
        zd = dz;
        gravity = 1.0F;
        friction = 0.985F;
        hasPhysics = true;
        lifetime = 30 + random.nextInt(20);
        size0 = 0.16F + random.nextFloat() * 0.12F;
        quadSize = size0;
        setColor(1.0F, 0.9F, 0.45F);
        pickSprite(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        float k = Math.min(1.0F, age / (float) lifetime);
        setColor(1.0F, 0.9F - 0.6F * k, 0.45F - 0.4F * k); // (yellow-hot to deep red)
        quadSize = size0 * (1.0F - 0.35F * k);
        if (onGround) { // (landed: a puff of smoke, gone)
            level.addParticle(net.minecraft.core.particles.ParticleTypes.SMOKE, x, y + 0.05, z, 0.0, 0.03, 0.0);
            remove();
        }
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
            return new LavaBlobParticle(level, x, y, z, dx, dy, dz, sprites);
        }
    }
}
