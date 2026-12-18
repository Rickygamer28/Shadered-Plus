package com.example.skyblocks.chimes;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;

/**
 * Any song's sound turned into notes for the wind chimes: where notes start (its sound's sudden rises, band by band), and
 * which notes are sounding (each note's harmonics added up, so a voice or an instrument counts once, at its own pitch) -
 * its tune, and the notes of its chords that stand out. Drums (sound with no pitch) are left out. Plain Java: no game.
 */
public final class Transcriber {
    /** The sound it takes: mono, this many samples a second. */
    public static final int RATE = 16000;
    private static final int N = 2048, HOP = 256, FN = 1024, HALF = N / 2 / HOP;
    private static final int LO = 40, HI = 96; // (E2 .. C7: the notes looked for)
    private static final double HOP_MS = HOP * 1000.0 / RATE;

    private Transcriber() {}

    public static ChimeSong notes(float[] pcm, DoubleConsumer progress) {
        // (as loud as any other: a quiet recording counts the same)
        float peak = 1e-6F;
        for (float v : pcm) peak = Math.max(peak, Math.abs(v));
        if (peak < 0.85F) {
            float k = 0.9F / peak;
            pcm = pcm.clone();
            for (int i = 0; i < pcm.length; i++) pcm[i] *= k;
        }
        int frames = Math.max(0, (pcm.length - N) / HOP + 1);
        if (frames < 8) return ChimeSong.of(new ArrayList<>());
        double binHz = (double) RATE / N;
        // a note's harmonics' bins (fractional), and how much each counts
        int H = 7;
        double[][] hb = new double[HI + 1][H];
        double[] hw = new double[H];
        for (int h = 0; h < H; h++) hw[h] = Math.pow(0.8, h);
        for (int n = LO; n <= HI; n++) {
            double f0 = 440.0 * Math.pow(2, (n - 69) / 12.0);
            for (int h = 0; h < H; h++) hb[n][h] = f0 * (h + 1) / binHz;
        }
        double[] win = hann(N), fwin = hann(FN);
        double[] re = new double[N], im = new double[N];
        double[] fre = new double[FN], fim = new double[FN];
        double[][] sal = new double[frames][HI + 1];
        double[] flux = new double[frames];
        double[] loud = new double[frames];
        double[] prevF = new double[FN / 2];
        double[] mag = new double[N / 2], white = new double[N / 2], pre = new double[N / 2 + 1];
        for (int t = 0; t < frames; t++) {
            int off = t * HOP;
            for (int i = 0; i < N; i++) {
                re[i] = pcm[off + i] * win[i];
                im[i] = 0;
            }
            fft(re, im);
            double e = 0;
            for (int k = 0; k < N / 2; k++) {
                double m = Math.hypot(re[k], im[k]);
                mag[k] = Math.log1p(m * 2.0);
                e += m * m;
            }
            loud[t] = Math.sqrt(e / N);
            // whitened: each bin over the bins round it (a third of an octave either way), so a bright or dull sound counts alike
            pre[0] = 0;
            for (int k = 0; k < N / 2; k++) pre[k + 1] = pre[k] + mag[k];
            for (int k = 0; k < N / 2; k++) {
                int w = Math.max(4, (int) (k * 0.12));
                int a = Math.max(0, k - w), b = Math.min(N / 2, k + w + 1);
                double avg = (pre[b] - pre[a]) / (b - a);
                white[k] = Math.max(0, mag[k] - avg);
            }
            for (int n = LO; n <= HI; n++) {
                double s = 0;
                double fund = peak(white, hb[n][0]);
                for (int h = 0; h < H; h++) {
                    double bin = hb[n][h];
                    if (bin >= N / 2 - 2) break;
                    s += hw[h] * peak(white, bin);
                }
                // (its own pitch must be there: not only a lower note's harmonics' echo)
                sal[t][n] = s * (0.35 + 0.65 * Math.min(1.0, fund / (0.25 * s + 1e-9)));
            }
            // onsets: the rise of each band (a short window: sharp in time), added up
            int foff = off + N / 2 - FN / 2;
            for (int i = 0; i < FN; i++) {
                fre[i] = pcm[foff + i] * fwin[i];
                fim[i] = 0;
            }
            fft(fre, fim);
            double fl = 0;
            for (int k = 1; k < FN / 2; k++) {
                double m = Math.log1p(Math.hypot(fre[k], fim[k]) * 4.0);
                fl += Math.max(0, m - prevF[k]);
                prevF[k] = m;
            }
            flux[t] = fl;
            if (progress != null && (t & 63) == 0) progress.accept(0.9 * t / frames);
        }
        // onsets picked: peaks over a running median
        List<Integer> onsets = new ArrayList<>();
        double[] med = runningMedian(flux, 12);
        double fluxScale = percentile(flux, 0.95) + 1e-9;
        for (int t = 2; t < frames - 2; t++) {
            double v = flux[t];
            if (v > flux[t - 1] && v >= flux[t + 1] && v > med[t] * 1.35 + 0.06 * fluxScale
                    && (onsets.isEmpty() || (t - onsets.get(onsets.size() - 1)) * HOP_MS > 70)) {
                onsets.add(t);
            }
        }
        // what's sounding in each frame: the strongest note, and others standing out with it
        double salScale = 0;
        double[] frameMax = new double[frames];
        for (int t = 0; t < frames; t++) {
            double m = 0;
            for (int n = LO; n <= HI; n++) m = Math.max(m, sal[t][n]);
            frameMax[t] = m;
        }
        salScale = percentile(frameMax, 0.9) + 1e-9;
        double loudScale = percentile(loud, 0.9) + 1e-9;
        List<int[]> out = new ArrayList<>();
        int lastMelody = -1, stable = 0, cand = -1, candSince = -1;
        java.util.Set<Integer> onsetSet = new java.util.HashSet<>(onsets);
        int nextOnset = 0;
        for (int t = 0; t < frames; t++) {
            // (the long window's middle is N/2 after the frame's start: a note heard at its onset lands a little later here)
            boolean onset = onsetSet.contains(t);
            if (onset) {
                int[] picked = pick(sal, Math.min(frames - 1, t + HALF), Math.min(frames - 1, t + HALF + 5), frameMax, salScale);
                if (picked.length > 0) {
                    double strength = Math.min(1.0, flux[t] / fluxScale) * 0.6 + Math.min(1.0, loud[Math.min(frames - 1, t + 2)] / loudScale) * 0.4;
                    int vel = (int) (45 + 82 * Math.min(1.0, strength));
                    int ms = (int) Math.round((t * HOP + N / 2.0) * 1000.0 / RATE);
                    for (int i = 0; i < picked.length; i++) {
                        out.add(new int[] {ms, picked[i], i == 0 ? vel : Math.max(25, (int) (vel * 0.55))});
                    }
                    lastMelody = picked[0];
                    cand = -1;
                }
                continue;
            }
            // a new note with no attack (sung, slurred): the tune moving to a new pitch, and staying there
            int m = argmax(sal[t]);
            if (frameMax[t] < 0.3 * salScale) {
                cand = -1;
                continue;
            }
            if (m != lastMelody && Math.abs(m - lastMelody) != 12) {
                if (m != cand) {
                    cand = m;
                    candSince = t;
                } else if (t - candSince >= 6) {
                    int ms = (int) Math.round((candSince * HOP + N / 2.0) * 1000.0 / RATE);
                    if (out.isEmpty() || ms - out.get(out.size() - 1)[0] > 90) {
                        out.add(new int[] {ms, m, (int) (40 + 50 * Math.min(1.0, loud[t] / loudScale))});
                    }
                    lastMelody = m;
                    cand = -1;
                }
            } else {
                cand = -1;
            }
        }
        if (progress != null) progress.accept(1.0);
        return ChimeSong.of(out);
    }

