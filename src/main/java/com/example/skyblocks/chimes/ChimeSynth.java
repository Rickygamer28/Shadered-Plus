package com.example.skyblocks.chimes;

/**
 * The wind chimes' sound, made as it plays (no recordings): each note a tuned metal tube struck - its own pitch strong,
 * its octave, a little of the bright, quickly fading overtones a tube rings with, a soft strike and a slow shimmer (two
 * tones a hair apart) - all in a little room's echo. A song is moved as a whole into the tubes' range (its tune keeps its
 * shape), and a busy one thinned (a few tubes at once at most, the tune kept). Plain Java: mono samples, no game.
 */
public final class ChimeSynth {
    public static final int RATE = 48000;
    /** A tube's overtones (times its pitch), how loud each starts, and how much faster each fades than its pitch. */
    private static final double[] RATIO = {1.0, 2.0, 2.756, 4.07, 5.404};
    private static final double[] LOUD = {1.0, 0.3, 0.07, 0.08, 0.03};
    private static final double[] FADE = {1.0, 1.5, 3.0, 3.4, 4.5};
    // bamboo: a hollow wooden tube - few, inharmonic overtones, its ring dying in a moment (a clonk)
    private static final double[] BAMBOO_RATIO = {1.0, 2.76, 5.4};
    private static final double[] BAMBOO_LOUD = {1.0, 0.22, 0.06};
    private static final double[] BAMBOO_FADE = {1.0, 2.2, 4.0};
    // glass: bright, glassy overtones ringing long and high
    private static final double[] GLASS_RATIO = {1.0, 2.32, 4.25, 6.63, 9.38};
    private static final double[] GLASS_LOUD = {1.0, 0.45, 0.22, 0.12, 0.06};
    private static final double[] GLASS_FADE = {1.0, 1.2, 1.6, 2.2, 3.0};
    /** What its tubes are (WindChimesBlockEntity): 0 metal, 1 bamboo, 2 glass. */
    public int material;
    private static final int MAX_VOICES = 32;
    public static final int LOW = 60, HIGH = 96;
    /** At most this many tubes struck in this long (samples): the tune (the highest) always. */
    private static final int BUSY = 3, BUSY_WINDOW = RATE * 9 / 100;

    private static final class Voice {
        final int parts;
        final double[] c, s, cw, sw, amp, fade, start;
        final int pitch;
        int age;

        Voice(int pitch, double vel, double seed, int material) {
            this.pitch = pitch;
            double f = 440.0 * Math.pow(2, (pitch - 69) / 12.0);
            double tau = Math.max(0.7, Math.min(4.0, 2.6 * Math.sqrt(523.25 / f)));
            double[] RATIO = ChimeSynth.RATIO, LOUD = ChimeSynth.LOUD, FADE = ChimeSynth.FADE;
            if (material == 1) {
                RATIO = BAMBOO_RATIO;
                LOUD = BAMBOO_LOUD;
                FADE = BAMBOO_FADE;
                tau = Math.max(0.12, Math.min(0.45, 0.32 * Math.sqrt(523.25 / f)));
            } else if (material == 2) {
                RATIO = GLASS_RATIO;
                LOUD = GLASS_LOUD;
                FADE = GLASS_FADE;
                tau = Math.max(0.6, Math.min(2.6, 1.7 * Math.sqrt(523.25 / f)));
            }
            int n = 0;
            double[][] tmp = new double[RATIO.length + 1][];
            for (int k = 0; k < RATIO.length; k++) {
                double fk = f * RATIO[k];
                if (fk > 14000) continue;
                for (int twin = 0; twin < (k == 0 ? 2 : 1); twin++) {
                    double ff = fk + (k == 0 ? (twin == 0 ? -0.18 : 0.18) * (0.6 + seed) : 0);
                    tmp[n++] = new double[] {ff, LOUD[k] * vel * (k == 0 ? 0.5 : 1.0), Math.exp(-1.0 / (RATE * tau / FADE[k]))};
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
                double ph = seed * 6.283 * (i + 1);
                c[i] = Math.cos(ph);
                s[i] = Math.sin(ph);
                cw[i] = Math.cos(w);
                sw[i] = Math.sin(w);
                amp[i] = tmp[i][1];
                start[i] = tmp[i][1];
                fade[i] = tmp[i][2];
            }
        }

        boolean done() {
            for (int i = 0; i < parts; i++) if (amp[i] > 1e-4) return false;
            return true;
        }
    }

