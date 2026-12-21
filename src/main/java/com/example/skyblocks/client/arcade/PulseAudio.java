package com.example.skyblocks.client.arcade;

import java.nio.ShortBuffer;
import java.util.ArrayDeque;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.system.MemoryUtil;

/**
 * Pulse Rider's music: the song's sound played from memory through one OpenAL source of its own (not placed in the
 * world - in your ears), fed a chunk at a time; and the clock the whole ride follows - how far it's played. Only used on
 * the render thread.
 */
final class PulseAudio {
    private static final int CHUNK = 4096, BUFFERS = 6;
    private int source = -1;
    private final ArrayDeque<Integer> free = new ArrayDeque<>();
    private final ArrayDeque<int[]> queued = new ArrayDeque<>(); // buffer, its first sample, its length
    private short[] pcm;
    private int rate = 48000, next;
    private long playedBase; // (the first queued buffer's first sample)
    private boolean playing, paused, broken;
    private ShortBuffer scratch;
    /** When nothing can be heard (no sound device): the clock runs on the system's time. */
    private long silentStart;
    private double silentAt;

    void start(short[] pcm, int rate, double fromSeconds) {
        stop();
        this.pcm = pcm;
        this.rate = rate;
        next = (int) Math.max(0, Math.min(pcm.length, fromSeconds * rate));
        playedBase = next;
        playing = true;
        paused = false;
        silentStart = System.nanoTime();
        silentAt = fromSeconds;
        if (!ready()) return;
        for (int i = 0; i < BUFFERS && next < pcm.length; i++) queueNext();
        AL10.alSourcePlay(source);
    }

    private boolean ready() {
        if (broken) return false;
        try {
            if (source != -1 && AL10.alIsSource(source)) return true;
            source = AL10.alGenSources();
            if (AL10.alGetError() != AL10.AL_NO_ERROR || source == 0) {
                broken = true;
                return false;
            }
            AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
            AL10.alSource3f(source, AL10.AL_POSITION, 0, 0, 0);
            AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 0);
            free.clear();
            int[] ids = new int[BUFFERS];
            AL10.alGenBuffers(ids);
            for (int id : ids) free.add(id);
            if (scratch == null) scratch = MemoryUtil.memAllocShort(CHUNK);
            return true;
        } catch (Throwable e) {
            broken = true;
            com.example.skyblocks.SkyBlocksMod.LOGGER.warn("Pulse Rider: no sound ({})", e.toString());
            return false;
        }
    }

    private void queueNext() {
        Integer buf = free.poll();
        if (buf == null || pcm == null) return;
        int len = Math.min(CHUNK, pcm.length - next);
        if (len <= 0) {
            free.add(buf);
            return;
        }
        scratch.clear();
        scratch.put(pcm, next, len);
        scratch.flip();
        AL10.alBufferData(buf, AL10.AL_FORMAT_MONO16, scratch, rate);
        AL10.alSourceQueueBuffers(source, buf);
        queued.add(new int[] {buf, next, len});
        next += len;
    }

    /** Called every frame: used chunks taken back, more fed in, the loudness set. */
    void update(float gain) {
        if (!playing || broken || source == -1) return;
        AL10.alSourcef(source, AL10.AL_GAIN, gain);
        int done = AL10.alGetSourcei(source, AL10.AL_BUFFERS_PROCESSED);
        for (int i = 0; i < done; i++) {
            int b = AL10.alSourceUnqueueBuffers(source);
            int[] q = queued.poll();
            if (q != null) playedBase = q[1] + q[2];
            free.add(b);
        }
        while (!free.isEmpty() && next < pcm.length) queueNext();
        if (!paused && AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING && !queued.isEmpty()) {
            AL10.alSourcePlay(source); // (it ran dry for a moment: going again)
        }
    }

    /** How far it's played (seconds). */
    double time() {
        if (!playing) return 0;
        if (broken || source == -1) {
            return paused ? silentAt : silentAt + (System.nanoTime() - silentStart) / 1e9;
        }
        int offset = AL10.alGetSourcei(source, AL11.AL_SAMPLE_OFFSET);
        long at = queued.isEmpty() ? next : playedBase + offset;
        return at / (double) rate;
    }

    boolean finished() {
        return playing && pcm != null && time() >= pcm.length / (double) rate - 0.02;
    }

    void pause(boolean p) {
        if (!playing || p == paused) return;
        if (broken || source == -1) {
            if (p) silentAt = time();
            else silentStart = System.nanoTime();
            paused = p;
            return;
        }
        paused = p;
        if (p) AL10.alSourcePause(source);
        else AL10.alSourcePlay(source);
    }

    void stop() {
        playing = false;
        paused = false;
        if (source != -1 && !broken) {
            try {
                AL10.alSourceStop(source);
                int n = AL10.alGetSourcei(source, AL10.AL_BUFFERS_QUEUED);
                for (int i = 0; i < n; i++) free.add(AL10.alSourceUnqueueBuffers(source));
            } catch (Throwable ignored) {
            }
        }
        queued.clear();
        pcm = null;
    }
}
