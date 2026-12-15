#version 150

// Shadered+'s doors, one look each (mode):
//  0 frame       - metal, dark stone, wood or brass (g), bevelled
//  1 starfall    - a night of slowly drifting, twinkling stars; a shooting star across it each time it opens
//  2 rift        - a swirling surface that tears open from its middle, its edges crackling
//  3 energy      - a shimmering field of hexagons, gone when it opens
//  4 waterfall   - a sheet of falling water, foaming at its foot; opened, the last of it falls away
//  5 disco       - glowing tiles changing to the music (g bass, b how loud)
//  6 arcade      - a little screen: pixel creatures dancing, scan lines; a rainbow sweep as it opens
//  7 iris        - round blades turning open like a camera's shutter, in its round frame (uv from its middle)
//  8 blast       - heavy plating, hazard stripes along where its halves meet (g: which half)
//  9 airlock     - a ribbed panel, a round window, a status strip (g: red .. green)
// 10 portal      - dark stone with glowing runes in its dye's colour (seed: the dye)
// 11 glass       - a wooden frame round dark glass
// 12 vine        - a hanging strand of leaves and glowing berries
// 13 light       - a warning light (g: how lit)

uniform float GameTime;

in vec2 uv;
in vec4 info;
in vec3 fromEye;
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

// ---- 0: the frame ----
vec3 frame(float style, vec2 p) {
    if (style < 0.2) { // brushed steel
        return vec3(0.46, 0.48, 0.52) * (0.85 + 0.15 * noise(vec2(p.x * 3.0, p.y * 60.0)));
    } else if (style < 0.45) { // dark stone
        float n = fbm(p * 9.0);
        return mix(vec3(0.1, 0.09, 0.13), vec3(0.22, 0.2, 0.26), n);
    } else if (style < 0.75) { // wood
        float grain = sin(p.y * 40.0 + fbm(p * vec2(4.0, 1.0)) * 6.0) * 0.5 + 0.5;
        return mix(vec3(0.33, 0.21, 0.12), vec3(0.47, 0.32, 0.19), grain);
    }
    return vec3(0.72, 0.55, 0.25) * (0.8 + 0.2 * noise(p * 30.0)); // brass
}

