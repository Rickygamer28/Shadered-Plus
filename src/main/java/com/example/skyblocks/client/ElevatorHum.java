package com.example.skyblocks.client;

import com.example.skyblocks.ElevatorBaseBlockEntity;
import com.example.skyblocks.ElevatorCabinEntity;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * An elevator cabin's soft hum as it moves (its elevator set to make sounds): coming in as it sets off, a little higher
 * the faster it goes, going with it up and down, fading away as it stops.
 */
public final class ElevatorHum {
    private static final Map<ElevatorCabinEntity, Hum> PLAYING = new WeakHashMap<>();

    private ElevatorHum() {}

    /** (Each tick a cabin's moving, on the client.) */
    public static void moving(ElevatorCabinEntity cabin) {
        Hum hum = PLAYING.get(cabin);
        if (hum != null && !hum.isStopped()) {
            return;
        }
        if (!(cabin.level().getBlockEntity(cabin.base()) instanceof ElevatorBaseBlockEntity be) || !be.sounds()) {
            return;
        }
        hum = new Hum(cabin);
        PLAYING.put(cabin, hum);
        Minecraft.getInstance().getSoundManager().play(hum);
    }

    private static final class Hum extends AbstractTickableSoundInstance {
        private final ElevatorCabinEntity cabin;
        private float level;

        Hum(ElevatorCabinEntity cabin) {
            super(SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
            this.cabin = cabin;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            this.pitch = 1.3F;
            follow();
        }

        private void follow() {
            x = cabin.getX();
            y = cabin.getY() + 1.2;
            z = cabin.getZ();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            boolean on = cabin.isAlive() && cabin.moving() && cabin.level().getBlockEntity(cabin.base()) instanceof ElevatorBaseBlockEntity be && be.sounds();
            level = on ? Math.min(1.0F, level + 0.12F) : level - 0.1F;
            if (level <= 0.0F && !on) {
                stop();
                return;
            }
            float speed = Math.abs(cabin.velocity(0.0F));
            volume = 0.45F * level;
            pitch = 1.15F + Math.min(0.45F, speed * 0.9F);
            follow();
        }
    }
}
