#version 150

// Shadered+'s doors - not doors in frames: things hanging in the air that you walk through once they're open (open:
// 0 shut .. 1 open). One look each (mode):
//  0 frame    - steel, hazard steel, stone, rune stone, wood or brass (g), for the solid bits
//  1 starfall - an arch of night with stars streaming down it, twinkling; opening, it scatters into sparks
//  2 rift     - a jagged tear hanging in the air, swirling inside, its edges crackling; opening, the swirl drains away
//  3 energy   - a field of hexagons between two pylons, cells flaring, a scan band rolling up it; gone when it opens
//  4 waterfall- a sheet of water pouring from a spring in the air; opened, the last of it falls away
//  5 disco    - one of the disco door's floating glass cubes (seed: which), lit to the music (g bass, b how loud)
//  6 arcade   - a hologram of a little game, flickering; opening, it falls apart pixel by pixel
//  7 iris     - a round shutter hanging in the air, blades turning open; lights round its ring, chasing as it moves (g)
//  8 blast    - heavy plating, bolts, hazard stripes; sliding out of the doorway it burns away (b: how far from its edge)
//  9 air      - a rushing curtain of wind and mist; opened, it stops
// 10 portal   - an arch of swirling light in its dye's colour (seed), runes in it; opening, it parts from its middle
// 11 rim      - the shimmering edge of the hole in the air the elsewhere door's room is seen through
// 12 vine     - a hanging strand of leaves and glowing berries
// 13 light    - a glowing lamp (g: how lit, b: its colour's hue)
// 14 cat      - a cat-shaped arch (a cat's head and ears on top) of soft light, paw prints drifting up it
// 15 spring   - a ripple of water hanging in the air, where the waterfall comes from
// 16 aura     - a soft glow round something (u: 0 at its edge .. 1 out; g: how bright, b: its colour's hue)

uniform float GameTime;

in vec2 uv;
in vec4 info;
in vec3 fromEye;
in vec3 nrm;
flat in int mode;
flat in float seed;
flat in float open;
flat in float since;
flat in vec2 size;
flat in float filled;

out vec4 fragColor;

const float TAU = 6.28318530718;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), u.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x), u.y);
}

float fbm(vec2 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = p * 2.03 + vec2(1.7, 9.2);
        a *= 0.5;
    }
    return v;
}

