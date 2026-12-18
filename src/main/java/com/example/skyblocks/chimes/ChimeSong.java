package com.example.skyblocks.chimes;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;

/**
 * A song for the wind chimes: its notes (when, ms from its start; which, a MIDI note number; how hard, 1 .. 127), in
 * time order - small enough to send to the server and keep in the chimes (a few bytes a note). Plain Java: no game.
 */
public final class ChimeSong {
    /** At most this many notes (a long, busy song is cut short). */
    public static final int MAX_NOTES = 12000;

    public final int[] time;
    public final byte[] pitch;
    public final byte[] velocity;

    public ChimeSong(int[] time, byte[] pitch, byte[] velocity) {
        this.time = time;
        this.pitch = pitch;
        this.velocity = velocity;
    }

    public int size() {
        return time.length;
    }

    /** How long (ms): its last note's time, and a little for it to ring. */
    public int length() {
        return time.length == 0 ? 0 : time[time.length - 1] + 2500;
    }

    /** Notes in any order: sorted by time, cut to MAX_NOTES. */
    public static ChimeSong of(java.util.List<int[]> notes) {
        notes.sort((a, b) -> a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(a[1], b[1]));
        int n = Math.min(notes.size(), MAX_NOTES);
        int[] t = new int[n];
        byte[] p = new byte[n], v = new byte[n];
        for (int i = 0; i < n; i++) {
            int[] e = notes.get(i);
            t[i] = Math.max(0, e[0]);
            p[i] = (byte) Math.max(0, Math.min(127, e[1]));
            v[i] = (byte) Math.max(1, Math.min(127, e[2]));
        }
        return new ChimeSong(t, p, v);
    }

    public byte[] encode() {
        ByteArrayOutputStream out = new ByteArrayOutputStream(time.length * 4 + 8);
        out.write(1); // (version)
        varint(out, time.length);
        int last = 0;
        for (int i = 0; i < time.length; i++) {
            varint(out, time[i] - last);
            last = time[i];
            out.write(pitch[i] & 0x7F);
            out.write(velocity[i] & 0x7F);
        }
        return out.toByteArray();
    }

    /** Read back (null: not a song - damaged, or something else). */
    public static ChimeSong decode(byte[] b) {
        try {
            int[] at = {0};
            if (b.length < 2 || b[at[0]++] != 1) return null;
            int n = varint(b, at);
            if (n < 0 || n > MAX_NOTES) return null;
            int[] t = new int[n];
            byte[] p = new byte[n], v = new byte[n];
            int last = 0;
            for (int i = 0; i < n; i++) {
                int d = varint(b, at);
                if (d < 0) return null;
                last += d;
                if (last < 0 || last > 3_600_000) return null; // (an hour at most - and no overflow)
                t[i] = last;
                p[i] = b[at[0]++];
                v[i] = b[at[0]++];
            }
            return new ChimeSong(t, p, v);
        } catch (ArrayIndexOutOfBoundsException e) {
            return null;
        }
    }

    private static void varint(ByteArrayOutputStream out, int v) {
        while ((v & ~0x7F) != 0) {
            out.write((v & 0x7F) | 0x80);
            v >>>= 7;
        }
        out.write(v);
    }

    private static int varint(byte[] b, int[] at) {
        int v = 0, shift = 0;
        while (true) {
            int x = b[at[0]++] & 0xFF;
            v |= (x & 0x7F) << shift;
            if ((x & 0x80) == 0) return v;
            shift += 7;
            if (shift > 28) return -1;
        }
    }

    /** The first note at or after this time (ms). */
    public int indexAt(int ms) {
        int i = Arrays.binarySearch(time, ms);
        if (i < 0) return -i - 1;
        while (i > 0 && time[i - 1] == ms) i--;
        return i;
    }
}
