package com.example.skyblocks.client;

import com.example.skyblocks.PowerCoreBlockEntity;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * A power core's hum (when it's set to): low and quiet nearly empty, rising and growing louder as it fills - a big
 * chamber's deeper and louder - fading in as you come near, out as you go or it's switched off.
 */
public final class PowerCoreHum {
    private static final Map<PowerCoreBlockEntity, Hum> PLAYING = new WeakHashMap<>();
    /** How near you must be for it to start (blocks). */
    private static final double NEAR = 24.0;

    private PowerCoreHum() {}

    /** (Each tick on the client, while it's set to hum.) */
    public static void keep(PowerCoreBlockEntity be) {
        Hum hum = PLAYING.get(be);
        if (hum != null && !hum.isStopped()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.distanceToSqr(be.getBlockPos().getCenter()) > NEAR * NEAR) {
            return;
        }
        hum = new Hum(be);
        PLAYING.put(be, hum);
        mc.getSoundManager().play(hum);
    }

    private static final class Hum extends AbstractTickableSoundInstance {
        private final PowerCoreBlockEntity be;
        private float level;

        Hum(PowerCoreBlockEntity be) {
            super(SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
            this.be = be;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            this.x = be.getBlockPos().getX() + 0.5;
            this.y = be.getBlockPos().getY() + 0.5;
            this.z = be.getBlockPos().getZ() + 0.5;
            tick();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            Minecraft mc = Minecraft.getInstance();
            boolean on = !be.isRemoved() && be.hum() && be.getLevel() == mc.level && mc.player != null
                    && mc.player.distanceToSqr(x, y, z) < (NEAR + 8) * (NEAR + 8);
            level = on ? Math.min(1.0F, level + 0.05F) : level - 0.08F;
            if (!on && level <= 0.0F) {
                stop();
                return;
            }
            float full = Math.max(0.0F, Math.min(1.0F, be.shownFull < 0 ? be.fullness() : be.shownFull));
            boolean chamber = be.chamber() > 0;
            volume = Math.max(0.01F, level * (0.2F + 0.5F * full) * (chamber ? 1.3F : 1.0F));
            pitch = (chamber ? 0.45F : 0.55F) + 0.65F * full;
        }
    }
}
