package com.example.skyblocks.client;

import com.example.skyblocks.RainGlassBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Rain glass's patter (RainGlassBlock.PATTER): a soft sound of rain on the glass while you're near - a whisper with a
 * few drops, a patter in the rain, a drumming when it's streaming - fading in as you come near and out as you go. One
 * for a whole window (none started within a few blocks of one playing), so a wall of it isn't a wall of sound.
 */
final class RainGlassPatter {
    private static final List<Patter> PLAYING = new ArrayList<>();
    /** How near you must be (blocks), and how far apart two playing are at least. */
    private static final double NEAR = 16.0, APART = 5.0;
    private static final float[] VOLUMES = {0.07F, 0.18F, 0.32F};

    private RainGlassPatter() {}

    /** (the render test: how many are playing) */
    static int playing() {
        prune();
        return PLAYING.size();
    }

    static void near(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.distanceToSqr(pos.getCenter()) > NEAR * NEAR) {
            return;
        }
        prune();
        for (Patter p : PLAYING) {
            if (Math.abs(p.at.getX() - pos.getX()) <= APART && Math.abs(p.at.getY() - pos.getY()) <= APART && Math.abs(p.at.getZ() - pos.getZ()) <= APART) {
                return; // (this window's patter is already playing)
            }
        }
        Patter p = new Patter(pos);
        PLAYING.add(p);
        mc.getSoundManager().play(p);
    }

    /** Gone: stopped, or never playing at all (no sound device, every channel taken) - so they never stand in a new one's way. */
    private static void prune() {
        var sounds = Minecraft.getInstance().getSoundManager();
        PLAYING.removeIf(p -> p.isStopped() || !sounds.isActive(p));
    }

    private static final class Patter extends AbstractTickableSoundInstance {
        final BlockPos at;
        private float level;

        Patter(BlockPos at) {
            super(SoundEvents.WEATHER_RAIN, SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
            this.at = at;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            this.pitch = 1.25F;
            this.x = at.getX() + 0.5;
            this.y = at.getY() + 0.5;
            this.z = at.getZ() + 0.5;
            tick();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            Minecraft mc = Minecraft.getInstance();
            BlockState s = mc.level == null ? null : mc.level.getBlockState(at);
            boolean on = s != null && s.getBlock() instanceof RainGlassBlock && s.getValue(RainGlassBlock.PATTER) && mc.player != null
                    && mc.player.distanceToSqr(x, y, z) < (NEAR + 4) * (NEAR + 4);
            level = on ? Math.min(1.0F, level + 0.04F) : level - 0.06F;
            if (!on && level <= 0.0F) {
                stop();
                return;
            }
            int drops = s != null && s.getBlock() instanceof RainGlassBlock ? s.getValue(RainGlassBlock.DROPS) : 1;
            volume = Math.max(0.01F, level * VOLUMES[drops]);
            pitch = 1.3F - 0.1F * drops; // (a few drops lighter, streaming fuller)
        }
    }
}
