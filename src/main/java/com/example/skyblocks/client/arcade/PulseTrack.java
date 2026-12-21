package com.example.skyblocks.client.arcade;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Pulse Rider's track, built from a song (the way Audiosurf builds its own): the song listened through - its loudness,
 * where its notes and drums hit (onsets, in four bands), its beat - then a road laid out along it: downhill and fast where
 * the music's intense, climbing slowly where it's calm, turning as it moves; and on it the blocks, one where each hit
 * comes, in a lane by what made it (bass, mids, highs), coloured by how hot the music is there.
 */
public final class PulseTrack {
    /** The road's samples a second. */
    public static final int HZ = 30;
    public static final int MONO = 0, CLASSIC = 1;
    public static final int EASY = 0, NORMAL = 1, PRO = 2;
    /** Colours: purple, blue, green, yellow, red (cool to hot); grey (to dodge); white (the prism). */
    public static final int GREY = 5, PRISM = 6;

    public static final class Block {
        public final float time;
        public final int lane, colour;
        /** 0 waiting, 1 caught, 2 missed. */
        public int state;

        Block(float time, int lane, int colour) {
            this.time = time;
            this.lane = lane;
            this.colour = colour;
        }
    }

    public final float duration;
    public final int lanes, mode, level;
    /** Per road sample: where (x, y, z), heading (yaw), slope (pitch), lean (roll), how intense the music is (0 .. 1). */
    public final float[] x, y, z, yaw, pitch, roll, heat;
    /** Per road sample: the bass's hit (0 .. 1, for the light to pulse with) and the overall loudness (0 .. 1). */
    public final float[] bass, loud;
    public final float[] beats;
    public final List<Block> blocks;
    public final int colouredCount;
    public final float bpm;

    private PulseTrack(float duration, int lanes, int mode, int level, float[][] road, float[] bass, float[] loud, float[] beats, List<Block> blocks,
                       float bpm) {
        this.duration = duration;
        this.lanes = lanes;
        this.mode = mode;
        this.level = level;
        x = road[0];
        y = road[1];
        z = road[2];
        yaw = road[3];
        pitch = road[4];
        roll = road[5];
        heat = road[6];
        this.bass = bass;
        this.loud = loud;
        this.beats = beats;
        this.blocks = blocks;
        int c = 0;
        for (Block b : blocks) if (b.colour < GREY) c++;
        colouredCount = c;
        this.bpm = bpm;
    }

    // ---------------------------------------------------------------- listening

    /** What the song is like, once listened through (the same for every mode and level: kept, so a new ride's quick). */
    public static final class Listening {
        final float frameRate, duration;
        final float[] novelty, rms, centroid;
        final float[][] bandFlux;
        final int[] onsets;
        final float[] onsetStrength;
        final int[] onsetBand;
        final float[] beats;
        final float bpm;

        Listening(float frameRate, float duration, float[] novelty, float[] rms, float[] centroid, float[][] bandFlux, int[] onsets, float[] onsetStrength,
                  int[] onsetBand, float[] beats, float bpm) {
            this.frameRate = frameRate;
            this.duration = duration;
            this.novelty = novelty;
            this.rms = rms;
            this.centroid = centroid;
            this.bandFlux = bandFlux;
            this.onsets = onsets;
            this.onsetStrength = onsetStrength;
            this.onsetBand = onsetBand;
            this.beats = beats;
            this.bpm = bpm;
        }
    }

    private static final int N = 1024, HOP = 256;
    private static final float[][] BANDS = {{30, 150}, {150, 500}, {500, 2000}, {2000, 9000}};
    private static final float[] BAND_WEIGHT = {1.35F, 0.85F, 0.8F, 0.7F};

