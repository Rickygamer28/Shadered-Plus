package com.example.skyblocks.chimes;

import java.util.ArrayList;
import java.util.List;

/**
 * A MIDI file (.mid) read into a chime song: every note started (but the drums' - channel 10 - which have no tune), at
 * its time in ms - its tempo changes followed. Read here (not by Java's own MIDI, which the game may not have).
 */
public final class Midi {
    private Midi() {}

    public static boolean looksLike(byte[] b) {
        return b.length > 14 && b[0] == 'M' && b[1] == 'T' && b[2] == 'h' && b[3] == 'd';
    }

    public static ChimeSong read(byte[] b) throws Exception {
        if (!looksLike(b)) throw new Exception("not a MIDI file");
        int[] at = {8};
        int format = u16(b, at), tracks = u16(b, at), division = u16(b, at);
        at[0] = 8 + be32(b, 4);
        if (at[0] < 8 || division == 0) throw new Exception("not a MIDI file it can read");
        boolean smpte = (division & 0x8000) != 0;
        double msPerTickSmpte = 0;
        if (smpte) {
            int fps = 256 - ((division >> 8) & 0xFF);
            int perFrame = division & 0xFF;
            if (perFrame == 0 || fps <= 0) throw new Exception("not a MIDI file it can read");
            msPerTickSmpte = 1000.0 / (fps * perFrame);
        }
        // every event of every track: its tick, and what it is (tempo: -1, a note: pitch, velocity)
        List<long[]> notes = new ArrayList<>(); // tick, pitch, velocity
        List<long[]> tempos = new ArrayList<>(); // tick, us per quarter note
        for (int tr = 0; tr < tracks && at[0] + 8 <= b.length; tr++) {
            if (b[at[0]] != 'M' || b[at[0] + 1] != 'T' || b[at[0] + 2] != 'r' || b[at[0] + 3] != 'k') {
                // (some other chunk: skipped)
                int len = be32(b, at[0] + 4);
                if (len < 0) throw new Exception("not a MIDI file it can read");
                at[0] += 8 + len;
                tr--;
                continue;
            }
            int len = be32(b, at[0] + 4);
            if (len < 0) throw new Exception("not a MIDI file it can read");
            int p = at[0] + 8, end = Math.min(b.length, p + len);
            at[0] = p + len;
            long tick = 0;
            int status = 0;
            while (p < end) {
                int[] q = {p};
                tick += varlen(b, q);
                p = q[0];
                if (p >= end) break;
                int s = b[p] & 0xFF;
                if (s >= 0x80) {
                    p++;
                    if (s < 0xF0) status = s;
                } else {
                    s = status; // (running status)
                }
                if (s == 0xFF) {
                    int type = b[p++] & 0xFF;
                    q[0] = p;
                    int l = varlen(b, q);
                    p = q[0];
                    if (type == 0x51 && l == 3) {
                        tempos.add(new long[] {tick, ((b[p] & 0xFF) << 16) | ((b[p + 1] & 0xFF) << 8) | (b[p + 2] & 0xFF)});
                    }
                    p += l;
                    if (type == 0x2F) break; // (its end)
                } else if (s == 0xF0 || s == 0xF7) {
                    q[0] = p;
                    int l = varlen(b, q);
                    p = q[0] + l;
                } else {
                    int kind = s & 0xF0, ch = s & 0x0F;
                    int d1 = b[p++] & 0x7F;
                    int d2 = kind == 0xC0 || kind == 0xD0 ? 0 : b[p++] & 0x7F;
                    if (kind == 0x90 && d2 > 0 && ch != 9) {
                        notes.add(new long[] {tick, d1, d2});
                    }
                }
            }
        }
        if (notes.isEmpty()) throw new Exception("no notes in it");
        tempos.sort((x, y) -> Long.compare(x[0], y[0]));
        notes.sort((x, y) -> Long.compare(x[0], y[0]));
        List<int[]> out = new ArrayList<>(notes.size());
        // ticks to ms, through the tempo map
        int ti = 0;
        long lastTick = 0;
        double ms = 0, usPerQuarter = 500000;
        for (long[] n : notes) {
            if (smpte) {
                out.add(new int[] {(int) Math.round(n[0] * msPerTickSmpte), (int) n[1], (int) n[2]});
                continue;
            }
            while (ti < tempos.size() && tempos.get(ti)[0] <= n[0]) {
                ms += (tempos.get(ti)[0] - lastTick) * usPerQuarter / 1000.0 / division;
                lastTick = tempos.get(ti)[0];
                usPerQuarter = Math.max(1, tempos.get(ti)[1]);
                ti++;
            }
            double t = ms + (n[0] - lastTick) * usPerQuarter / 1000.0 / division;
            out.add(new int[] {(int) Math.round(t), (int) n[1], (int) n[2]});
        }
        return ChimeSong.of(out);
    }

    private static int u16(byte[] b, int[] at) {
        int v = ((b[at[0]] & 0xFF) << 8) | (b[at[0] + 1] & 0xFF);
        at[0] += 2;
        return v;
    }

    private static int be32(byte[] b, int p) {
        return ((b[p] & 0xFF) << 24) | ((b[p + 1] & 0xFF) << 16) | ((b[p + 2] & 0xFF) << 8) | (b[p + 3] & 0xFF);
    }

    private static int varlen(byte[] b, int[] at) {
        int v = 0;
        for (int i = 0; i < 4; i++) {
            int x = b[at[0]++] & 0xFF;
            v = (v << 7) | (x & 0x7F);
            if ((x & 0x80) == 0) break;
        }
        return v;
    }
}
