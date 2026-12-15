#version 150

// Shadered+'s doors, one look each (mode):
//  0 frame       - g picks it: steel (plates, rivets), hazard steel (stripes), stone, rune stone (glowing cracks), wood
//                  (planks, grain), brass (engraved scrolls, a thread of light through them)
//  1 starfall    - a night of drifting, twinkling stars, constellations; a shooting star across it each time it opens
//  2 rift        - a swirling surface full of specks of light that tears open from its middle, edges crackling
//  3 energy      - a shimmering field of hexagons, cells flaring, a scan band rolling up it; gone when it opens
//  4 waterfall   - a sheet of falling water, glinting, foaming at its foot; opened, the last of it falls away
//  5 disco       - glass tiles changing to the music (g bass, b how loud), glinting, sparkling
//  6 arcade      - a little screen: pixel creatures dancing, scan lines, a glow round it; a rainbow sweep as it opens
//  7 iris        - round blades turning open like a camera's shutter; lights round its ring, chasing while it moves (g)
//  8 blast       - heavy worn plating, bolts, hazard stripes along where its halves meet
//  9 airlock     - a half of a sliding door (b: 0 left, 1 right): ribbed plating, a round window, interlocking teeth
//                  where the halves meet, a status strip (g: red .. green)
// 10 portal      - dark stone, veins of light moving in it, glowing runes in its dye's colour (seed: the dye)
// 11 glass       - a wooden frame and bars round dark glass, a glint across it
// 12 vine        - a hanging strand of leaves and glowing berries
// 13 light       - a glowing lamp (g: how lit, b: its colour's hue)
// 14 paw         - a little brass plaque with a paw print on it

uniform float GameTime;

in vec2 uv;
in vec4 info;
in vec3 fromEye;
in vec3 nrm;
flat in int mode;
flat in float seed;
flat in float open;
flat in float since;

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