    /** The song (16-bit mono at its rate) listened through; progress 0 .. 1 as it goes. */
    public static Listening listen(short[] pcm, int rate, java.util.function.DoubleConsumer progress) {
        // (half the rate: plenty for hearing where things hit, and twice as quick)
        int half = pcm.length / 2;
        float[] s = new float[half];
        for (int i = 0; i < half; i++) s[i] = (pcm[2 * i] + pcm[2 * i + 1]) / 65536.0F;
        float sr = rate / 2.0F;
        int frames = Math.max(1, (half - N) / HOP + 1);
        float frameRate = sr / HOP;
        float[] window = new float[N];
        for (int i = 0; i < N; i++) window[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / (N - 1)));
        int bins = N / 2;
        int[][] bandBins = new int[BANDS.length][2];
        for (int b = 0; b < BANDS.length; b++) {
            bandBins[b][0] = Math.max(1, Math.round(BANDS[b][0] / sr * N));
            bandBins[b][1] = Math.min(bins - 1, Math.round(BANDS[b][1] / sr * N));
        }
        float[] re = new float[N], im = new float[N];
        float[] prev = new float[bins], cur = new float[bins];
        float[] rms = new float[frames], centroid = new float[frames];
        float[][] flux = new float[BANDS.length][frames];
        for (int f = 0; f < frames; f++) {
            int at = f * HOP;
            double e = 0;
            for (int i = 0; i < N; i++) {
                float v = s[at + i];
                e += v * v;
                re[i] = v * window[i];
                im[i] = 0;
            }
            rms[f] = (float) Math.sqrt(e / N);
            fft(re, im);
            double cw = 0, cs = 0;
            for (int k = 0; k < bins; k++) {
                float mag = (float) Math.sqrt(re[k] * re[k] + im[k] * im[k]);
                cur[k] = (float) Math.log1p(10.0 * mag);
                cw += k * mag;
                cs += mag;
            }
            centroid[f] = cs > 1e-6 ? (float) (cw / cs * sr / N) : 0;
            // spectral flux per band, against the last frame's highest close by (a held note's wobble isn't a hit)
            for (int b = 0; b < BANDS.length; b++) {
                double sum = 0;
                for (int k = bandBins[b][0]; k <= bandBins[b][1]; k++) {
                    float p = Math.max(prev[k], Math.max(prev[Math.max(0, k - 1)], prev[Math.min(bins - 1, k + 1)]));
                    float d = cur[k] - p;
                    if (d > 0) sum += d;
                }
                flux[b][f] = (float) (sum / (bandBins[b][1] - bandBins[b][0] + 1));
            }
            float[] t = prev;
            prev = cur;
            cur = t;
            if ((f & 255) == 0) progress.accept(0.7 * f / frames);
        }
        // each band against its own loud moments, then together: how much new is starting, frame by frame
        float[] novelty = new float[frames];
        float[][] bandNorm = new float[BANDS.length][];
        for (int b = 0; b < BANDS.length; b++) {
            float p = percentile(flux[b], 0.97F);
            bandNorm[b] = new float[frames];
            for (int f = 0; f < frames; f++) {
                bandNorm[b][f] = p > 1e-6 ? flux[b][f] / p : 0;
                novelty[f] += BAND_WEIGHT[b] * bandNorm[b][f];
            }
        }
        float np = percentile(novelty, 0.98F);
        for (int f = 0; f < frames; f++) novelty[f] = np > 1e-6 ? Math.min(2.0F, novelty[f] / np) : 0;
        progress.accept(0.75);
        // the hits: peaks of it over a threshold that follows the music (its local median)
        int w = Math.round(frameRate * 0.25F);
        float[] thr = movingMedian(novelty, w);
        int peakHalf = Math.max(2, Math.round(frameRate * 0.035F));
        int minGap = Math.round(frameRate * 0.06F);
        List<int[]> found = new ArrayList<>();
        List<Float> strengths = new ArrayList<>();
        int last = -minGap;
        for (int f = peakHalf; f < frames - peakHalf; f++) {
            float v = novelty[f];
            float t = thr[f] * 1.15F + 0.05F;
            if (v <= t) continue;
            boolean peak = true;
            for (int k = f - peakHalf; k <= f + peakHalf && peak; k++) if (novelty[k] > v) peak = false;
            if (!peak || f - last < minGap) continue;
            int band = 0;
            float best = -1;
            for (int b = 0; b < BANDS.length; b++) {
                float bv = bandNorm[b][f] * BAND_WEIGHT[b];
                if (bv > best) {
                    best = bv;
                    band = b;
                }
            }
            found.add(new int[] {f, band});
            strengths.add(v - t);
            last = f;
        }
        int[] onsets = new int[found.size()], bandOf = new int[found.size()];
        float[] strength = new float[found.size()];
        for (int i = 0; i < onsets.length; i++) {
            onsets[i] = found.get(i)[0];
            bandOf[i] = found.get(i)[1];
            strength[i] = strengths.get(i);
        }
        progress.accept(0.82);
        // the beat: its tempo by how the hits repeat, then each beat placed (Ellis's dynamic programming)
        float[] beatsOut;
        float bpm;
        {
            int minLag = Math.round(frameRate * 60 / 190F), maxLag = Math.round(frameRate * 60 / 55F);
            double mean = 0;
            for (float v : novelty) mean += v;
            mean /= frames;
            int bestLag = Math.round(frameRate * 0.5F);
            double bestScore = -1;
            for (int lag = minLag; lag <= maxLag && lag < frames / 2; lag++) {
                double ac = 0;
                for (int f = lag; f < frames; f++) ac += (novelty[f] - mean) * (novelty[f - lag] - mean);
                double bpmHere = 60.0 * frameRate / lag;
                double pref = Math.exp(-0.5 * Math.pow(Math.log(bpmHere / 120.0) / Math.log(2) / 0.9, 2)); // (a liking for ~120)
                double sc = ac * pref;
                if (sc > bestScore) {
                    bestScore = sc;
                    bestLag = lag;
                }
            }
            bpm = (float) (60.0 * frameRate / bestLag);
            double[] score = new double[frames];
            int[] from = new int[frames];
            double alpha = 400;
            for (int f = 0; f < frames; f++) {
                double best = 0;
                int arg = -1;
                for (int p = f - 2 * bestLag; p <= f - bestLag / 2; p++) {
                    if (p < 0) continue;
                    double r = Math.log((f - p) / (double) bestLag);
                    double c = score[p] - alpha * r * r;
                    if (arg < 0 || c > best) {
                        best = c;
                        arg = p;
                    }
                }
                score[f] = novelty[f] + (arg >= 0 ? Math.max(0, best) : 0);
                from[f] = arg >= 0 && best > 0 ? arg : -1;
            }
            int end = frames - 1;
            for (int f = Math.max(0, frames - bestLag); f < frames; f++) if (score[f] > score[end]) end = f;
            List<Float> bl = new ArrayList<>();
            for (int f = end; f >= 0; f = from[f]) {
                bl.add(f / frameRate);
                if (from[f] < 0) break;
            }
            beatsOut = new float[bl.size()];
            for (int i = 0; i < beatsOut.length; i++) beatsOut[i] = bl.get(beatsOut.length - 1 - i);
        }
        progress.accept(0.9);
        return new Listening(frameRate, half / sr, novelty, rms, centroid, flux, onsets, strength, bandOf, beatsOut, bpm);
    }

    // ---------------------------------------------------------------- building

    /** The road and its blocks for a mode and level (seeded by the song: the same song gives the same track). */
    public static PulseTrack build(Listening L, int mode, int level, long seed) {
        java.util.Random rnd = new java.util.Random(seed * 31 + mode * 7 + level);
        float fr = L.frameRate;
        int frames = L.novelty.length;
        // loudness (dB), smoothed over a second and a half; how busy (hits a second, by strength), the same
        float[] db = new float[frames];
        for (int f = 0; f < frames; f++) db[f] = (float) (20 * Math.log10(L.rms[f] + 1e-5));
        float[] loudS = movingMean(db, Math.round(fr * 0.75F));
        float[] busy = new float[frames];
        for (int i = 0; i < L.onsets.length; i++) busy[L.onsets[i]] += 0.3F + L.onsetStrength[i];
        float[] busyS = movingMean(busy, Math.round(fr * 1.0F));
        float[] loudR = ranks(loudS), busyR = ranks(busyS);
        float[] heatF = new float[frames];
        for (int f = 0; f < frames; f++) heatF[f] = 0.6F * loudR[f] + 0.4F * busyR[f];
        heatF = zeroPhase(heatF, fr * 0.6F);
        // the bass's hits (for the light), and loudness 0 .. 1
        float[] bassF = new float[frames];
        float bp = percentile(L.bandFlux[0], 0.97F);
        for (int f = 0; f < frames; f++) bassF[f] = bp > 0 ? Math.min(1.0F, L.bandFlux[0][f] / bp) : 0;
        float dbLo = percentile(loudS, 0.05F), dbHi = percentile(loudS, 0.98F);
        // the road, HZ a second (a little past the end: a run-out)
        int n = (int) Math.ceil((L.duration + 4.0F) * HZ) + 1;
        float[] heat = new float[n], bass = new float[n], loud = new float[n];
        for (int i = 0; i < n; i++) {
            int f = Math.min(frames - 1, Math.round(i / (float) HZ * fr));
            heat[i] = i / (float) HZ > L.duration ? 0.2F : heatF[f];
            // (the bass's peak over this sample's span)
            int f1 = Math.min(frames - 1, Math.round((i + 1) / (float) HZ * fr));
            float b = 0;
            for (int k = f; k <= f1; k++) b = Math.max(b, bassF[k]);
            bass[i] = b;
            loud[i] = dbHi > dbLo ? clamp((loudS[f] - dbLo) / (dbHi - dbLo), 0, 1) : 0.5F;
        }
        // slope: downhill where it's hot, climbing where it's calm - smoothed both ways so a drop is seen coming
        float[] slope = new float[n];
        for (int i = 0; i < n; i++) slope[i] = clamp(-(heat[i] - 0.42F) * 1.05F, -0.6F, 0.32F);
        slope = zeroPhase(slope, HZ * 1.1F);
        // turning: a slow wandering, more when it's hot, and a nudge where the sound's brightness swings
        float[] turn = new float[n];
        double ph1 = rnd.nextDouble() * 100, ph2 = rnd.nextDouble() * 100;
        float cMean = mean(L.centroid);
        for (int i = 0; i < n; i++) {
            double t = i / (double) HZ;
            int f = Math.min(frames - 1, Math.round((float) t * fr));
            double wander = smoothNoise(t * 0.11 + ph1) * 0.9 + smoothNoise(t * 0.29 + ph2) * 0.35;
            double bright = cMean > 0 ? (L.centroid[f] - cMean) / cMean : 0;
            turn[i] = (float) ((wander * (0.25 + 0.75 * heat[i]) + clamp((float) bright, -1, 1) * 0.25) * 0.55);
        }
        turn = zeroPhase(turn, HZ * 0.9F);
        float[][] road = new float[7][n];
        double px = 0, py = 0, pz = 0, heading = 0;
        for (int i = 0; i < n; i++) {
            float speed = 11.0F + 24.0F * (float) Math.pow(heat[i], 1.25);
            heading += turn[i] / HZ;
            double pitch = slope[i];
            road[0][i] = (float) px;
            road[1][i] = (float) py;
            road[2][i] = (float) pz;
            road[3][i] = (float) heading;
            road[4][i] = (float) pitch;
            road[5][i] = clamp(-turn[i] * 1.1F, -0.45F, 0.45F);
            road[6][i] = heat[i];
            double cp = Math.cos(pitch);
            px += Math.sin(heading) * cp * speed / HZ;
            pz += Math.cos(heading) * cp * speed / HZ;
            py += Math.sin(pitch) * speed / HZ;
        }
        // ---- the blocks
        int lanes = level == PRO ? 5 : 3;
        float keepPct = level == EASY ? 0.55F : level == NORMAL ? 0.28F : 0.08F;
        float gap = level == EASY ? 0.27F : level == NORMAL ? 0.16F : 0.105F;
        float cut = percentile(L.onsetStrength, keepPct);
        List<float[]> hits = new ArrayList<>(); // time, strength, band
        float lastT = -1;
        for (int i = 0; i < L.onsets.length; i++) {
            float t = L.onsets[i] / fr;
            if (t < 2.0F || t > L.duration - 0.5F) continue; // (a moment to settle in first)
            if (L.onsetStrength[i] < cut) continue;
            if (t - lastT < gap) {
                // (two too close: the stronger stays)
                if (!hits.isEmpty() && L.onsetStrength[i] > hits.get(hits.size() - 1)[1]) {
                    hits.set(hits.size() - 1, new float[] {t, L.onsetStrength[i], L.onsetBand[i]});
                    lastT = t;
                }
                continue;
            }
            hits.add(new float[] {t, L.onsetStrength[i], L.onsetBand[i]});
            lastT = t;
        }
        // calm stretches with nothing on them: blocks on the beat (every other one), so the road's never empty for long
        float longest = level == EASY ? 1.8F : 1.2F;
        List<float[]> fill = new ArrayList<>();
        for (int i = 0; i <= hits.size(); i++) {
            float a = i == 0 ? 2.0F : hits.get(i - 1)[0], b = i == hits.size() ? L.duration - 0.5F : hits.get(i)[0];
            if (b - a < longest) continue;
            int k = 0;
            for (float bt : L.beats) {
                if (bt <= a + 0.3F || bt >= b - 0.3F) continue;
                if (k++ % 2 == 0) fill.add(new float[] {bt, 0, 1});
            }
        }
        hits.addAll(fill);
        hits.sort((p, q) -> Float.compare(p[0], q[0]));
        float[] strengthsKept = new float[hits.size()];
        for (int i = 0; i < hits.size(); i++) strengthsKept[i] = hits.get(i)[1];
        float chordCut = percentile(strengthsKept, 0.92F);
        float bassCut = percentile(strengthsKept, 0.85F);
        float phraseLen = 16 * 60.0F / Math.max(60, Math.min(200, L.bpm));
        int curPhrase = -1, shape = 5, lastShape = -1, beatInPhrase = 0;
        List<Block> blocks = new ArrayList<>();
        int prevLane = lanes / 2, run = 0, prevColour = 2;
        float prevT = -1;
        for (float[] h : hits) {
            float t = h[0];
            int band = (int) h[2];
            int si = Math.min(n - 1, Math.round(t * HZ));
            float ht = heat[si];
            // the lane: each phrase (four bars) has a shape of its own - steps up, steps down, a zigzag, the edges in turn,
            // or the sound's own place (bass in the middle, the others out to the sides) - kept reachable
            int phrase = (int) (t / phraseLen);
            if (phrase != curPhrase) {
                curPhrase = phrase;
                java.util.Random pr = new java.util.Random(seed * 131 + phrase * 977L);
                shape = pr.nextInt(6);
                if (shape == lastShape) shape = (shape + 1 + pr.nextInt(5)) % 6;
                lastShape = shape;
                beatInPhrase = 0;
            }
            int nth = beatInPhrase++;
            int mid = lanes / 2, want;
            switch (shape) {
                case 0 -> want = nth % lanes; // stairs up
                case 1 -> want = lanes - 1 - nth % lanes; // stairs down
                case 2 -> { // zigzag round the middle
                    int[] z = lanes == 3 ? new int[] {1, 0, 1, 2} : new int[] {2, 1, 2, 3, 2, 0, 2, 4};
                    want = z[nth % z.length];
                }
                case 3 -> want = lanes == 3 ? (nth % 2 == 0 ? 0 : 2) : (nth % 4 < 2 ? (nth % 2 == 0 ? 1 : 3) : (nth % 2 == 0 ? 0 : 4)); // the edges in turn
                case 4 -> { // pairs: two in a lane, then over
                    int[] z = lanes == 3 ? new int[] {0, 0, 2, 2, 1, 1} : new int[] {1, 1, 3, 3, 0, 0, 4, 4, 2, 2};
                    want = z[nth % z.length];
                }
                default -> { // the sound's own place
                    if (lanes == 3) {
                        want = switch (band) {
                            case 0 -> 1;
                            case 1 -> nth % 2 == 0 ? 0 : 2;
                            case 2 -> nth % 2 == 0 ? 2 : 0;
                            default -> rnd.nextBoolean() ? 0 : 2;
                        };
                    } else {
                        want = switch (band) {
                            case 0 -> 2;
                            case 1, 2 -> rnd.nextBoolean() ? 1 : 3;
                            default -> rnd.nextBoolean() ? 0 : 4;
                        };
                    }
                }
            }
            // a big bass hit pulls to the middle, whatever the shape
            if (band == 0 && h[1] >= bassCut && shape != 5) want = mid;
            if (want == prevLane && ++run >= 3) { // (not the same lane over and over)
                want = Math.max(0, Math.min(lanes - 1, want + (rnd.nextBoolean() ? 1 : -1)));
                run = 0;
            } else if (want != prevLane) run = 0;
            float dt = t - prevT;
            int reach = dt < 0.2F ? 1 : dt < 0.4F ? 2 : lanes; // (lanes you can cross in that time)
            want = Math.max(prevLane - reach, Math.min(prevLane + reach, want));
            // the colour: by how hot the music is here - a few kept the same in a row (Classic needs threes to match)
            int colour = Math.max(0, Math.min(4, (int) Math.floor(ht * 5.0F + (rnd.nextFloat() - 0.5F) * 1.3F)));
            if (mode == CLASSIC && rnd.nextFloat() < 0.38F) colour = prevColour;
            blocks.add(new Block(t, want, colour));
            // a strong hit: a second block, in another lane (a choice)
            if (level != EASY && h[1] >= chordCut && lanes > 1) {
                int other = want + (want == 0 ? 1 : want == lanes - 1 ? -1 : rnd.nextBoolean() ? 1 : -1);
                int c2 = Math.max(0, Math.min(4, colour + (rnd.nextBoolean() ? 1 : -1)));
                blocks.add(new Block(t, other, c2));
            }
            // greys to dodge (Mono): beside the coloured one, more of them where it's hot - never where you'd have to be
            if (mode == MONO) {
                float p = (0.1F + 0.32F * ht) * (level == EASY ? 0.5F : level == PRO ? 1.3F : 1.0F);
                if (rnd.nextFloat() < p) {
                    int g = want + (rnd.nextBoolean() ? 1 : -1);
                    if (g < 0 || g >= lanes) g = want - (g - want);
                    boolean busyLane = false;
                    for (int k = blocks.size() - 1; k >= 0 && blocks.get(k).time > t - 0.3F; k--) {
                        if (blocks.get(k).lane == g && blocks.get(k).colour < GREY) busyLane = true;
                    }
                    if (g >= 0 && g < lanes && g != want && !busyLane && (dt > 0.25F || g != prevLane)) blocks.add(new Block(t + 0.02F, g, GREY));
                }
            }
            prevLane = want;
            prevColour = colour;
            prevT = t;
        }
        // Classic: now and then, where it's hot, a prism (clears the colour most in your grid)
        if (mode == CLASSIC) {
            float next = 35.0F + rnd.nextFloat() * 15;
            for (int i = 0; i < blocks.size(); i++) {
                Block b = blocks.get(i);
                if (b.time >= next && heat[Math.min(n - 1, Math.round(b.time * HZ))] > 0.6F) {
                    blocks.set(i, new Block(b.time, b.lane, PRISM));
                    next = b.time + 35.0F + rnd.nextFloat() * 20;
                }
            }
        }
        blocks.sort((p, q) -> Float.compare(p.time, q.time));
        return new PulseTrack(L.duration, lanes, mode, level, road, bass, loud, L.beats, blocks, L.bpm);
    }

    // ---------------------------------------------------------------- the road, looked up

    /** Where the road is at a time (blends between its samples): x, y, z, yaw, pitch, roll, heat into out. */
    public void at(float t, float[] out) {
        float fi = Math.max(0, Math.min(x.length - 1.001F, t * HZ));
        int i = (int) fi;
        float a = fi - i;
        out[0] = x[i] + (x[i + 1] - x[i]) * a;
        out[1] = y[i] + (y[i + 1] - y[i]) * a;
        out[2] = z[i] + (z[i + 1] - z[i]) * a;
        out[3] = yaw[i] + (yaw[i + 1] - yaw[i]) * a;
        out[4] = pitch[i] + (pitch[i + 1] - pitch[i]) * a;
        out[5] = roll[i] + (roll[i + 1] - roll[i]) * a;
        out[6] = heat[i] + (heat[i + 1] - heat[i]) * a;
    }

    public float heatAt(float t) {
        return heat[Math.max(0, Math.min(heat.length - 1, Math.round(t * HZ)))];
    }

    public float bassAt(float t) {
        return bass[Math.max(0, Math.min(bass.length - 1, (int) (t * HZ)))];
    }

    public float loudAt(float t) {
        return loud[Math.max(0, Math.min(loud.length - 1, Math.round(t * HZ)))];
    }

    // ---------------------------------------------------------------- maths

    static float clamp(float v, float a, float b) {
        return Math.max(a, Math.min(b, v));
    }

    static float mean(float[] a) {
        double s = 0;
        for (float v : a) s += v;
        return a.length == 0 ? 0 : (float) (s / a.length);
    }

    static float percentile(float[] a, float p) {
        if (a.length == 0) return 0;
        float[] c = a.clone();
        Arrays.sort(c);
        return c[Math.min(c.length - 1, Math.max(0, Math.round(p * (c.length - 1))))];
    }

    /** Each value's place among all of them (0 lowest .. 1 highest). */
    static float[] ranks(float[] a) {
        Integer[] idx = new Integer[a.length];
        for (int i = 0; i < a.length; i++) idx[i] = i;
        Arrays.sort(idx, (p, q) -> Float.compare(a[p], a[q]));
        float[] r = new float[a.length];
        for (int i = 0; i < a.length; i++) r[idx[i]] = a.length > 1 ? i / (float) (a.length - 1) : 0.5F;
        return r;
    }

    static float[] movingMean(float[] a, int half) {
        int n = a.length;
        double[] pre = new double[n + 1];
        for (int i = 0; i < n; i++) pre[i + 1] = pre[i] + a[i];
        float[] out = new float[n];
        for (int i = 0; i < n; i++) {
            int lo = Math.max(0, i - half), hi = Math.min(n, i + half + 1);
            out[i] = (float) ((pre[hi] - pre[lo]) / (hi - lo));
        }
        return out;
    }

    /** A running median (over a coarse grid, then filled in: plenty for a threshold). */
    static float[] movingMedian(float[] a, int half) {
        int n = a.length;
        float[] out = new float[n];
        int step = Math.max(1, half / 4);
        float[] buf = new float[2 * half + 1];
        float last = 0;
        for (int i = 0; i < n; i += step) {
            int lo = Math.max(0, i - half), hi = Math.min(n, i + half + 1), m = hi - lo;
            System.arraycopy(a, lo, buf, 0, m);
            Arrays.sort(buf, 0, m);
            float med = buf[m / 2];
            for (int k = i; k < Math.min(n, i + step); k++) out[k] = med;
            last = med;
        }
        return out;
    }

    /** Smoothed forward then back (no lag: a change is seen coming as much as going). tau in samples. */
    static float[] zeroPhase(float[] a, float tau) {
        float k = 1.0F / Math.max(1.0F, tau);
        float[] o = a.clone();
        for (int i = 1; i < o.length; i++) o[i] = o[i - 1] + (o[i] - o[i - 1]) * k;
        for (int i = o.length - 2; i >= 0; i--) o[i] = o[i + 1] + (o[i] - o[i + 1]) * k;
        return o;
    }

    /** Smooth value noise (-1 .. 1). */
    static double smoothNoise(double t) {
        long i = (long) Math.floor(t);
        double f = t - i, u = f * f * (3 - 2 * f);
        return lerp(hash(i), hash(i + 1), u);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static double hash(long i) {
        long h = i * 0x9E3779B97F4A7C15L;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return ((h >>> 11) / (double) (1L << 53)) * 2 - 1;
    }

    /** In place, radix 2 (length a power of two). */
    static void fft(float[] re, float[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                float t = re[i];
                re[i] = re[j];
                re[j] = t;
                t = im[i];
                im[i] = im[j];
                im[j] = t;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = -2 * Math.PI / len;
            float wr = (float) Math.cos(ang), wi = (float) Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                float cr = 1, ci = 0;
                for (int j = 0; j < len / 2; j++) {
                    int a = i + j, b = a + len / 2;
                    float xr = re[b] * cr - im[b] * ci, xi = re[b] * ci + im[b] * cr;
                    re[b] = re[a] - xr;
                    im[b] = im[a] - xi;
                    re[a] += xr;
                    im[a] += xi;
                    float nr = cr * wr - ci * wi;
                    ci = cr * wi + ci * wr;
                    cr = nr;
                }
            }
        }
    }
}
