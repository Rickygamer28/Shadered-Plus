package com.example.skyblocks.client;

import com.example.skyblocks.ElevatorBaseBlockEntity;
import com.example.skyblocks.ElevatorCabinEntity;
import com.example.skyblocks.SkyBlocksMod;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;

/**
 * Elevator music (its elevator set to play it): a soft little tune heard in and around the cabin while it goes - still
 * playing through its short stops at floors on the way, fading out a few seconds after it's come to rest. Under the
 * game's music volume, like any other music.
 */
public final class ElevatorMusic {
    private static final Map<ElevatorCabinEntity, Tune> PLAYING = new WeakHashMap<>();
    /** How long it plays on after the cabin's stopped (ticks): through a stop at a floor on the way. */
    private static final int LINGER = 80;

    private ElevatorMusic() {}

    /** The cabin's moving (called each tick it is): its tune playing, if its elevator plays one. */
    public static void moving(ElevatorCabinEntity cabin) {
        Tune tune = PLAYING.get(cabin);
        if (tune != null && !tune.isStopped()) {
            tune.still = 0;
            return;
        }
        if (!(cabin.level().getBlockEntity(cabin.base()) instanceof ElevatorBaseBlockEntity be) || !be.music()) return;
        var me = Minecraft.getInstance().player;
        if (me == null || me.distanceToSqr(cabin) > 24 * 24) return;
        tune = new Tune(cabin);
        PLAYING.put(cabin, tune);
        Minecraft.getInstance().getSoundManager().play(tune);
    }

    private static final net.minecraft.sounds.SoundEvent TUNE = net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "elevator.music"));

    private static final class Tune extends AbstractTickableSoundInstance {
        private final ElevatorCabinEntity cabin;
        private float level;
        int still;

        Tune(ElevatorCabinEntity cabin) {
            super(TUNE, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.cabin = cabin;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            this.attenuation = Attenuation.LINEAR;
            follow();
        }

        private void follow() {
            x = cabin.getX();
            y = cabin.getY() + 1.4;
            z = cabin.getZ();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            if (!cabin.moving()) still++;
            boolean on = cabin.isAlive() && still < LINGER && cabin.level().getBlockEntity(cabin.base()) instanceof ElevatorBaseBlockEntity be && be.music();
            level = on ? Math.min(1.0F, level + 0.05F) : level - 0.04F;
            if (level <= 0.0F && !on) {
                stop();
                return;
            }
            volume = 0.5F * level;
            follow();
        }
    }
}