// ---- 1: starfall ----
vec3 starfall(vec2 p, float t) {
    vec3 col = mix(vec3(0.12, 0.05, 0.22), vec3(0.02, 0.03, 0.1), clamp(p.y * 0.5, 0.0, 1.0));
    col += vec3(0.08, 0.04, 0.12) * fbm(p * 2.5 + vec2(t * 0.002, 0.0)); // (a faint nebula)
    for (int layer = 0; layer < 2; layer++) {
        float sc = layer == 0 ? 9.0 : 16.0;
        vec2 q = (p + vec2(t * (layer == 0 ? 0.0015 : 0.003), -t * 0.001)) * sc;
        vec2 cell = floor(q), f = fract(q) - 0.5;
        float h = hash(cell + float(layer) * 17.0 + seed);
        if (h > 0.72) {
            vec2 o = vec2(hash(cell + 3.1), hash(cell + 7.7)) - 0.5;
            float d = length(f - o * 0.6);
            float tw = 0.6 + 0.4 * sin(t * (0.05 + h * 0.1) + h * 40.0);
            float b = smoothstep(0.08, 0.0, d) * tw + smoothstep(0.3, 0.0, d) * 0.15 * tw;
            col += mix(vec3(0.7, 0.8, 1.0), vec3(1.0, 0.85, 0.6), hash(cell + 1.3)) * b * (layer == 0 ? 1.0 : 0.6);
        }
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
            col += vec3(0.9, 0.95, 1.0) * smoothstep(0.02 * fade + 0.004, 0.0, across) * fade * 1.5;
        }
        col += vec3(1.0) * smoothstep(0.06, 0.0, length(rel)) * 1.2;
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

void main() {
    float t = GameTime * 24000.0;
    float lit = info.r;
    vec3 col = vec3(0.0);
    float alpha = 1.0;
    vec3 v = normalize(fromEye);

    if (mode == 0) {
        col = frame(info.g, uv) * lit;
    } else if (mode == 1) {
        col = starfall(uv, t);
        // (a silver edge inside its wooden frame)
        float edge = min(min(uv.x, 1.0 - uv.x), min(uv.y, 2.0 - uv.y));
        if (edge < 0.085) {
            col = frame(0.6, uv) * lit;
        } else if (edge < 0.105) {
            col = vec3(0.75, 0.78, 0.86) * (0.4 + 0.6 * lit);
        }
    } else if (mode == 2) {
        vec2 c = uv - vec2(0.5, 1.0);
        float r = length(c * vec2(1.0, 0.55));
        float a = atan(c.y, c.x);
        float swirl = fbm(vec2(a * 1.6 + r * 5.0 - t * 0.03, r * 4.0 - t * 0.02) + seed);
        col = mix(vec3(0.16, 0.02, 0.3), vec3(0.75, 0.2, 0.95), swirl);
        col = mix(col, vec3(0.2, 0.85, 1.0), smoothstep(0.62, 0.9, swirl) * 0.7);
        col += vec3(1.0, 0.9, 1.0) * smoothstep(0.12, 0.0, r) * 0.5;
        alpha = 0.93;
        // tearing open from its middle: a jagged gap, wider as it opens, glowing at its edges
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
        vec2 f = fract(h) - 0.5;
        float edge = max(abs(f.x) * 1.5 + abs(f.y) * 0.866, abs(f.y) * 1.732) ;
        float line = smoothstep(0.78, 0.9, edge);
        float wave = 0.5 + 0.5 * sin(uv.y * 6.0 - t * 0.12 + uv.x * 3.0);
        float flick = 0.85 + 0.15 * noise(vec2(t * 0.2, seed));
        vec3 tint = vec3(info.g, info.b, 1.0);
        col = tint * (0.35 + 1.4 * line + 0.35 * wave) * flick;
        alpha = (0.28 + 0.55 * line + 0.12 * wave) * (1.0 - open);
        float fresnel = pow(1.0 - abs(v.y) * 0.3, 2.0);
        alpha *= fresnel;
        if (alpha < 0.01) {
            discard;
        }
    } else if (mode == 4) {
        float fall = t * 0.09;
        float streak = noise(vec2(uv.x * 16.0 + seed, uv.y * 2.2 + fall)) * 0.6 + noise(vec2(uv.x * 40.0, uv.y * 5.0 + fall * 1.7)) * 0.4;
        col = mix(vec3(0.16, 0.38, 0.62), vec3(0.62, 0.82, 0.95), smoothstep(0.45, 0.85, streak));
        float foam = smoothstep(0.35, 0.0, uv.y) * (0.6 + 0.4 * noise(vec2(uv.x * 20.0, t * 0.15)));
        col = mix(col, vec3(0.95, 0.97, 1.0), foam);
        col = mix(col, vec3(0.85, 0.93, 1.0), smoothstep(1.9, 2.0, uv.y) * 0.6);
        col *= lit;
        alpha = 0.62 + 0.25 * streak + 0.13 * foam;
        // opened: the water stops at the top and the last of it falls away
        if (uv.y > 2.0 * (1.0 - open) + 0.02 * noise(vec2(uv.x * 12.0, t))) {
            discard;
        }
    } else if (mode == 5) {
        vec2 grid = vec2(3.0, 6.0);
        vec2 q = uv * vec2(grid.x, grid.y * 0.5);
        vec2 cell = floor(q), f = fract(q);
        float bass = info.g, loud = info.b;
        float step_ = floor(t / (loud > 0.05 ? 5.0 : 14.0));
        float pick = hash(cell + vec2(step_, seed));
        vec3 c = hue(pick + t * 0.0015);
        float glow = 0.35 + 0.65 * (loud > 0.05 ? bass * step(0.3, pick) + loud * 0.4 : 0.5 + 0.5 * sin(t * 0.08 + cell.x + cell.y * 1.7));
        float grout = smoothstep(0.0, 0.06, min(min(f.x, 1.0 - f.x), min(f.y, 1.0 - f.y)));
        col = mix(vec3(0.05) * lit, c * (0.25 + 1.2 * glow), grout);
        float edge = min(min(uv.x, 1.0 - uv.x), min(uv.y, 2.0 - uv.y));
        if (edge < 0.06) {
            col = frame(0.0, uv) * lit;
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
        // a score bar along the top, the floor below
        if (px.y >= 44 && px.y <= 45 && px.x >= 2 && px.x < 2 + int(mod(t / 7.0, 20.0))) col = vec3(0.3, 1.0, 0.4);
        if (px.y <= 2) col = vec3(0.15, 0.1, 0.45) * (0.6 + 0.4 * float((px.x + int(t / 6.0)) % 4 < 2));
        // as it opens: a rainbow sweeping up it
        float s = since / 25.0;
        if (s < 1.0) {
            col = mix(col, hue(uv.y * 0.5 - s), smoothstep(0.3, 0.0, abs(uv.y / 2.0 - s)) * 0.9);
        }
        col *= 0.85 + 0.15 * step(0.5, fract(uv.y * 48.0)); // (scan lines)
        float edge = min(min(uv.x, 1.0 - uv.x), min(uv.y, 2.0 - uv.y));
        if (edge < 0.08) {
            col = mix(vec3(0.85, 0.1, 0.2), vec3(0.15, 0.25, 0.9), step(1.0, uv.y)) * lit;
        }
    } else if (mode == 7) {
        float r = length(uv);
        float a = atan(uv.y, uv.x);
        float ring = 1.34;
        if (r > ring) {
            // the housing: a heavy plate round the opening, bolts round its ring
            col = frame(0.0, uv) * 0.85;
            float bolt = smoothstep(0.05, 0.03, length(vec2(r - ring - 0.08, (fract(a / TAU * 12.0) - 0.5) * r * TAU / 12.0)));
            col = mix(col, vec3(0.75), bolt);
            col *= 0.75 + 0.25 * smoothstep(ring, ring + 0.06, r);
            col *= lit;
        } else {
            // the blades: eight, each turned round the ring as it opens; the hole they leave a rounded octagon
            float turn = open * 1.15;
            float hole = open * 1.3;
            float k = 8.0;
            float best = -1.0;
            int idx = 0;
            for (int i = 0; i < 8; i++) {
                float ang = float(i) / k * TAU + turn;
                float d = dot(uv, vec2(cos(ang), sin(ang)));
                if (d > best) {
                    best = d;
                    idx = i;
                }
            }
            if (best < hole * 0.92 && r < hole) {
                discard;
            }
            float ang = float(idx) / k * TAU + turn;
            vec2 along = vec2(-sin(ang), cos(ang));
            float shade = 0.55 + 0.25 * hash(vec2(float(idx), 3.0)) + 0.2 * dot(uv, along) / ring;
            col = mix(vec3(0.2, 0.22, 0.26), vec3(0.42, 0.45, 0.5), shade);
            // its edge: a dark line where it lies over the next one
            float seam = fract((a - turn) / TAU * k + r * 0.55);
            col *= 0.6 + 0.4 * smoothstep(0.0, 0.05, seam);
            col *= 0.8 + 0.2 * smoothstep(ring - 0.06, ring - 0.2, r);
            col *= lit;
        }
    } else if (mode == 8) {
        // heavy plates, rivets, hazard stripes along the seam (the diagonal x = y)
        vec2 p = uv;
        float seam = abs(p.y - p.x) / 1.41421;
        vec2 plate = fract(p * vec2(1.333, 1.333));
        col = vec3(0.34, 0.35, 0.37) * (0.85 + 0.15 * noise(p * vec2(2.0, 40.0)));
        float joint = smoothstep(0.02, 0.0, min(plate.x, plate.y));
        col *= 1.0 - 0.45 * joint;
        vec2 rv = fract(p * 1.333 + 0.5) - 0.5;
        col = mix(col, vec3(0.55), smoothstep(0.06, 0.04, length(abs(rv) - 0.42)));
        if (seam < 0.32) {
            float band = step(0.5, fract((p.x + p.y) * 2.2));
            col = mix(vec3(0.95, 0.72, 0.06), vec3(0.08), band) * (0.9 + 0.1 * noise(p * 30.0));
            col *= 0.75 + 0.25 * smoothstep(0.32, 0.28, seam);
        }
        col *= smoothstep(0.0, 0.05, seam) * 0.6 + 0.4;
        col *= lit;
    } else if (mode == 9) {
        vec2 p = uv;
        col = vec3(0.58, 0.6, 0.63);
        col *= 0.9 + 0.1 * step(0.5, fract(p.y * 8.0)); // (ribs)
        col *= 1.0 - 0.35 * smoothstep(0.03, 0.0, abs(fract(p.y * 8.0) - 0.5) - 0.46);
        float stripe = step(0.82, p.x) * step(p.x, 0.88);
        col = mix(col, vec3(0.95, 0.7, 0.1), stripe * step(0.2, p.y) * step(p.y, 1.8));
        // its round window: dark glass, a glint across it
        float w = length((p - vec2(0.42, 1.45)) * vec2(1.0, 1.15));
        if (w < 0.24) {
            col = mix(vec3(0.05, 0.09, 0.12), vec3(0.2, 0.32, 0.38), smoothstep(0.24, 0.0, w) * 0.5);
            col += vec3(0.5) * smoothstep(0.03, 0.0, abs((p.x - 0.42) + (p.y - 1.45) * 0.8 - 0.06)) * step(w, 0.2);
        } else if (w < 0.28) {
            col = vec3(0.3, 0.31, 0.33);
        }
        col *= lit;
        // its status strip, lit (red shut, green open)
        float strip = step(0.12, p.x) * step(p.x, 0.72) * step(0.92, p.y) * step(p.y, 0.98);
        col = mix(col, mix(vec3(1.0, 0.15, 0.1), vec3(0.2, 1.0, 0.35), info.g) * (0.8 + 0.2 * sin(t * 0.3)), strip);
    } else if (mode == 10) {
        vec3 c = dye(int(seed + 0.5));
        float n = fbm(uv * 6.0);
        col = mix(vec3(0.05, 0.04, 0.07), vec3(0.13, 0.11, 0.17), n) * lit;
        // runes: short glowing strokes on a grid, pulsing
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
        col += c * rune * pulse * 1.4;
        float edge = min(min(uv.x, 1.0 - uv.x), min(uv.y, 2.0 - uv.y));
        col = mix(col, c * 0.9, smoothstep(0.03, 0.0, abs(edge - 0.06)) * pulse);
    } else if (mode == 11) {
        float edge = min(min(uv.x, 1.0 - uv.x), min(uv.y, 2.0 - uv.y));
        if (edge < 0.1 || abs(uv.y - 1.05) < 0.04) {
            col = frame(0.6, uv) * lit;
        } else {
            col = vec3(0.1, 0.13, 0.15) * (0.5 + 0.5 * lit) + vec3(0.25) * smoothstep(0.04, 0.0, abs(uv.x + uv.y * 0.5 - 0.9));
        }
    } else if (mode == 12) {
        // a strand of leaves: leaf shapes along it, side to side; glowing berries now and then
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
        col = mix(vec3(0.12, 0.36, 0.1), vec3(0.3, 0.62, 0.18), hash(vec2(cell, seed + 1.0))) * lit;
        col *= 0.75 + 0.25 * smoothstep(-0.5, 0.5, lp.y);
        col += vec3(0.15, 0.6, 0.35) * smoothstep(0.08, 0.0, abs(lp.x)) * leaf * 0.6; // (a glowing vein)
        col = mix(col, vec3(1.0, 0.72, 0.25) * (1.1 + 0.3 * sin(t * 0.1 + cell)), berry);
    } else if (mode == 13) {
        col = mix(vec3(0.25, 0.08, 0.02) * lit, vec3(1.0, 0.45, 0.05) * 1.6, info.g);
    }
    fragColor = vec4(col, alpha * info.a);
}