    private final Voice[] voices = new Voice[MAX_VOICES];
    private int count;
    private long seed = 1234567L;
    private long clock;
    private final long[] recentAt = new long[BUSY];
    private final int[] recentPitch = new int[BUSY];
    private int recent;
    /** The whole song moved by this many semitones (a multiple of 12) to sit in the tubes' range. */
    private int shift;
    // the room: four combs and two all-passes (a small hall's echo)
    private final float[][] comb = {new float[1557], new float[1617], new float[1491], new float[1422]};
    private final int[] combAt = new int[4];
    private final float[] combLow = new float[4];
    private final float[][] pass = {new float[556], new float[441]};
    private final int[] passAt = new int[2];

    /** How far to move a whole song (in octaves) so its notes sit round the middle of the tubes. */
    public void fit(ChimeSong song) {
        shift = 0;
        if (song == null || song.size() == 0) return;
        int[] p = new int[song.size()];
        for (int i = 0; i < p.length; i++) p[i] = song.pitch[i];
        java.util.Arrays.sort(p);
        // (its upper notes - the tune - towards the tubes' upper middle)
        int high = p[Math.min(p.length - 1, (int) (p.length * 0.8))];
        shift = Math.round((84 - high) / 12.0F) * 12;
    }

    /** The note it'd ring at: moved with its song, then folded into the tubes' range. */
    public int fold(int pitch) {
        return foldRaw(pitch + shift);
    }

    public static int foldRaw(int pitch) {
        while (pitch < LOW) pitch += 12;
        while (pitch > HIGH) pitch -= 12;
        return pitch;
    }

    /** Strikes a tube: this note, this hard (1 .. 127) - false if it's left out (too many at once). */
    public boolean strike(int pitch, int velocity) {
        int p = fold(pitch);
        // (busy: only if it's higher than those just struck - the tune)
        int n = 0, maxRecent = -1;
        for (int i = 0; i < recent; i++) {
            if (clock - recentAt[i] < BUSY_WINDOW) {
                n++;
                maxRecent = Math.max(maxRecent, recentPitch[i]);
            }
        }
        if (n >= BUSY && p <= maxRecent) return false;
        int slot = 0;
        for (int i = 1; i < BUSY; i++) if (recentAt[i] < recentAt[slot]) slot = i;
        recentAt[slot] = clock;
        recentPitch[slot] = p;
        recent = BUSY;
        double vel = Math.pow(Math.max(1, Math.min(127, velocity)) / 127.0, 1.4) * 0.12;
        for (int i = 0; i < count; i++) {
            if (voices[i].pitch == p) {
                Voice v = voices[i];
                for (int k = 0; k < v.parts; k++) v.amp[k] = Math.min(v.amp[k] + v.start[k] * 0.6, v.start[k] * 1.3);
                v.age = 0;
                return true;
            }
        }
        if (count == MAX_VOICES) {
            int q = 0;
            for (int i = 1; i < count; i++) if (voices[i].amp[0] < voices[q].amp[0]) q = i;
            voices[q] = voices[--count];
        }
        voices[count++] = new Voice(p, vel, rand(), material);
        return true;
    }

    private double rand() {
        seed = seed * 6364136223846793005L + 1442695040888963407L;
        return ((seed >>> 11) & 0xFFFFF) / (double) 0x100000;
    }

    /** The next n samples (added into out). */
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
                // (a soft strike: 3 ms in)
                if (v.age < 144) {
                    sum *= 0.5 - 0.5 * Math.cos(Math.PI * v.age / 144.0);
                }
                v.age++;
                out[from + i] += (float) sum;
            }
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
        for (int i = from; i < from + n; i++) {
            float dry = out[i];
            // the room's echo
            float wet = 0;
            for (int k = 0; k < 4; k++) {
                float[] b = comb[k];
                float y = b[combAt[k]];
                combLow[k] = y * 0.7F + combLow[k] * 0.3F;
                b[combAt[k]] = dry + combLow[k] * 0.78F;
                if (++combAt[k] == b.length) combAt[k] = 0;
                wet += y;
            }
            wet *= 0.25F;
            for (int k = 0; k < 2; k++) {
                float[] b = pass[k];
                float y = b[passAt[k]];
                b[passAt[k]] = wet + y * 0.5F;
                if (++passAt[k] == b.length) passAt[k] = 0;
                wet = y - wet * 0.5F;
            }
            double x = dry * 0.82 + wet * 0.32;
            out[i] = (float) (x / (1.0 + Math.abs(x)));
        }
        clock += n;
    }

    public void silence() {
        count = 0;
    }
}
