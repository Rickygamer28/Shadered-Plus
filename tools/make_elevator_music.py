#!/usr/bin/env python3
"""
Elevator music: one soft little loop for the elevator cabin (client/ElevatorMusic), composed here from scratch - a lounge
bossa in F at 112 bpm, 16 bars played twice (vibraphone melody, then the same with a bell an octave up), over electric
piano comping, a plucked bass, shaker, rim clicks and a soft kick; a light room reverb, wrapped so it loops cleanly.
Written as mono Ogg Vorbis (streamed), sounds/elevator/music.ogg.

    python3 tools/make_elevator_music.py

Needs numpy, scipy and ffmpeg (with libvorbis).
"""
import os
import subprocess
import tempfile
import wave

import numpy as np
from scipy.signal import lfilter

SR = 32000
BPM = 112
BEAT = 60.0 / BPM
BARS = 16
PASSES = 2
L = int(round(SR * BEAT * 4 * BARS * PASSES))
OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "skyblocks", "sounds", "elevator")

# chords: (bass root, voicing)
C = {
    "Fmaj7": (41, [53, 57, 60, 64]), "Dm7": (38, [50, 53, 57, 60]), "Gm7": (43, [55, 58, 62, 65]),
    "C7": (36, [52, 55, 58, 62]), "Am7": (45, [55, 57, 60, 64]), "D7": (38, [54, 57, 60, 64]),
    "Bbmaj7": (46, [57, 62, 65, 69]), "Bbm6": (46, [58, 61, 65, 67]), "Abdim7": (44, [56, 59, 62, 65]),
}
PROG = ["Fmaj7", "Dm7", "Gm7", "C7", "Am7", "D7", "Gm7", "C7",
        "Bbmaj7", "Bbm6", "Am7", "Abdim7", "Gm7", "C7", "Fmaj7", "C7"]
# the tune: per bar, (beat, length in beats, midi)
TUNE = [
    [(0, 1.5, 69), (1.5, .5, 72), (2, 1.5, 76), (3.5, .5, 74)],
    [(0, 1, 72), (1, 1, 69), (2, 1.5, 65), (3.5, .5, 69)],
    [(0, 1.5, 70), (1.5, .5, 74), (2, 1, 77), (3, .5, 76), (3.5, .5, 74)],
    [(0, 2, 76), (2, 1, 72), (3, 1, 70)],
    [(0, 1.5, 72), (1.5, .5, 76), (2, 1.5, 79), (3.5, .5, 76)],
    [(0, 1, 78), (1, .5, 76), (1.5, .5, 74), (2, 1.5, 72), (3.5, .5, 69)],
    [(0, 1, 70), (1, 1, 74), (2, 1, 69), (3, 1, 67)],
    [(0, 1.5, 67), (1.5, .5, 70), (2, 2, 72)],
    [(0, 1.5, 74), (1.5, .5, 77), (2, 1.5, 81), (3.5, .5, 77)],
    [(0, 1.5, 73), (1.5, .5, 77), (2, 2, 79)],
    [(0, 1, 76), (1, .5, 72), (1.5, .5, 69), (2, 1.5, 79), (3.5, .5, 76)],
    [(0, 1.5, 77), (1.5, .5, 74), (2, 1, 71), (3, 1, 68)],
    [(0, .5, 67), (.5, .5, 70), (1, 1, 74), (2, 1, 77), (3, 1, 74)],
    [(0, 1, 76), (1, .5, 79), (1.5, .5, 76), (2, 1, 72), (3, 1, 70)],
    [(0, 3, 69)],
    [(2, .5, 67), (2.5, .5, 69), (3, .5, 70), (3.5, .5, 71)],
]
# electric piano comping, two bars (beat, length)
COMP = [[(0, .7), (1.5, .45), (3, .7)], [(.5, .45), (2, .7), (3.5, .45)]]
# rim clicks: a bossa clave over two bars (beats)
CLAVE = [[0, 1.5, 3], [1, 2.5]]

mix = np.zeros(L)
rng = np.random.default_rng(112)


def freq(m):
    return 440.0 * 2 ** ((m - 69) / 12)


def add(sig, at, gain):
    """Adds sig at sample `at`, wrapping round the end (so the loop's seamless)."""
    n = len(sig)
    i = np.arange(n) + at
    np.add.at(mix, i % L, sig * gain)


def env(n, attack, decay, hold=None):
    t = np.arange(n) / SR
    e = np.minimum(1, t / attack) * np.exp(-t / decay)
    if hold is not None:  # (released after `hold` seconds)
        e *= np.clip(1 - (t - hold) / 0.08, 0, 1)
    return e


def vibes(m, dur, bell=False):
    n = int(SR * (dur * BEAT + 2.2))
    t = np.arange(n) / SR
    f = freq(m)
    if bell:  # (a soft bell: inharmonic partials)
        s = np.sin(2 * np.pi * f * t) + 0.35 * np.sin(2 * np.pi * f * 2.76 * t) * np.exp(-t / 0.35) + 0.15 * np.sin(2 * np.pi * f * 5.4 * t) * np.exp(-t / 0.12)
        return s * env(n, 0.002, 0.9, dur * BEAT + 0.4)
    s = np.sin(2 * np.pi * f * t) + 0.22 * np.sin(2 * np.pi * f * 4 * t) * np.exp(-t / 0.25) + 0.05 * np.sin(2 * np.pi * f * 10 * t) * np.exp(-t / 0.05)
    trem = 1 - 0.22 * (0.5 + 0.5 * np.sin(2 * np.pi * 5.2 * t))
    return s * trem * env(n, 0.003, 1.6, dur * BEAT + 0.3)