vec3 hue(float h) {
    return clamp(abs(fract(h + vec3(0.0, 2.0, 1.0) / 3.0) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
}

// the 16 dye colours
vec3 dye(int i) {
    vec3 c[16] = vec3[16](vec3(0.98, 1.0, 1.0), vec3(0.98, 0.5, 0.11), vec3(0.78, 0.31, 0.74), vec3(0.23, 0.7, 0.85), vec3(1.0, 0.85, 0.24),
        vec3(0.5, 0.78, 0.12), vec3(0.95, 0.55, 0.67), vec3(0.28, 0.31, 0.32), vec3(0.62, 0.62, 0.59), vec3(0.09, 0.61, 0.61),
        vec3(0.54, 0.2, 0.72), vec3(0.24, 0.27, 0.67), vec3(0.51, 0.33, 0.2), vec3(0.37, 0.49, 0.09), vec3(0.69, 0.18, 0.15), vec3(0.11, 0.11, 0.13));
    return c[clamp(i, 0, 15)];
}

// a soft glint as a smooth surface turns towards you: how much it faces you, sharpened
float glint(vec3 n, vec3 v, float power) {
    vec3 h = normalize(normalize(vec3(0.3, 0.9, 0.4)) - v);
    return pow(max(dot(normalize(n), h), 0.0), power);
}

// ---- 0: frames (lit colour in rgb; what glows by itself added after) ----
vec3 frameLit(float style, vec2 p) {
    if (style < 0.1) { // steel: brushed, in plates, riveted
        vec3 c = vec3(0.46, 0.48, 0.52) * (0.86 + 0.14 * noise(vec2(p.x * 3.0, p.y * 70.0)));
        vec2 g = fract(p * 2.0);
        c *= 1.0 - 0.3 * smoothstep(0.03, 0.0, min(g.x, g.y));
        float r = length(fract(p * 4.0) - 0.5);
        c = mix(c, vec3(0.62, 0.64, 0.68), smoothstep(0.12, 0.08, r) * step(0.5, hash(floor(p * 4.0))));
        return c;
    } else if (style < 0.27) { // hazard steel: yellow and black stripes
        float band = step(0.5, fract((p.x + p.y) * 3.0));
        return mix(vec3(0.92, 0.7, 0.08), vec3(0.09), band) * (0.85 + 0.15 * noise(p * 25.0));
    } else if (style < 0.5) { // stone (rune stone: the same, with its cracks lit after)
        float n = fbm(p * 7.0);
        vec3 c = mix(vec3(0.12, 0.11, 0.15), vec3(0.27, 0.25, 0.31), n);
        vec2 b = fract(p * vec2(2.0, 4.0) + vec2(0.5 * floor(p.y * 4.0), 0.0));
        return c * (1.0 - 0.35 * smoothstep(0.04, 0.0, min(b.x, b.y)));
    } else if (style < 0.75) { // wood: planks, grain
        float plank = floor(p.x * 4.0);
        float grain = sin(p.y * 38.0 + fbm(p * vec2(5.0, 1.0) + plank) * 7.0) * 0.5 + 0.5;
        vec3 c = mix(vec3(0.33, 0.21, 0.12), vec3(0.5, 0.34, 0.2), grain) * (0.85 + 0.15 * hash(vec2(plank, 2.0)));
        return c * (1.0 - 0.4 * smoothstep(0.04, 0.0, abs(fract(p.x * 4.0) - 0.5) - 0.46));
    }
    // brass: engraved scrolls
    float scroll = sin(p.x * 26.0 + sin(p.y * 13.0) * 2.0) * sin(p.y * 26.0 + sin(p.x * 11.0) * 2.0);
    vec3 c = vec3(0.78, 0.6, 0.27) * (0.82 + 0.18 * noise(p * 30.0));
    return c * (1.0 - 0.3 * smoothstep(0.75, 0.95, abs(scroll)));
}

vec3 frameGlow(float style, vec2 p, float t) {
    if (style >= 0.4 && style < 0.5) { // rune stone's cracks
        float n = fbm(p * 5.0 + 3.0);
        float crack = smoothstep(0.03, 0.0, abs(n - 0.5));
        return vec3(0.75, 0.3, 1.0) * crack * (0.7 + 0.3 * sin(t * 0.06 + p.y * 4.0)) * 1.5;
    }
    if (style >= 0.75) { // brass's thread of light
        float scroll = sin(p.x * 26.0 + sin(p.y * 13.0) * 2.0) * sin(p.y * 26.0 + sin(p.x * 11.0) * 2.0);
        float line = smoothstep(0.92, 1.0, abs(scroll));
        float run = 0.5 + 0.5 * sin(p.y * 5.0 - t * 0.08);
        return vec3(1.0, 0.75, 0.45) * line * run * 0.6;
    }
    return vec3(0.0);
}

// ---- 6: the arcade screen's creatures, 8 by 8 (a row a byte) ----
float sprite(int which, int frame, ivec2 px) {
    if (px.x < 0 || px.y < 0 || px.x > 7 || px.y > 7) {
        return 0.0;
    }
    int rows[8];
    if (which == 0) { // a cat's face
        rows = int[8](0x81, 0xC3, 0xFF, 0xDB, 0xFF, 0xE7, 0x7E, frame == 0 ? 0x24 : 0x42);
    } else if (which == 1) { // a jellyfish
        rows = int[8](0x3C, 0x7E, 0xFF, 0xDB, 0xFF, 0x7E, frame == 0 ? 0x55 : 0xAA, frame == 0 ? 0xAA : 0x55);
    } else { // a little star
        rows = int[8](0x18, 0x18, 0x7E, 0xFF, 0x7E, 0x3C, 0x66, 0x42);
    }
    return float((rows[7 - px.y] >> (7 - px.x)) & 1);
}


// distance from a panel's edge (u 0 .. 1, v 0 .. 2)
float edgeOf(vec2 p) {
    return min(min(p.x, 1.0 - p.x), min(p.y, 2.0 - p.y));
}

// how far inside an arch (a doorway's shape with a round top) a point is: > 0 inside, in blocks
float arch(vec2 p, float w) {
    float side = w - abs(p.x - 0.5);
    float top = p.y < 1.5 ? 2.0 : w - length(vec2(p.x - 0.5, (p.y - 1.5) * w / 0.48));
    return min(min(side, top), p.y);
}

// ---- 1: starfall ----
vec3 stars(vec2 p, float t, out float a) {
    vec3 col = mix(vec3(0.12, 0.05, 0.28), vec3(0.02, 0.04, 0.14), clamp(p.y / size.y, 0.0, 1.0));
    col += vec3(0.1, 0.05, 0.16) * fbm(p * 2.5 + vec2(0.0, t * 0.004));
    a = 0.85;
    // stars streaming down it, each a short streak
    for (int layer = 0; layer < 3; layer++) {
        float sc = 6.0 + float(layer) * 5.0;
        float speed = 0.01 + 0.008 * float(layer);
        vec2 q = vec2(p.x * sc, p.y * sc * 0.5 + t * speed * sc);
        vec2 cell = floor(q), f = fract(q);
        float h = hash(cell + float(layer) * 13.0 + seed);
        if (h > 0.8) {
            float x = 0.2 + 0.6 * hash(cell + 2.0);
            float streak = smoothstep(0.06, 0.0, abs(f.x - x)) * smoothstep(0.0, 0.9, f.y) * step(f.y, 0.95);
            float head = smoothstep(0.12, 0.0, length(vec2(f.x - x, (f.y - 0.95) * 0.5)));
            col += mix(vec3(0.6, 0.75, 1.0), vec3(1.0, 0.9, 0.7), hash(cell)) * (streak * 0.5 + head * 1.4) / (1.0 + float(layer) * 0.5);
        }
    }
    // still stars, twinkling
    vec2 q = p * 14.0;
    vec2 cell = floor(q);
    if (hash(cell + seed * 3.0) > 0.86) {
        float d = length(fract(q) - 0.5);
        col += vec3(0.9, 0.95, 1.0) * smoothstep(0.1, 0.0, d) * (0.5 + 0.5 * sin(t * 0.12 + hash(cell) * 30.0));
    }
    return col;
}

void main() {
    float t = GameTime * 24000.0;
    vec3 n = normalize(nrm);
    float shade = n.y > 0.0 ? mix(mix(0.6, 0.8, n.z * n.z / max(n.x * n.x + n.z * n.z, 1e-4)), 1.0, n.y * n.y)
            : mix(mix(0.6, 0.8, n.z * n.z / max(n.x * n.x + n.z * n.z, 1e-4)), 0.5, n.y * n.y);
    float lit = info.r * shade;
    vec3 v = normalize(fromEye);
    vec3 col = vec3(0.0);
    float alpha = 1.0;
    // the hole it fills (by itself: 1 by 2): uv's in blocks from its bottom left; N, where in it as if it were 1 by 2; edgeB,
    // blocks in from its edge
    vec2 S = size;
    bool fill = filled > 0.5;
    vec2 N = uv / S * vec2(1.0, 2.0);
    float edgeB = min(min(uv.x, S.x - uv.x), min(uv.y, S.y - uv.y));

    if (mode == 0) {
        col = frameLit(info.g, uv) * lit + frameGlow(info.g, uv, t);
        if (info.g >= 0.75 || info.g < 0.1) {
            col += vec3(0.35) * glint(n, v, 24.0) * lit;
        }
    } else if (mode == 1) {
        float wob = 0.015 * sin(N.y * 9.0 + t * 0.05);
        float in_ = fill ? edgeB + 0.2 : arch(N + vec2(wob, 0.0), 0.46 * (1.0 - open * 0.5));
        if (in_ < -0.12) {
            discard;
        }
        float a;
        col = stars(uv, t, a);
        // its edge: a glow of starlight, sparking as it opens
        float rim = smoothstep(0.0, -0.12, in_);
        col = mix(col, vec3(0.55, 0.65, 1.0) * 1.4, smoothstep(0.05, -0.01, in_));
        alpha = in_ > 0.0 ? a * (1.0 - open) : (1.0 - rim) * 0.8 * (1.0 - open * 0.7);
        if (open > 0.0) {
            float spark = step(1.0 - open * 0.6, hash(floor(uv * 40.0) + floor(t / 2.0)));
            col += vec3(1.0, 0.9, 0.7) * spark * 2.0;
            alpha = max(alpha, spark * (1.0 - open) * 1.5);
        }
        if (alpha < 0.01) {
            discard;
        }
    } else if (mode == 2) {
        // the tear: widest in its middle, pointed at its ends, jagged, its middle line wandering
        float k = clamp(N.y / 2.0, 0.0, 1.0);
        float mid = 0.5 + 0.06 * sin(k * 11.0 + seed) + 0.03 * sin(k * 27.0 - seed);
        float w = 0.4 * pow(max(sin(k * 3.14159), 0.0), 0.65) * (1.0 + 0.3 * (noise(vec2(k * 14.0, t * 0.03)) - 0.5)) * (1.0 + open * 0.25) * (fill ? 1.15 : 1.0);
        float d = abs(N.x - mid) - w; // (< 0 inside)
        if (d > 0.12 && !fill) {
            discard;
        }
        vec2 c = vec2(N.x - mid, N.y - 1.0);
        float r = length(c * vec2(1.0, 0.5));
        float ang = atan(c.y, c.x);
        float swirl = fbm(vec2(ang * 1.6 + r * 6.0 - t * 0.035, r * 4.0 - t * 0.02) + seed);
        col = mix(vec3(0.14, 0.02, 0.3), vec3(0.78, 0.22, 0.98), swirl);
        col = mix(col, vec3(0.2, 0.85, 1.0), smoothstep(0.62, 0.9, swirl) * 0.7);
        col += vec3(1.0, 0.9, 1.0) * smoothstep(0.1, 0.0, r) * 0.7;
        vec2 q = vec2(ang / TAU * 24.0, r * 10.0 + t * 0.02);
        if (hash(floor(q) + seed) > 0.93) {
            col += vec3(1.0, 0.85, 1.0) * smoothstep(0.12, 0.0, length(fract(q) - 0.5)) * 0.6;
        }
        float inner = 1.0 - open;
        float crackle = 0.5 + 0.5 * noise(vec2(N.y * 30.0, t * 0.4));
        float edge = smoothstep(0.035, 0.0, abs(d));
        float halo = d > 0.0 ? smoothstep(0.12, 0.0, d) : 0.0;
        if (d < 0.0) {
            alpha = 0.95 * inner;
            col = mix(col, vec3(1.0, 0.8, 1.0) * 2.0, edge);
            alpha = max(alpha, edge * (0.6 + 0.4 * crackle) * (1.0 - open * 0.6));
            if (fill) {
                // (in a hole: the air round the tear rippling, faintly purple)
                float rip = fbm(vec2(N.x * 4.0 + 0.3 * sin(N.y * 6.0 + t * 0.03), N.y * 3.0 - t * 0.01) + seed);
                vec3 hc = mix(vec3(0.2, 0.06, 0.38), vec3(0.62, 0.3, 0.92), rip);
                col = mix(hc, col, clamp(alpha * 1.6, 0.0, 1.0));
                alpha = max(alpha, (0.4 + 0.25 * rip) * (1.0 - open));
            }
        } else {
            col = vec3(0.85, 0.4, 1.0) * (1.0 + crackle);
            alpha = halo * 0.6 * (1.0 - open * 0.6);
            alpha = max(alpha, edge * (0.6 + 0.4 * crackle) * (1.0 - open * 0.6));
            if (fill) {
                // (in a hole: the air round the tear rippling, faintly purple)
                float rip = fbm(vec2(N.x * 4.0 + 0.3 * sin(N.y * 6.0 + t * 0.03), N.y * 3.0 - t * 0.01) + seed);
                vec3 hc = mix(vec3(0.2, 0.06, 0.38), vec3(0.62, 0.3, 0.92), rip);
                col = mix(hc, col, clamp(alpha * 1.6, 0.0, 1.0));
                alpha = max(alpha, (0.2 + 0.2 * rip) * (1.0 - open));
            }
        }
        if (alpha < 0.01) {
            discard;
        }
    } else if (mode == 3) {
        vec2 p = uv * vec2(7.0, 7.0);
        p.x *= 1.1547;
        vec2 h = vec2(p.x, p.y + 0.5 * mod(floor(p.x), 2.0));
        vec2 cellId = floor(h);
        vec2 f = fract(h) - 0.5;
        float edge = max(abs(f.x) * 1.5 + abs(f.y) * 0.866, abs(f.y) * 1.732);
        float line = smoothstep(0.78, 0.9, edge);
        float wave = 0.5 + 0.5 * sin(uv.y * 6.0 - t * 0.12 + uv.x * 3.0);
        float flare = step(0.92, hash(cellId + floor(t / 9.0))) * (1.0 - edge);
        float band = smoothstep(0.12, 0.0, abs(fract(N.y * 0.5 - t * 0.004) * 2.4 - 1.2));
        float flick = 0.85 + 0.15 * noise(vec2(t * 0.2, seed));
        vec3 tint = vec3(info.g, info.b, 1.0);
        col = tint * (0.35 + 1.4 * line + 0.35 * wave + 1.2 * flare + 0.8 * band) * flick;
        float side = min(N.x, 1.0 - N.x);
        float arc = smoothstep(0.02, 0.0, abs(side - 0.05 * noise(vec2(uv.y * 20.0, t * 0.5)))) * step(0.6, noise(vec2(uv.y * 3.0, t * 0.3)));
        col += vec3(0.8, 0.95, 1.0) * arc * 2.0;
        alpha = (0.26 + 0.55 * line + 0.12 * wave + 0.4 * flare + 0.25 * band + arc) * (1.0 - open);
        if (!fill) {
            alpha *= smoothstep(0.0, 0.15, uv.y) * smoothstep(2.0, 1.85, uv.y); // (fading out top and bottom: held between its crystals)
        }
        alpha *= 0.75 + 0.25 * pow(1.0 - abs(dot(v, n)), 2.0);
        if (alpha < 0.01) {
            discard;
        }
        alpha = min(alpha, 1.0);
    } else if (mode == 4) {
        float fall = t * 0.09;
        float wav = 0.03 * sin(uv.y * 7.0 + fall * 0.5) + 0.02 * sin(uv.y * 17.0 - fall);
        float width = 0.42 - 0.12 * smoothstep(1.4, 2.0, uv.y); // (narrower up near its spring)
        float side = fill ? edgeB + 0.1 : width - abs(uv.x - 0.5 + wav);
        if (side < 0.0) {
            discard;
        }
        float streak = noise(vec2(uv.x * 16.0 + seed, uv.y * 2.2 + fall)) * 0.6 + noise(vec2(uv.x * 40.0, uv.y * 5.0 + fall * 1.7)) * 0.4;
        col = mix(vec3(0.14, 0.36, 0.6), vec3(0.6, 0.82, 0.96), smoothstep(0.45, 0.85, streak));
        float glints = step(0.985, hash(floor(vec2(uv.x * 30.0, uv.y * 8.0 + fall * 2.0))));
        float foam = smoothstep(0.35, 0.0, uv.y) * (0.6 + 0.4 * noise(vec2(uv.x * 20.0, t * 0.15)));
        col = mix(col, vec3(0.95, 0.97, 1.0), foam);
        col *= max(lit, 0.25);
        col += vec3(1.0) * glints * 0.8 * max(lit, 0.3);
        alpha = (0.55 + 0.25 * streak + 0.2 * foam) * smoothstep(0.0, 0.06, side) * (fill ? 1.0 : smoothstep(2.0, 1.9, uv.y));
        if (uv.y > S.y * (1.0 - open) + 0.02 * noise(vec2(uv.x * 12.0, t))) {
            discard;
        }
    } else if (mode == 5) {
        float bass = info.g, loud = info.b;
        float step_ = floor(t / (loud > 0.05 ? 5.0 : 18.0));
        vec3 c = hue(hash(vec2(seed, step_)) + t * 0.0015);
        float wave = 0.5 + 0.5 * sin(t * 0.08 + seed * 1.7);
        float glow = 0.4 + 0.6 * (loud > 0.05 ? bass * step(0.3, hash(vec2(seed, step_ + 1.0))) + loud * 0.4 : wave);
        vec2 f = uv;
        float bevel = smoothstep(0.0, 0.12, min(min(f.x, 1.0 - f.x), min(f.y, 1.0 - f.y)));
        col = c * (0.3 + 1.3 * glow) * (0.7 + 0.3 * bevel);
        col += vec3(1.0) * smoothstep(0.18, 0.0, length(f - vec2(0.28, 0.75))) * 0.45;
        col += vec3(0.5) * glint(n, v, 30.0);
        col = mix(col, vec3(0.85, 0.88, 0.95) * lit, smoothstep(0.06, 0.0, min(min(f.x, 1.0 - f.x), min(f.y, 1.0 - f.y)))); // (its silvered edges)
    } else if (mode == 6) {
        // the hologram: a little game, in pixels, hanging in the air
        ivec2 px = ivec2(floor(N * vec2(24.0, 24.0)));
        float hp = hash(vec2(px) + seed);
        // (its pixelly edge, and falling apart as it opens)
        float e = edgeOf((vec2(px) + 0.5) / 24.0);
        if (!fill && e < 0.02 + 0.05 * hp || hp < open * 1.15 - 0.1) {
            discard;
        }
        col = vec3(0.02, 0.05, 0.12);
        int frame_ = int(mod(floor(t / 10.0), 2.0));
        float bob = floor(2.0 * sin(t * 0.05));
        for (int i = 0; i < 3; i++) {
            ivec2 at = ivec2(2 + i * 7, 30 - i * 9 + int(bob) * (i == 1 ? -1 : 1));
            float on = sprite(i, frame_, px - at);
            col = mix(col, i == 0 ? vec3(1.0, 0.6, 0.2) : i == 1 ? vec3(0.4, 0.9, 1.0) : vec3(1.0, 0.95, 0.4), on);
        }
        if (px.y >= 44 && px.y <= 45 && px.x >= 2 && px.x < 2 + int(mod(t / 7.0, 20.0))) col = vec3(0.3, 1.0, 0.4);
        if (px.y <= 2) col = vec3(0.15, 0.1, 0.45) * (0.6 + 0.4 * float((px.x + int(t / 6.0)) % 4 < 2));
        float s = since / 25.0;
        if (s < 1.0) {
            col = mix(col, hue(N.y * 0.5 - s), smoothstep(0.3, 0.0, abs(N.y / 2.0 - s)) * 0.9);
        }
        if (info.g > 0.5 && px.y >= 40 && px.y <= 46 && px.x >= 9 && px.x <= 14) { // (locked: a little red padlock)
            bool body = px.y <= 43;
            bool shackle = !body && (px.x == 10 || px.x == 13 || px.y == 46);
            if (body || shackle) col = vec3(1.0, 0.15, 0.15);
        }
        col *= 0.8 + 0.2 * step(0.5, fract(N.y * 48.0 - t * 0.05)); // (scan lines rolling)
        col *= 0.9 + 0.1 * noise(vec2(t * 0.5, 1.0)); // (flicker)
        col += vec3(0.1, 0.25, 0.5) * 0.3;
        alpha = 0.88 - 0.1 * step(0.97, noise(vec2(N.y * 3.0, t * 0.7)));
    } else if (mode == 7) {
        
        float r = length(uv);
        float a = atan(uv.y, uv.x);
        float ring = 1.34;
        if (r > 1.47) {
            discard; // (a ring hanging in the air: nothing round it)
        }
        if (r > ring) {
            col = frameLit(0.0, uv * 0.7) * 0.85;
            float bolt = smoothstep(0.05, 0.03, length(vec2(r - ring - 0.08, (fract(a / TAU * 12.0) - 0.5) * r * TAU / 12.0)));
            col = mix(col, vec3(0.75), bolt);
            col *= 0.75 + 0.25 * smoothstep(ring, ring + 0.06, r);
            col *= lit;
            col += vec3(0.3) * glint(n, v, 20.0) * lit;
            // lights round the ring: steady, chasing round while it turns
            float k = fract(a / TAU * 16.0);
            float led = smoothstep(0.04, 0.02, length(vec2(r - ring - 0.2, (k - 0.5) * r * TAU / 16.0)));
            float on = info.g > 0.5 ? step(0.5, fract(a / TAU * 2.0 - t * 0.03)) : 0.8;
            col += mix(vec3(0.2, 0.8, 1.0), vec3(1.0, 0.55, 0.1), info.g) * led * (0.3 + 1.4 * on);
        } else {
            float turn = open * 1.15;
            float hole = open * 1.3;
            float best = -1.0;
            int idx = 0;
            for (int i = 0; i < 8; i++) {
                float ang = float(i) / 8.0 * TAU + turn;
                float d = dot(uv, vec2(cos(ang), sin(ang)));
                if (d > best) {
                    best = d;
                    idx = i;
                }
            }
            if (best < hole * 0.92 && r < hole) {
                discard;
            }
            float ang = float(idx) / 8.0 * TAU + turn;
            vec2 along = vec2(-sin(ang), cos(ang));
            float shadeB = 0.55 + 0.25 * hash(vec2(float(idx), 3.0)) + 0.2 * dot(uv, along) / ring;
            col = mix(vec3(0.2, 0.22, 0.26), vec3(0.45, 0.48, 0.54), shadeB);
            col *= 0.9 + 0.1 * noise(vec2(dot(uv, along) * 40.0, float(idx))); // (brushed)
            float seam = fract((a - turn) / TAU * 8.0 + r * 0.55);
            col *= 0.6 + 0.4 * smoothstep(0.0, 0.05, seam);
            col *= 0.8 + 0.2 * smoothstep(ring - 0.06, ring - 0.2, r);
            col *= lit;
            col += vec3(0.4) * pow(max(0.0, sin(dot(uv, along) * 3.0 + float(idx) - dot(v, vec3(1.0, 0.5, 0.0)) * 4.0)), 12.0) * lit; // (a sheen across each blade)
            if (open < 0.03) { // (its hub, shut)
                col = mix(col, vec3(0.55, 0.57, 0.6) * lit, smoothstep(0.14, 0.12, r));
                col = mix(col, vec3(1.0, 0.45, 0.1), smoothstep(0.05, 0.03, r));
            }
        }
    
    } else if (mode == 8) {
        
        vec2 p = uv;
        float seam = abs(p.y - p.x) / 1.41421;
        vec2 plate = fract(p * vec2(1.333, 1.333));
        col = vec3(0.34, 0.35, 0.37) * (0.85 + 0.15 * noise(p * vec2(2.0, 40.0)));
        col *= 0.85 + 0.15 * fbm(p * 3.0 + seed); // (wear)
        float scratch = smoothstep(0.01, 0.0, abs(fract(p.x * 1.7 + p.y * 0.3 + hash(floor(p * 2.0)) ) - 0.5)) * step(0.7, noise(p * 4.0));
        col += vec3(0.12) * scratch;
        float joint = smoothstep(0.02, 0.0, min(plate.x, plate.y));
        col *= 1.0 - 0.45 * joint;
        vec2 rv = fract(p * 1.333 + 0.5) - 0.5;
        float bolt = smoothstep(0.07, 0.05, length(abs(rv) - 0.42));
        col = mix(col, vec3(0.6) * (0.8 + 0.4 * smoothstep(0.07, 0.0, length(abs(rv) - 0.42 + 0.02))), bolt);
        if (seam < 0.32) {
            float band = step(0.5, fract((p.x + p.y) * 2.2));
            col = mix(vec3(0.95, 0.72, 0.06), vec3(0.08), band) * (0.85 + 0.15 * noise(p * 30.0)) * (0.8 + 0.2 * fbm(p * 6.0));
            col *= 0.75 + 0.25 * smoothstep(0.32, 0.28, seam);
        }
        col *= smoothstep(0.0, 0.05, seam) * 0.6 + 0.4;
        col *= lit;
        col += vec3(0.25) * glint(n, v, 18.0) * lit;
        // where it's sliding out of the doorway: burning away into the air, glowing
        float out_ = info.b * 3.0;
        if (open > 0.001) {
            if (out_ < 0.05 * hash(floor(uv * 24.0))) {
                discard;
            }
            col += vec3(1.0, 0.45, 0.1) * smoothstep(0.18, 0.0, out_) * 1.8;
        }
    
    } else if (mode == 9) {
        // wind: long pale streaks rushing down it, a blue-white haze, mist rolling at its foot
        float flow = t * 0.15;
        float s1 = noise(vec2(uv.x * 12.0 + seed, uv.y * 0.7 + flow));
        float s2 = noise(vec2(uv.x * 31.0 - seed, uv.y * 1.3 + flow * 1.7));
        float streak = smoothstep(0.5, 0.9, s1 * 0.55 + s2 * 0.45);
        float mist = smoothstep(0.7, 0.0, uv.y) * smoothstep(0.25, 0.75, fbm(vec2(uv.x * 3.0 - t * 0.01, uv.y * 2.5 + t * 0.006)));
        float shimmer = 0.5 + 0.5 * sin(uv.y * 14.0 + flow * 3.0 + uv.x * 4.0);
        col = mix(vec3(0.62, 0.8, 0.95), vec3(1.0), streak * 0.8 + mist * 0.6) * max(lit, 0.45);
        alpha = ((fill ? 0.3 : 0.16) + 0.08 * shimmer + 0.5 * streak + 0.55 * mist) * (1.0 - open);
        if (!fill) {
            alpha *= smoothstep(0.0, 0.12, min(uv.x, 1.0 - uv.x)) * smoothstep(2.0, 1.75, uv.y);
        }
        if (alpha < 0.01) {
            discard;
        }
    } else if (mode == 10) {
        vec3 c = dye(int(seed + 0.5));
        float in_ = fill ? edgeB + 0.2 : arch(N, 0.47);
        if (in_ < -0.1) {
            discard;
        }
        vec2 cc = N - vec2(0.5, 1.0);
        float r = length(cc * vec2(1.0, 0.55));
        float ang = atan(cc.y, cc.x);
        float swirl = fbm(vec2(ang * 2.0 - r * 6.0 + t * 0.03, r * 5.0 - t * 0.02) + seed);
        col = c * (0.4 + 1.2 * swirl) + vec3(1.0) * smoothstep(0.12, 0.0, r) * 0.6;
        // runes turning round it
        vec2 rq = vec2((ang + t * 0.004) / TAU * 18.0, r * 6.0);
        vec2 cell = floor(rq), f = fract(rq) - 0.5;
        float h = hash(cell + 4.0);
        float rune = 0.0;
        if (h > 0.55) {
            vec2 dir = h > 0.8 ? vec2(1.0, 0.0) : normalize(vec2(1.0, 1.0));
            rune = smoothstep(0.08, 0.0, abs(dot(f, vec2(-dir.y, dir.x)))) * step(abs(dot(f, dir)), 0.3);
        }
        col += vec3(1.0) * rune * 0.8;
        float rim = smoothstep(0.04, -0.01, in_);
        col = mix(col, c * 2.0 + 0.3, rim);
        alpha = in_ > 0.0 ? 0.9 : smoothstep(-0.1, 0.0, in_) * 0.8;
        // opening: parting from its middle, leaving its glowing edge
        float gap = open * 1.25;
        if (in_ > 0.04 && r < gap) {
            discard;
        }
        col += c * smoothstep(0.08, 0.0, abs(r - gap)) * 1.5 * step(0.001, open);
    } else if (mode == 11) {
        // a wispy, shimmering edge round the hole (uv: 0 .. 1 across, 0 .. 2 up; the hole inset by 0.1)
        vec2 p = uv;
        float d = edgeOf(p) - 0.1; // (< 0 outside the hole)
        if (d > 0.02) {
            discard;
        }
        float wisp = fbm(vec2(p.x * 6.0 + p.y * 2.0, p.y * 6.0 - t * 0.02) + seed);
        float glow = smoothstep(-0.1 * (0.6 + wisp), 0.0, d);
        col = mix(vec3(0.55, 0.4, 0.95), vec3(1.0, 0.95, 0.85), smoothstep(-0.03, 0.02, d));
        alpha = glow * (0.5 + 0.5 * wisp);
        if (alpha < 0.01) {
            discard;
        }
    } else if (mode == 12) {
        
        float y = uv.y * 5.0;
        float cell = floor(y);
        float f = fract(y) - 0.5;
        float side = mod(cell, 2.0) < 1.0 ? -1.0 : 1.0;
        vec2 lp = vec2((uv.x - 0.5) * 2.0 - side * 0.25, f);
        float leaf = smoothstep(0.02, 0.0, length(lp * vec2(1.4, 2.2)) - 0.55);
        float stem = smoothstep(0.12, 0.05, abs(uv.x - 0.5));
        float berry = 0.0;
        if (hash(vec2(cell, seed)) > 0.6) {
            berry = smoothstep(0.2, 0.1, length(vec2((uv.x - 0.5 + side * 0.3) * 2.0, f * 2.0 + 0.4)));
        }
        if (max(max(leaf, stem), berry) < 0.5) {
            discard;
        }
        col = mix(vec3(0.12, 0.36, 0.1), vec3(0.3, 0.62, 0.18), hash(vec2(cell, seed + 1.0))) * info.r;
        col *= 0.75 + 0.25 * smoothstep(-0.5, 0.5, lp.y);
        col += vec3(0.15, 0.6, 0.35) * smoothstep(0.08, 0.0, abs(lp.x)) * leaf * 0.6;
        col = mix(col, vec3(1.0, 0.72, 0.25) * (1.1 + 0.3 * sin(t * 0.1 + cell)), berry);
    
    } else if (mode == 13) {
        
        vec3 c = hue(info.b);
        float hot = smoothstep(0.7, 0.0, length(uv - 0.5) * 1.4);
        col = mix(c * 0.15 * lit, mix(c, vec3(1.0), hot * 0.6) * 1.7, info.g);
    
    } else if (mode == 14) {
        // a cat's shape: its head (round, two ears) on a rounded body
        vec2 head = N - vec2(0.5, 1.5);
        float dh = 0.36 - length(head * vec2(1.0, 1.15));
        float ears = -1.0;
        for (int i = 0; i < 2; i++) {
            float sx = i == 0 ? -1.0 : 1.0;
            vec2 e = N - vec2(0.5 + sx * 0.24, 1.86);
            float tri = min(0.12 - abs(e.x) * 1.2 - e.y * 0.55, e.y + 0.16); // (a little triangle, pointing up)
            ears = max(ears, tri);
        }
        vec2 bq = vec2(abs(N.x - 0.5), max(N.y - 1.05, 0.0)); // (its shoulders rounded off)
        float body = min(0.36 - length(vec2(bq.x, bq.y * 1.2)), N.y);
        body = max(body, min(min(0.3 - abs(N.x - 0.5), N.y), 1.2 - N.y));
        float catIn = max(max(dh, ears), body);
        float in_ = fill ? edgeB + 0.2 : catIn;
        if (in_ < -0.08) {
            discard;
        }
        float k = N.y / 2.0;
        col = mix(vec3(0.95, 0.45, 0.75), vec3(0.55, 0.35, 1.0), k) * (0.8 + 0.3 * fbm(N * 3.0 + t * 0.004));
        // paw prints drifting up it
        vec2 q = vec2(uv.x * 3.0, uv.y * 3.0 - t * 0.008);
        vec2 cell = floor(q), f = fract(q) - 0.5;
        if (hash(cell + 9.0) > 0.45) {
            f.x += (hash(cell) - 0.5) * 0.3;
            float pad = smoothstep(0.02, 0.0, length(f * vec2(1.0, 1.25) + vec2(0.0, 0.08)) - 0.13);
            float toes = 0.0;
            for (int i = 0; i < 4; i++) {
                float a = -0.95 + float(i) * 0.63;
                toes = max(toes, smoothstep(0.02, 0.0, length(f - vec2(sin(a) * 0.2, 0.1 + cos(a) * 0.1)) - 0.055));
            }
            col += vec3(1.0, 0.9, 1.0) * max(pad, toes) * 0.7;
        }
        // eyes, blinking now and then
        float blink = step(0.06, fract(t / 90.0 + seed * 0.1));
        for (int i = 0; i < 2; i++) {
            vec2 e = (N - vec2(0.5 + (i == 0 ? -0.13 : 0.13), 1.55)) * vec2(1.0, blink > 0.5 ? 1.0 : 6.0);
            col = mix(col, vec3(1.0, 0.95, 0.5) * 1.6, smoothstep(0.065, 0.05, length(e)));
            col = mix(col, vec3(0.1, 0.05, 0.15), smoothstep(0.03, 0.02, length(e * vec2(1.8, 1.0))) * blink);
        }
        if (fill && catIn < 0.0) {
            col *= 0.55; // (in a hole: the cat's shape lit up in it)
        }
        float rim = fill ? smoothstep(0.025, 0.0, abs(catIn)) : smoothstep(0.03, -0.01, in_);
        col = mix(col, vec3(1.0, 0.85, 1.0) * 1.6, rim);
        alpha = (in_ > 0.0 ? 0.85 : smoothstep(-0.08, 0.0, in_) * 0.7) * (1.0 - open);
        if (alpha < 0.01) {
            discard;
        }
    } else if (mode == 15) {
        float r = length(uv);
        if (r > 1.0) {
            discard;
        }
        float ring = 0.5 + 0.5 * sin(r * 22.0 - t * 0.25);
        col = mix(vec3(0.3, 0.6, 0.9), vec3(0.85, 0.97, 1.0), ring * (1.0 - r)) + vec3(1.0) * smoothstep(0.25, 0.0, r) * 0.6;
        alpha = smoothstep(1.0, 0.6, r) * (0.5 + 0.4 * ring) * (1.0 - open);
        if (alpha < 0.01) {
            discard;
        }
    } else if (mode == 16) {
        float fade = 1.0 - clamp(uv.x, 0.0, 1.0);
        col = mix(hue(info.b), vec3(1.0), fade * fade * 0.6) * 1.5;
        alpha = fade * fade * info.g * (0.75 + 0.25 * sin(t * 0.08 + uv.y * 3.0));
        if (alpha < 0.01) {
            discard;
        }
    }
    if (mode == 17 || mode == 18) {
        // a faint haze filling a hole round something (g: how strong, b: its colour's hue); 18: round an iris's ring (uv 0 .. 3)
        if (mode == 18 && length(uv - vec2(1.5)) < 1.42) {
            discard;
        }
        float f = fbm(vec2(uv.x * 1.5 + t * 0.004, uv.y * 1.5 - t * 0.006) + seed);
        vec3 c = hue(info.b);
        col = mix(c * 0.5, c * 1.2 + 0.2, f);
        vec2 q = uv * 6.0 + vec2(0.0, -t * 0.01);
        float sp = step(0.93, hash(floor(q) + seed)) * smoothstep(0.15, 0.0, length(fract(q) - 0.5)) * (0.5 + 0.5 * sin(t * 0.15 + hash(floor(q)) * 40.0));
        col += vec3(1.0) * sp;
        alpha = (0.1 + 0.15 * f + sp * 0.8) * info.g * (mode == 18 ? 1.0 : 1.0 - open);
        if (mode == 18) {
            alpha *= smoothstep(1.42, 1.6, length(uv - vec2(1.5)));
        }
        if (alpha < 0.005) {
            discard;
        }
    }
    fragColor = vec4(col, alpha * info.a);
}
