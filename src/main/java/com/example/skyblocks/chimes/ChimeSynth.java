package com.example.skyblocks.chimes;

/**
 * The wind chimes' sound, made as it plays (no recordings): each note a metal tube struck - its own pitch and the
 * higher, faster-fading overtones a tube rings with, a tick of the striker, and a slow shimmer (two tones a hair apart).
 * Notes are folded into the chimes' range (C4 .. C7). Plain Java: mono samples, no game.
 */
public final class ChimeSynth {
    public static final int RATE = 48000;
    /** A tube's overtones (times its pitch), how loud each starts, and how much faster each fades than its pitch. */
    private static final double[] RATIO = {1.0, 2.0, 2.756, 5.404, 8.933};
    private static final double[] LOUD = {1.0, 0.12, 0.42, 0.2, 0.09};
    private static final double[] FADE = {1.0, 1.6, 2.2, 3.6, 5.0};
    private static final int MAX_VOICES = 40;
    public static final int LOW = 60, HIGH = 96;

    /** A struck tube: per overtone (and its shimmer twin) a turning phasor and its amplitude, fading. */
    private static final class Voice {
        final int parts;
        final double[] c, s, cw, sw, amp, fade, start;
        int tick; // (striker click samples left)
        double click;
        final int pitch;

        Voice(int pitch, double vel, double detuneSeed) {
            this.pitch = pitch;
            double f = 440.0 * Math.pow(2, (pitch - 69) / 12.0);
            double tau = Math.max(0.9, Math.min(5.5, 3.4 * Math.sqrt(523.25 / f)));
            int n = 0;
            double[][] tmp = new double[RATIO.length * 2][];
            for (int k = 0; k < RATIO.length; k++) {
                double fk = f * RATIO[k];
                if (fk > RATE * 0.45) continue;
                for (int twin = 0; twin < (k == 0 ? 2 : 1); twin++) {
                    double ff = fk + (k == 0 ? (twin == 0 ? -0.22 : 0.22) * (0.6 + detuneSeed) : 0);
                    double a = LOUD[k] * vel * (k == 0 ? 0.5 : 1.0);
                    double decay = Math.exp(-1.0 / (RATE * tau / FADE[k]));
                    tmp[n++] = new double[] {ff, a, decay};
                }
            }
            parts = n;
            c = new double[n];
            s = new double[n];
            cw = new double[n];
            sw = new double[n];
            amp = new double[n];
            fade = new double[n];
            start = new double[n];
            for (int i = 0; i < n; i++) {
                double w = 2 * Math.PI * tmp[i][0] / RATE;
                double ph = detuneSeed * 6.283 * (i + 1);
                c[i] = Math.cos(ph);
                s[i] = Math.sin(ph);
                cw[i] = Math.cos(w);
                sw[i] = Math.sin(w);
                amp[i] = tmp[i][1];
                start[i] = tmp[i][1];
                fade[i] = tmp[i][2];
            }
            tick = RATE / 400; // (2.5 ms)
            click = 0.05 * vel;
        }

        boolean done() {
            for (int i = 0; i < parts; i++) if (amp[i] > 2e-4) return false;
            return true;
        }
    }

    private final Voice[] voices = new Voice[MAX_VOICES];
    private int count;
    private long seed = 1234567L;
    private double lowPassed;

    /** The note it'd ring at (folded into the tubes' range). */
    public static int fold(int pitch) {
        while (pitch < LOW) pitch += 12;
        while (pitch > HIGH) pitch -= 12;
        return pitch;
    }

    /** Strikes a tube: this note (folded), this hard (1 .. 127). */
    public void strike(int pitch, int velocity) {
        int p = fold(pitch);
        double vel = Math.pow(Math.max(1, Math.min(127, velocity)) / 127.0, 1.3) * 0.11;
        // (the same tube struck again: it rings on from there, stronger - not a second tube)
        for (int i = 0; i < count; i++) {
            if (voices[i].pitch == p) {
                Voice v = voices[i];
                for (int k = 0; k < v.parts; k++) v.amp[k] = Math.min(v.amp[k] + v.start[k] * 0.5, v.start[k] * 1.4);
                v.tick = RATE / 400;
                v.click = 0.04 * vel;
                return;
            }
        }
        if (count == MAX_VOICES) {
            // (as many ringing as it can: the quietest stops)
            int q = 0;
            for (int i = 1; i < count; i++) if (voices[i].amp[0] < voices[q].amp[0]) q = i;
            voices[q] = voices[--count];
        }
        voices[count++] = new Voice(p, vel, rand());
    }

    private double rand() {
        seed = seed * 6364136223846793005L + 1442695040888963407L;
        return ((seed >>> 11) & 0xFFFFF) / (double) 0x100000;
    }

    /** The next n samples (added into out, -1 .. 1). */
    public void render(float[] out, int from, int n) {
        for (int vi = 0; vi < count; vi++) {
            Voice v = voices[vi];
            int parts = v.parts;
            double[] c = v.c, s = v.s, cw = v.cw, sw = v.sw, amp = v.amp, fade = v.fade;
            for (int i = 0; i < n; i++) {
                double sum = 0;
                for (int k = 0; k < parts; k++) {
                    double nc = c[k] * cw[k] - s[k] * sw[k];
                    s[k] = c[k] * sw[k] + s[k] * cw[k];
                    c[k] = nc;
                    sum += s[k] * amp[k];
                    amp[k] *= fade[k];
                }
                if (v.tick > 0) {
                    v.tick--;
                    sum += (rand() - 0.5) * v.click;
                }
                out[from + i] += (float) sum;
            }
            // (kept on the circle: rounding drift)
            for (int k = 0; k < parts; k++) {
                double r = 1.0 / Math.sqrt(c[k] * c[k] + s[k] * s[k]);
                c[k] *= r;
                s[k] *= r;
            }
        }
        for (int vi = 0; vi < count; ) {
            if (voices[vi].done()) voices[vi] = voices[--count];
            else vi++;
        }
        // (a gentle limit: many ringing at once never clips)
        for (int i = from; i < from + n; i++) {
            double x = out[i];
            out[i] = (float) (x / (1.0 + Math.abs(x)));
        }
    }

    public void silence() {
        count = 0;
    }

    public int ringing() {
        return count;
    }
}