def epiano(m, dur):
    n = int(SR * (dur * BEAT + 0.6))
    t = np.arange(n) / SR
    f = freq(m)
    idx = 0.3 + 1.4 * np.exp(-t / 0.18)
    s = np.sin(2 * np.pi * f * t + idx * np.sin(2 * np.pi * f * t)) + 0.08 * np.sin(2 * np.pi * f * 7 * t) * np.exp(-t / 0.04)
    return s * env(n, 0.003, 1.1, dur * BEAT)


def bass(m, dur):
    n = int(SR * (dur * BEAT + 0.15))
    t = np.arange(n) / SR
    f = freq(m)
    s = np.sin(2 * np.pi * f * t) + 0.3 * np.sin(4 * np.pi * f * t) * np.exp(-t / 0.15) + 0.1 * np.sin(6 * np.pi * f * t) * np.exp(-t / 0.06)
    return s * env(n, 0.006, 0.9, dur * BEAT * 0.92)


def noise(n, lo):
    x = rng.standard_normal(n)
    return lfilter([1, -1], [1, -lo], x)  # (high-passed)


def shaker(accent):
    n = int(SR * 0.07)
    return noise(n, 0.3) * env(n, 0.006, 0.02) * (1.0 if accent else 0.55)


def rim():
    n = int(SR * 0.08)
    t = np.arange(n) / SR
    return (np.sin(2 * np.pi * 1700 * t) * 0.6 + noise(n, 0.5) * 0.4) * env(n, 0.0005, 0.012)


def kick():
    n = int(SR * 0.3)
    t = np.arange(n) / SR
    f = 55 + 60 * np.exp(-t / 0.03)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * env(n, 0.002, 0.12)


def at(bar, beat):
    return int(round(SR * BEAT * (bar * 4 + beat)))


for p in range(PASSES):
    for b in range(BARS):
        bar = p * BARS + b
        root, voicing = C[PROG[b]]
        fifth = root + 7 if root + 7 <= 50 else root - 5
        for beat, length, m in [(0, 1.5, root), (1.5, .5, fifth), (2, 1.5, fifth), (3.5, .5, root)]:
            add(bass(m, length), at(bar, beat), 0.30)
        for beat, length in COMP[b % 2]:
            for k, m in enumerate(voicing):
                add(epiano(m, length), at(bar, beat) + k * 18, 0.055)
        for beat, length, m in TUNE[b]:
            last = b == BARS - 1 or (b == 14 and p == PASSES - 1)
            add(vibes(m, length), at(bar, beat), 0.20 if p == 0 else 0.13)
            if p == 1:
                add(vibes(m + 12, length, bell=True), at(bar, beat), 0.07)
        for e in range(8):
            add(shaker(e % 2 == 1), at(bar, e * 0.5) + int(rng.integers(-60, 60)), 0.045)
        for beat in CLAVE[bar % 2]:
            add(rim(), at(bar, beat), 0.09)
        add(kick(), at(bar, 0), 0.22)
        add(kick(), at(bar, 2), 0.16)


def reverb(x):
    """A light room (Schroeder: four combs into two all-passes), run over the loop twice so its tail wraps round."""
    y = np.concatenate([x, x])
    wet = np.zeros_like(y)
    for d, g in [(1116, 0.77), (1188, 0.76), (1277, 0.75), (1356, 0.74)]:
        d = int(d * SR / 44100)
        a = np.zeros(d + 1)
        a[0], a[d] = 1, -g
        wet += lfilter([1], a, y)
    for d, g in [(556, 0.5), (225, 0.5)]:
        d = int(d * SR / 44100)
        bcoef = np.zeros(d + 1)
        acoef = np.zeros(d + 1)
        bcoef[0], bcoef[d] = -g, 1
        acoef[0], acoef[d] = 1, -g
        wet = lfilter(bcoef, acoef, wet)
    wet = lfilter([0.6], [1, -0.4], wet)  # (darker)
    return x + 0.12 * wet[len(x):]


out = reverb(mix)
out = lfilter([1, -1], [1, -0.995], out)  # (no DC)
out = np.tanh(out / np.max(np.abs(out)) * 1.2) * 0.85
pcm = (out * 32767).astype(np.int16)
os.makedirs(OUT, exist_ok=True)
with tempfile.TemporaryDirectory() as tmp:
    w = os.path.join(tmp, "music.wav")
    with wave.open(w, "wb") as f:
        f.setnchannels(1)
        f.setsampwidth(2)
        f.setframerate(SR)
        f.writeframes(pcm.tobytes())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", w, "-c:a", "libvorbis", "-q:a", "4", os.path.join(OUT, "music.ogg")], check=True)
print("wrote", os.path.join(OUT, "music.ogg"), "%.1f s" % (L / SR))