    /** The notes sounding just after an onset (frames a .. b): the strongest, then up to two more standing out - none if it's a drum (no pitch stands out). */
    private static int[] pick(double[][] sal, int a, int b, double[] frameMax, double scale) {
        int len = sal[0].length;
        double[] sum = new double[len];
        double top = 0;
        for (int t = a; t <= b; t++) {
            for (int n = LO; n <= HI; n++) sum[n] += sal[t][n];
            top = Math.max(top, frameMax[t]);
        }
        if (top < 0.28 * scale) return new int[0];
        // (only notes that came in here - rose at this onset: not ones already ringing, struck again by every drum hit)
        double[] before = new double[len];
        int b1 = Math.max(0, a - 2 * HALF), b0 = Math.max(0, b1 - 5); // (windows wholly before the onset: a is the first wholly after it)
        for (int t = b0; t <= b1; t++) for (int n = LO; n <= HI; n++) before[n] += sal[t][n];
        double ratio = (double) (b - a + 1) / Math.max(1, b1 - b0 + 1);
        boolean[] rose = new boolean[len];
        for (int n = LO; n <= HI; n++) {
            rose[n] = sum[n] - before[n] * ratio > 0.3 * sum[n];
        }
        int m = -1;
        for (int n = LO; n <= HI; n++) if (rose[n] && (m < 0 || sum[n] > sum[m])) m = n;
        if (m < 0) return new int[0];
        double mean = 0;
        for (int n = LO; n <= HI; n++) mean += sum[n];
        mean /= (HI - LO + 1);
        if (sum[m] < 2.4 * mean) return new int[0]; // (nothing stands out: a drum, a noise)
        List<Integer> chosen = new ArrayList<>();
        chosen.add(m);
        for (int k = 0; k < 1; k++) {
            int best = -1;
            for (int n = LO + 1; n < HI; n++) {
                if (!rose[n] || sum[n] < sum[n - 1] || sum[n] < sum[n + 1]) continue; // (a peak, come in here)
                boolean near = false;
                for (int c : chosen) {
                    int d = Math.abs(n - c);
                    if (d <= 2 || d == 12 || d == 19 || d == 24 || d == 28 || d == 31) near = true; // (too close, or a harmonic of one)
                }
                if (near) continue;
                if (best < 0 || sum[n] > sum[best]) best = n;
            }
            if (best < 0 || sum[best] < 0.62 * sum[m]) break;
            chosen.add(best);
        }
        int[] r = new int[chosen.size()];
        for (int i = 0; i < r.length; i++) r[i] = chosen.get(i);
        return r;
    }

