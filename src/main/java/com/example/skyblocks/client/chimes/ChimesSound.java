package com.example.skyblocks.client.chimes;

import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.WindChimesBlock;
import com.example.skyblocks.WindChimesBlockEntity;
import com.example.skyblocks.chimes.ChimeSong;
import com.example.skyblocks.chimes.ChimeSynth;
import java.nio.ShortBuffer;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.lwjgl.openal.AL10;
import org.lwjgl.system.MemoryUtil;

/**
 * The wind chimes' sound: each set near you made as it plays (ChimeSynth) and streamed into a sound of its own at the
 * chimes, a quarter of a second ahead - its song, in step with everyone (from the game tick it started), or, with none
 * playing, the wind (harder in rain, wilder in storms). Each tube struck also swings, as it's heard.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, value = Dist.CLIENT)
public final class ChimesSound {
    private static final Set<WindChimesBlockEntity> LOADED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private static final Map<BlockPos, Player> PLAYERS = new HashMap<>();
    private static final double FAR = 40.0;
    private static final int CHUNK = 2048, AHEAD = 6, AL_DISTANCE_MODEL = 0xD000, AL_LINEAR_DISTANCE = 0xD003;

    /** No sound to be had (no device, or the game's sound restarting): tried again after this (ms). */
    private static long noSoundUntil;

    private ChimesSound() {}

    public static void loaded(WindChimesBlockEntity be) {
        LOADED.add(be);
    }

    public static void unloaded(WindChimesBlockEntity be) {
        LOADED.remove(be);
    }

    /** The tube a note rings on (0: the longest, lowest .. TUBES - 1). */
    public static int tube(int folded) {
        int p = folded;
        return Math.max(0, Math.min(WindChimesBlock.TUBES - 1, Math.round((p - ChimeSynth.LOW) / (float) (ChimeSynth.HIGH - ChimeSynth.LOW) * (WindChimesBlock.TUBES - 1))));
    }

    private static final class Player {
        final WindChimesBlockEntity be;
        final ChimeSynth synth = new ChimeSynth();
        final ArrayDeque<Integer> free = new ArrayDeque<>();
        final ArrayDeque<long[]> hits = new ArrayDeque<>(); // (when to show it, ns; tube; how hard)
        int source = -1;
        int[] buffers;
        int queued;
        /** The song time (ms) of the next sample made, and the song it's of. */
        double madeMs;
        int songRevision = -1;
        boolean song;
        final float[] mix = new float[CHUNK];
        ShortBuffer pcm;
        final RandomSource random = RandomSource.create();
        double windAt;
        /** (Hit - punched, or an arrow: its tubes still to ring, one a chunk, low to high; how hard.) */
        int sweep, sweepVelocity;

        Player(WindChimesBlockEntity be) {
            this.be = be;
        }

        boolean ready() {
            if (source != -1 && AL10.alIsSource(source)) return true;
            AL10.alGetError();
            int s = AL10.alGenSources();
            if (AL10.alGetError() != AL10.AL_NO_ERROR || s == 0) return false;
            AL10.alSourcei(s, AL_DISTANCE_MODEL, AL_LINEAR_DISTANCE);
            AL10.alSourcef(s, AL10.AL_ROLLOFF_FACTOR, 1.0F);
            AL10.alSourcef(s, AL10.AL_REFERENCE_DISTANCE, 0.0F);
            AL10.alSourcef(s, AL10.AL_MAX_DISTANCE, (float) FAR - 4);
            AL10.alGetError();
            source = s;
            buffers = new int[AHEAD + 2];
            free.clear();
            for (int i = 0; i < buffers.length; i++) {
                buffers[i] = AL10.alGenBuffers();
                free.add(buffers[i]);
            }
            queued = 0;
            if (pcm == null) pcm = MemoryUtil.memAllocShort(CHUNK);
            return true;
        }

        void release() {
            if (source != -1 && AL10.alIsSource(source)) {
                AL10.alSourceStop(source);
                AL10.alDeleteSources(source);
                for (int b : buffers) AL10.alDeleteBuffers(b);
            }
            source = -1;
            if (pcm != null) {
                MemoryUtil.memFree(pcm);
                pcm = null;
            }
        }

        void frame(Minecraft mc, float pt) {
            if (!ready()) return;
            if (mc.isPaused()) {
                // (the game paused: so are they - its time stands still, and on from there after)
                if (AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING) AL10.alSourcePause(source);
                return;
            }
            int done = AL10.alGetSourcei(source, AL10.AL_BUFFERS_PROCESSED);
            for (int i = 0; i < done; i++) {
                free.add(AL10.alSourceUnqueueBuffers(source));
                queued--;
            }
            synth.material = be.material(); // (its tubes: how they sound)
            BlockPos pos = be.getBlockPos();
            Vec3 c = pos.getCenter();
            AL10.alSource3f(source, AL10.AL_POSITION, (float) c.x, (float) c.y, (float) c.z);
            ChimeSong s = be.playing() ? be.song() : null;
            double now = (mc.level.getGameTime() - be.start() + pt) * 50.0;
            boolean playSong = s != null && s.size() > 0 && (be.loop() || now < s.length());
            float gain = mc.options.getSoundSourceVolume(SoundSource.MASTER) * mc.options.getSoundSourceVolume(playSong ? SoundSource.RECORDS : SoundSource.BLOCKS);
            AL10.alSourcef(source, AL10.AL_GAIN, gain);
            double queuedMs = queued * CHUNK * 1000.0 / ChimeSynth.RATE;
            if (playSong) {
                double want = now + queuedMs;
                if (!song || songRevision != be.revision() || Math.abs(madeMs - want) > 300) {
                    // (started, changed, or drifted: on from where everyone is)
                    if (!song || songRevision != be.revision()) synth.fit(s);
                    song = true;
                    songRevision = be.revision();
                    madeMs = Math.max(0, want);
                }
            } else {
                if (song) synth.fit(null);
                song = false;
            }
            long nowNs = System.nanoTime();
            while (queued < AHEAD && !free.isEmpty()) {
                java.util.Arrays.fill(mix, 0);
                double aheadMs = queued * CHUNK * 1000.0 / ChimeSynth.RATE;
                int at = 0;
                if (sweep > 0) { // (hit: the next tube of the sweep, at this stretch's start)
                    strike(SWEEP[WindChimesBlock.TUBES - sweep], sweepVelocity, nowNs, aheadMs);
                    sweep--;
                }
                if (song) {
                    int len = Math.max(1, s.length());
                    double chunkMs = CHUNK * 1000.0 / ChimeSynth.RATE, t0 = madeMs, t1 = t0 + chunkMs;
                    // (its notes in this stretch of time - round again from its start, if it repeats)
                    double k = be.loop() ? Math.floor(t0 / len) * len : 0;
                    for (int round = 0; round < 2; round++) {
                        double from = t0 - k, to = t1 - k;
                        if (from >= len && !be.loop()) break;
                        for (int i = s.indexAt((int) Math.ceil(Math.max(0, from))); i < s.size() && s.time[i] < to; i++) {
                            if (s.time[i] < from) continue;
                            int sample = Math.max(at, Math.min(CHUNK - 1, (int) Math.round((k + s.time[i] - t0) * ChimeSynth.RATE / 1000.0)));
                            if (sample > at) {
                                synth.render(mix, at, sample - at);
                                at = sample;
                            }
                            strike(s.pitch[i], s.velocity[i], nowNs, aheadMs + sample * 1000.0 / ChimeSynth.RATE);
                        }
                        if (!be.loop() || to <= len) break;
                        k += len;
                    }
                    madeMs = t1;
                } else {
                    // the wind: now and then a tube or two - more in rain, many in a storm
                    float rain = mc.level.getRainLevel(pt), thunder = mc.level.getThunderLevel(pt);
                    double perSecond = 0.35 + 0.9 * rain + 2.2 * thunder;
                    double chunkS = CHUNK / (double) ChimeSynth.RATE;
                    if (random.nextDouble() < perSecond * chunkS) {
                        int[] scale = {0, 2, 4, 7, 9};
                        int n = 1 + (random.nextFloat() < 0.3F ? 1 : 0);
                        for (int i = 0; i < n; i++) {
                            int pitch = 72 + scale[random.nextInt(5)] + 12 * random.nextInt(2);
                            int sample = random.nextInt(CHUNK);
                            if (sample > at) {
                                synth.render(mix, at, sample - at);
                                at = sample;
                            }
                            strike(pitch, 35 + random.nextInt(40 + (int) (40 * thunder)), nowNs, aheadMs + sample * 1000.0 / ChimeSynth.RATE);
                        }
                    }
                }
                if (at < CHUNK) synth.render(mix, at, CHUNK - at);
                pcm.clear();
                for (int i = 0; i < CHUNK; i++) pcm.put(i, (short) Math.max(-32767, Math.min(32767, Math.round(mix[i] * 32767))));
                int b = free.poll();
                AL10.alBufferData(b, AL10.AL_FORMAT_MONO16, pcm, ChimeSynth.RATE);
                AL10.alSourceQueueBuffers(source, b);
                queued++;
            }
            if (AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING && queued > 0) {
                AL10.alSourcePlay(source);
            }
            // the tubes struck now (as they're heard): swung
            while (!hits.isEmpty() && hits.peek()[0] <= nowNs) {
                long[] h = hits.poll();
                int i = (int) h[1];
                be.swingV[i] += (be.swingV[i] >= 0 ? 1 : -1) * (0.6F + h[2] / 127.0F * 2.2F);
                be.glow[i] = Math.min(1.0F, be.glow[i] + 0.4F + h[2] / 127.0F * 0.6F);
            }
        }

        void strike(int pitch, int velocity, long nowNs, double inMs) {
            if (synth.strike(pitch, velocity) && hits.size() < 256) {
                hits.add(new long[] {nowNs + (long) (inMs * 1_000_000L), tube(synth.fold(pitch)), velocity});
            }
        }
    }

    /** A note for each tube, longest to shortest (a pentatonic run: it rings sweetly, whatever order). */
    private static final int[] SWEEP = {60, 64, 69, 74, 79, 84, 88, 96};

    /**
     * Wind chimes hit (WindChimesBlock: punched, or an arrow through them): every tube rung in a quick sweep, swinging
     * hard - as heard, or (no sound to be had) at once.
     */
    public static void sweep(WindChimesBlockEntity be, int velocity) {
        Player p = PLAYERS.get(be.getBlockPos());
        if (p != null && p.be == be && p.source >= 0 && System.currentTimeMillis() >= noSoundUntil) {
            p.sweep = WindChimesBlock.TUBES;
            p.sweepVelocity = velocity;
            return;
        }
        for (int i = 0; i < WindChimesBlock.TUBES; i++) {
            be.swingV[i] += (be.swingV[i] >= 0 ? 1 : -1) * (0.6F + velocity / 127.0F * 2.2F);
            be.glow[i] = Math.min(1.0F, be.glow[i] + 0.4F + velocity / 127.0F * 0.6F);
        }
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            for (Player p : PLAYERS.values()) p.release();
            PLAYERS.clear();
            return;
        }
        Vec3 me = mc.gameRenderer.getMainCamera().getPosition();
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (WindChimesBlockEntity be : LOADED) {
            if (be.isRemoved() || be.getLevel() != mc.level || be.getBlockPos().getCenter().distanceToSqr(me) > FAR * FAR) continue;
            PLAYERS.computeIfAbsent(be.getBlockPos(), k -> new Player(be));
        }
        if (System.currentTimeMillis() < noSoundUntil) {
            return;
        }
        for (Iterator<Map.Entry<BlockPos, Player>> it = PLAYERS.entrySet().iterator(); it.hasNext(); ) {
            Player p = it.next().getValue();
            if (p.be.isRemoved() || p.be.getLevel() != mc.level || !LOADED.contains(p.be) || p.be.getBlockPos().getCenter().distanceToSqr(me) > (FAR + 4) * (FAR + 4)) {
                p.release();
                it.remove();
                continue;
            }
            try {
                p.frame(mc, pt);
            } catch (Throwable e) {
                if (noSoundUntil == 0) {
                    SkyBlocksMod.LOGGER.warn("Shadered+ wind chimes: no sound for now ({})", e.toString());
                }
                noSoundUntil = System.currentTimeMillis() + 5000;
                try {
                    p.release();
                } catch (Throwable ignored) {
                }
                it.remove();
                return;
            }
        }
    }
}