// ---- 1: starfall ----
vec3 starfall(vec2 p, float t) {
    vec3 col = mix(vec3(0.14, 0.05, 0.26), vec3(0.02, 0.03, 0.1), clamp(p.y * 0.5, 0.0, 1.0));
    col += vec3(0.1, 0.05, 0.16) * fbm(p * 2.5 + vec2(t * 0.002, 0.0));
    col += vec3(0.03, 0.12, 0.12) * smoothstep(0.5, 0.9, fbm(p * vec2(1.5, 4.0) - vec2(0.0, t * 0.003))); // (a faint aurora)
    for (int layer = 0; layer < 2; layer++) {
        float sc = layer == 0 ? 9.0 : 16.0;
        vec2 q = (p + vec2(t * (layer == 0 ? 0.0015 : 0.003), -t * 0.001)) * sc;
        vec2 cell = floor(q), f = fract(q) - 0.5;
        float h = hash(cell + float(layer) * 17.0 + seed);
        if (h > 0.72) {
            vec2 o = vec2(hash(cell + 3.1), hash(cell + 7.7)) - 0.5;
            vec2 d2 = f - o * 0.6;
            float d = length(d2);
            float tw = 0.6 + 0.4 * sin(t * (0.05 + h * 0.1) + h * 40.0);
            float b = smoothstep(0.08, 0.0, d) * tw + smoothstep(0.3, 0.0, d) * 0.15 * tw;
            if (h > 0.96 && layer == 0) { // (a bright one, with a cross of light)
                b += (smoothstep(0.02, 0.0, abs(d2.x)) + smoothstep(0.02, 0.0, abs(d2.y))) * smoothstep(0.45, 0.0, d) * tw;
            }
            col += mix(vec3(0.7, 0.8, 1.0), vec3(1.0, 0.85, 0.6), hash(cell + 1.3)) * b * (layer == 0 ? 1.0 : 0.6);
        }
    }
    // a constellation: five stars joined by faint lines, turning slowly
    vec2 c0 = vec2(0.5, 1.25);
    float ang = t * 0.0008 + seed;
    vec2 prev = vec2(0.0);
    for (int i = 0; i < 5; i++) {
        float a = ang + float(i) * 1.3 + hash(vec2(float(i), seed)) * 0.6;
        vec2 s = c0 + vec2(cos(a), sin(a) * 1.4) * (0.16 + 0.12 * hash(vec2(seed, float(i))));
        col += vec3(0.85, 0.9, 1.0) * smoothstep(0.025, 0.0, length(p - s)) * 1.2;
        if (i > 0) {
            vec2 ab = s - prev, ap = p - prev;
            float k = clamp(dot(ap, ab) / dot(ab, ab), 0.0, 1.0);
            col += vec3(0.4, 0.55, 0.9) * smoothstep(0.006, 0.0, length(ap - ab * k)) * 0.45;
        }
        prev = s;
    }
    // the shooting star: from the top corner down across it, in the first second and a half after it opens
    float s = since / 30.0;
    if (s < 1.4) {
        vec2 head = mix(vec2(1.15, 2.2), vec2(-0.2, 0.35), s);
        vec2 dir = normalize(vec2(-1.35, -1.85));
        vec2 rel = p - head;
        float along = dot(rel, -dir), across = abs(dot(rel, vec2(-dir.y, dir.x)));
        if (along > 0.0 && along < 0.9) {
            float fade = (1.0 - along / 0.9);
            col += mix(vec3(0.6, 0.8, 1.0), vec3(1.0), fade) * smoothstep(0.02 * fade + 0.004, 0.0, across) * fade * 1.6;
        }
        col += vec3(1.0) * smoothstep(0.06, 0.0, length(rel)) * 1.3;
    }
    return col;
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

void main() {
    float t = GameTime * 24000.0;
    vec3 n = normalize(nrm);
    // shaded the way blocks are: full from above, less on the sides (east-west less than north-south), half underneath
    float shade = n.y > 0.0 ? mix(mix(0.6, 0.8, n.z * n.z / max(n.x * n.x + n.z * n.z, 1e-4)), 1.0, n.y * n.y)
            : mix(mix(0.6, 0.8, n.z * n.z / max(n.x * n.x + n.z * n.z, 1e-4)), 0.5, n.y * n.y);
    float lit = info.r * shade;
    vec3 v = normalize(fromEye);
    vec3 col = vec3(0.0);
    float alpha = 1.0;

    if (mode == 0) {
        col = frameLit(info.g, uv) * lit + frameGlow(info.g, uv, t);
        if (info.g >= 0.75 || info.g < 0.1) {
            col += vec3(0.35) * glint(n, v, 24.0) * lit; // (metal catches the light)
        }
    } else if (mode == 1) {
        col = starfall(uv, t);
        float edge = edgeOf(uv);
        if (edge < 0.085) {
            col = frameLit(0.6, uv) * lit;
        } else if (edge < 0.105) {
            col = vec3(0.75, 0.78, 0.86) * (0.4 + 0.6 * lit) + vec3(0.2, 0.25, 0.4) * (0.5 + 0.5 * sin(t * 0.05 + uv.y * 3.0));
        }
    } else if (mode == 2) {
        vec2 c = uv - vec2(0.5, 1.0);
        float r = length(c * vec2(1.0, 0.55));
        float a = atan(c.y, c.x);
        float swirl = fbm(vec2(a * 1.6 + r * 5.0 - t * 0.03, r * 4.0 - t * 0.02) + seed);
        col = mix(vec3(0.16, 0.02, 0.3), vec3(0.75, 0.2, 0.95), swirl);
        col = mix(col, vec3(0.2, 0.85, 1.0), smoothstep(0.62, 0.9, swirl) * 0.7);
        col += vec3(1.0, 0.9, 1.0) * smoothstep(0.12, 0.0, r) * 0.6;
        // specks of light, drawn round into the middle
        vec2 q = vec2(a / TAU * 24.0, r * 10.0 + t * 0.02);
        vec2 cell = floor(q);
        if (hash(cell + seed) > 0.85) {
            col += vec3(1.0, 0.85, 1.0) * smoothstep(0.18, 0.0, length(fract(q) - 0.5)) * (0.6 + 0.4 * sin(t * 0.2 + cell.x));
        }
        // glowing where it meets its frame
        col += vec3(0.85, 0.4, 1.0) * smoothstep(0.08, 0.0, min(uv.x, 1.0 - uv.x)) * 0.8;
        alpha = 0.94;
        if (open > 0.0) {
            float h = 1.0 - pow(clamp(abs(uv.y - 1.0), 0.0, 1.0), 2.0) * (1.0 - open);
            float w = open * 0.62 * h * (1.0 + 0.35 * (noise(vec2(uv.y * 9.0, t * 0.05)) - 0.5));
            float d = abs(uv.x - 0.5) - w;
            if (d < 0.0) {
                discard;
            }
            float crackle = 0.5 + 0.5 * noise(vec2(uv.y * 30.0, t * 0.4));
            col += vec3(1.0, 0.75, 1.0) * smoothstep(0.07, 0.0, d) * (1.5 + crackle);
            alpha *= 1.0 - smoothstep(0.85, 1.0, open);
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
        float band = smoothstep(0.12, 0.0, abs(fract(uv.y * 0.5 - t * 0.004) * 2.4 - 1.2)); // (a scan band rolling up it)
        float flick = 0.85 + 0.15 * noise(vec2(t * 0.2, seed));
        vec3 tint = vec3(info.g, info.b, 1.0);
        col = tint * (0.35 + 1.4 * line + 0.35 * wave + 1.2 * flare + 0.8 * band) * flick;
        // arcs crackling off its sides
        float side = min(uv.x, 1.0 - uv.x);
        float arc = smoothstep(0.02, 0.0, abs(side - 0.05 * noise(vec2(uv.y * 20.0, t * 0.5)))) * step(0.6, noise(vec2(uv.y * 3.0, t * 0.3)));
        col += vec3(0.8, 0.95, 1.0) * arc * 2.0;
        alpha = (0.26 + 0.55 * line + 0.12 * wave + 0.4 * flare + 0.25 * band + arc) * (1.0 - open);
        alpha *= 0.75 + 0.25 * pow(1.0 - abs(dot(v, n)), 2.0);
        if (alpha < 0.01) {
            discard;
        }
        alpha = min(alpha, 1.0);
    } else if (mode == 4) {
        float fall = t * 0.09;
        float streak = noise(vec2(uv.x * 16.0 + seed, uv.y * 2.2 + fall)) * 0.6 + noise(vec2(uv.x * 40.0, uv.y * 5.0 + fall * 1.7)) * 0.4;
        col = mix(vec3(0.14, 0.36, 0.6), vec3(0.6, 0.82, 0.96), smoothstep(0.45, 0.85, streak));
        float glints = step(0.985, hash(floor(vec2(uv.x * 30.0, uv.y * 8.0 + fall * 2.0))));
        float foam = smoothstep(0.35, 0.0, uv.y) * (0.6 + 0.4 * noise(vec2(uv.x * 20.0, t * 0.15)));
        col = mix(col, vec3(0.95, 0.97, 1.0), foam);
        col = mix(col, vec3(0.85, 0.93, 1.0), smoothstep(1.9, 2.0, uv.y) * 0.6);
        col *= lit;
        col += vec3(1.0) * glints * 0.8 * max(lit, 0.3);
        alpha = 0.62 + 0.25 * streak + 0.13 * foam;
        if (uv.y > 2.0 * (1.0 - open) + 0.02 * noise(vec2(uv.x * 12.0, t))) {
            discard;
        }
    } else if (mode == 5) {
        vec2 q = uv * vec2(3.0, 3.0);
        vec2 cell = floor(q), f = fract(q);
        float bass = info.g, loud = info.b;
        float step_ = floor(t / (loud > 0.05 ? 5.0 : 14.0));
        float pick = hash(cell + vec2(step_, seed));
        vec3 c = hue(pick + t * 0.0015);
        float wave = 0.5 + 0.5 * sin(t * 0.08 + cell.x * 1.1 + cell.y * 1.7);
        float glow = 0.35 + 0.65 * (loud > 0.05 ? bass * step(0.3, pick) + loud * 0.4 : wave);
        float grout = smoothstep(0.0, 0.06, min(min(f.x, 1.0 - f.x), min(f.y, 1.0 - f.y)));
        col = mix(vec3(0.05) * lit, c * (0.25 + 1.2 * glow), grout);
        col += vec3(1.0) * smoothstep(0.12, 0.0, length(f - vec2(0.25, 0.78))) * 0.35 * grout; // (each tile's glassy glint)
        float sparkle = step(0.97, hash(cell + floor(t / 3.0)));
        col += vec3(1.0) * sparkle * smoothstep(0.2, 0.0, length(f - 0.5)) * 1.2;
        if (edgeOf(uv) < 0.06) {
            col = frameLit(0.0, uv) * lit;
        }
    } else if (mode == 6) {
        ivec2 px = ivec2(floor(uv * vec2(24.0, 24.0)));
        col = vec3(0.02, 0.02, 0.05);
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
            col = mix(col, hue(uv.y * 0.5 - s), smoothstep(0.3, 0.0, abs(uv.y / 2.0 - s)) * 0.9);
        }
        col *= 0.85 + 0.15 * step(0.5, fract(uv.y * 48.0));
        float edge = edgeOf(uv);
        col *= smoothstep(0.08, 0.2, edge) * 0.4 + 0.6; // (the screen's corners darker, as an old tube's)
        col += vec3(0.15, 0.25, 0.6) * smoothstep(0.2, 0.08, edge) * (0.5 + 0.5 * sin(t * 0.1)); // (its glow)
        if (edge < 0.08) {
            col = mix(vec3(0.85, 0.1, 0.2), vec3(0.15, 0.25, 0.9), step(1.0, uv.y)) * lit + vec3(0.25) * glint(n, v, 16.0) * lit;
        }
    } else if (mode == 7) {
        float r = length(uv);
        float a = atan(uv.y, uv.x);
        float ring = 1.34;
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
    } else if (mode == 9) {
        vec2 p = uv;
        // (where the halves meet: interlocking teeth)
        float zig = 0.045 * (abs(fract(p.y * 2.5) - 0.5) * 4.0 - 1.0);
        float meet = p.x - (0.5 + zig);
        if (info.b < 0.5 ? meet > 0.0 : meet < 0.0) {
            discard;
        }
        col = vec3(0.6, 0.62, 0.65);
        col *= 0.9 + 0.1 * step(0.5, fract(p.y * 8.0));
        col *= 1.0 - 0.35 * smoothstep(0.03, 0.0, abs(fract(p.y * 8.0) - 0.5) - 0.46);
        // hazard stripes along the meeting edge
        if (abs(meet) < 0.06) {
            col = mix(vec3(0.95, 0.72, 0.08), vec3(0.1), step(0.5, fract((p.y + p.x) * 7.0)));
        }
        // a round window in each half: dark glass, a glint across it
        vec2 wc = vec2(info.b < 0.5 ? 0.26 : 0.74, 1.45);
        float w = length((p - wc) * vec2(1.0, 1.15));
        if (w < 0.15) {
            col = mix(vec3(0.05, 0.09, 0.12), vec3(0.2, 0.32, 0.38), smoothstep(0.15, 0.0, w) * 0.5);
            col += vec3(0.5) * smoothstep(0.025, 0.0, abs((p.x - wc.x) + (p.y - wc.y) * 0.8 - 0.04)) * step(w, 0.12);
        } else if (w < 0.18) {
            col = vec3(0.3, 0.31, 0.33);
        }
        col *= lit;
        col += vec3(0.25) * glint(n, v, 20.0) * lit;
        // its status strip, lit (red shut, green open), a light running along it
        float strip = step(0.92, p.y) * step(p.y, 0.98) * step(0.1, p.x) * step(p.x, 0.9);
        float run = 0.6 + 0.4 * smoothstep(0.1, 0.0, abs(fract(p.x - t * 0.02) - 0.5));
        col = mix(col, mix(vec3(1.0, 0.15, 0.1), vec3(0.2, 1.0, 0.35), info.g) * run * 1.3, strip);
    } else if (mode == 10) {
        vec3 c = dye(int(seed + 0.5));
        float nn = fbm(uv * 6.0);
        col = mix(vec3(0.05, 0.04, 0.07), vec3(0.13, 0.11, 0.17), nn) * lit;
        // veins of light moving in the stone
        float vein = smoothstep(0.025, 0.0, abs(fbm(uv * 3.0 + vec2(0.0, t * 0.004)) - 0.5));
        col += c * vein * (0.4 + 0.3 * sin(t * 0.05 + uv.y * 3.0));
        vec2 g = uv * vec2(5.0, 5.0);
        vec2 cell = floor(g), f = fract(g) - 0.5;
        float h = hash(cell + 4.0);
        float rune = 0.0;
        if (h > 0.35 && uv.x > 0.12 && uv.x < 0.88 && uv.y > 0.12 && uv.y < 1.88) {
            vec2 dir = h > 0.7 ? vec2(1.0, 0.0) : h > 0.5 ? vec2(0.0, 1.0) : normalize(vec2(1.0, 1.0));
            float d = abs(dot(f, vec2(-dir.y, dir.x)));
            rune = smoothstep(0.06, 0.0, d) * step(abs(dot(f, dir)), 0.3);
            rune = max(rune, smoothstep(0.05, 0.0, abs(length(f) - 0.28)) * step(0.85, h));
        }
        float pulse = 0.65 + 0.35 * sin(t * 0.07 + cell.x * 1.3 + cell.y * 0.7);
        col += c * rune * pulse * 1.5;
        float edge = edgeOf(uv);
        col = mix(col, c, smoothstep(0.03, 0.0, abs(edge - 0.06)) * pulse);
    } else if (mode == 11) {
        float edge = edgeOf(uv);
        bool wood = edge < 0.1 || abs(uv.x - 0.5) < 0.035 || abs(uv.y - 0.95) < 0.035 || abs(uv.y - 1.5) < 0.035;
        if (wood) {
            col = frameLit(0.6, uv) * lit;
        } else {
            col = vec3(0.08, 0.11, 0.14) * (0.5 + 0.5 * lit);
            col += vec3(0.25, 0.3, 0.35) * smoothstep(0.035, 0.0, abs(uv.x + uv.y * 0.5 - 0.9 + dot(v, vec3(0.3, 0.0, 0.3)))) * lit;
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
        // a brass plaque, a paw print stamped into it
        vec2 p = (uv - 0.5) * vec2(1.0, 1.25);
        if (length(p) > 0.5) {
            discard;
        }
        col = vec3(0.8, 0.62, 0.28) * (0.85 + 0.15 * noise(uv * 20.0));
        float pad = smoothstep(0.02, 0.0, length((p - vec2(0.0, -0.08)) * vec2(1.0, 1.25)) - 0.17);
        float toes = 0.0;
        for (int i = 0; i < 4; i++) {
            float a = -0.95 + float(i) * 0.63;
            toes = max(toes, smoothstep(0.02, 0.0, length(p - vec2(sin(a) * 0.25, 0.12 + cos(a) * 0.12)) - 0.07));
        }
        col *= 1.0 - 0.55 * max(pad, toes);
        col *= lit;
        col += vec3(0.4, 0.3, 0.15) * glint(n, v, 14.0) * lit;
        col *= 1.0 - 0.3 * smoothstep(0.42, 0.5, length(p));
    }
    fragColor = vec4(col, alpha * info.a);
}