    private static int argmax(double[] a) {
        int m = LO;
        for (int n = LO; n <= HI; n++) if (a[n] > a[m]) m = n;
        return m;
    }

    /** The biggest of the bins round a fractional bin. */
    private static double peak(double[] w, double bin) {
        int k = (int) Math.round(bin);
        double v = 0;
        for (int d = -1; d <= 1; d++) {
            int j = k + d;
            if (j > 0 && j < w.length) v = Math.max(v, w[j]);
        }
        return v;
    }

    private static double[] hann(int n) {
        double[] w = new double[n];
        for (int i = 0; i < n; i++) w[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (n - 1));
        return w;
    }

    private static double percentile(double[] a, double p) {
        double[] c = a.clone();
        java.util.Arrays.sort(c);
        return c.length == 0 ? 0 : c[Math.min(c.length - 1, (int) (p * c.length))];
    }

    private static double[] runningMedian(double[] a, int half) {
        double[] out = new double[a.length];
        double[] buf = new double[2 * half + 1];
        for (int i = 0; i < a.length; i++) {
            int n = 0;
            for (int j = i - half; j <= i + half; j++) if (j >= 0 && j < a.length) buf[n++] = a[j];
            double[] c = java.util.Arrays.copyOf(buf, n);
            java.util.Arrays.sort(c);
            out[i] = c[n / 2];
        }
        return out;
    }

    /** In-place radix-2 FFT. */
    static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                double t = re[i]; re[i] = re[j]; re[j] = t;
                t = im[i]; im[i] = im[j]; im[j] = t;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = -2 * Math.PI / len, wr = Math.cos(ang), wi = Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                double cr = 1, ci = 0;
                for (int k = 0; k < len / 2; k++) {
                    int a = i + k, b = a + len / 2;
                    double xr = re[b] * cr - im[b] * ci, xi = re[b] * ci + im[b] * cr;
                    re[b] = re[a] - xr; im[b] = im[a] - xi;
                    re[a] += xr; im[a] += xi;
                    double t = cr * wr - ci * wi;
                    ci = cr * wi + ci * wr;
                    cr = t;
                }
            }
        }
    }
}
