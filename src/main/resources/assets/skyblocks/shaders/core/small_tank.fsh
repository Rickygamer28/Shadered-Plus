#version 150

// Shadered+'s small fish tanks (our own code), traced in the tank's own space:
//   0 a fishbowl - a round glass bowl, open at the top, coloured gravel, a sprig of weed, a goldfish or two (or a
//     betta, or guppies);
//   1 a tall cylinder tank - a glass column (stacked blocks make one), gravel, tall plants swaying, an air stone's
//     bubbles rising up the middle, fish circling at every height;
//   2 a slim wall tank - a shallow tank hung on a wall (side by side and on top of each other they make one), a
//     painted backdrop, plants along the back, a school of fish swimming end to end and turning.
// The fish are the aquariums' own (include/aqua_creatures). The water is see-through: premultiplied colour.

in vec3 lp;
in vec3 lray;
flat in vec4 info;  // shape, width, height (blocks), variant
flat in vec2 extra; // seed, light (0..1)
flat in float slot;  // what's going on in it lately (TankEv's slot + 1; 0 nothing)

uniform float TankTime;
uniform float ItemMode;
uniform float TankEv[64]; // per slot: a tap (x, y, z, seconds ago or -1), food (x, z, seconds ago or -1, seed) - client/TankEvents

out vec4 fragColor;

vec2 hash22(vec2 p) {
    p = vec2(dot(p, vec2(127.1, 311.7)), dot(p, vec2(269.5, 183.3)));
    return fract(sin(p) * 43758.5453);
}

const float Deep = 0.0;

#moj_import <skyblocks:aqua_creatures.glsl>

float hash11(float n) {
    return fract(sin(n * 12.9898 + 4.1414) * 43758.5453);
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

const float SLIM_D = 0.3125; // (the slim tank's depth; client/SmallTankRenderer's box)
const vec3 BOWL_C = vec3(0.5, 0.4, 0.5);
const float BOWL_R = 0.38;

int gShape;
int gOrn = 0, gPickles = 1; // (a fishbowl's ornament, and its sea pickles: see below)
float gW, gH;

// (the tall tank: as wide as its footprint, gW blocks; its middle and radius)
vec2 cylC() { return vec2(gW * 0.5); }
float cylR() { return gW * 0.5 - 0.08; }

float waterTop() {
    return gShape == 0 ? 0.56 : gShape == 1 ? gH - 0.3 : gH - 0.2;
}

float floorY() {
    return gShape == 0 ? 0.1 : gShape == 1 ? 0.24 : 0.2;
}

vec2 slab(float o, float d, float lo, float hi) {
    if (abs(d) < 1e-6) {
        return o >= lo && o <= hi ? vec2(-1e9, 1e9) : vec2(1e9, -1e9);
    }
    float a = (lo - o) / d, b = (hi - o) / d;
    return vec2(min(a, b), max(a, b));
}

// where the ray is inside the glass (the container's inside): t from .. to
vec2 container(vec3 ro, vec3 rd) {
    if (gShape == 0) {
        vec3 oc = ro - BOWL_C;
        float b = dot(oc, rd), c = dot(oc, oc) - BOWL_R * BOWL_R, h = b * b - c;
        if (h < 0.0) return vec2(1e9, -1e9);
        h = sqrt(h);
        vec2 s = vec2(-b - h, -b + h);
        vec2 y = slab(ro.y, rd.y, 0.035, 0.7); // (a flat foot, an open top)
        return vec2(max(s.x, y.x), min(s.y, y.y));
    }
    if (gShape == 1) {
        vec2 o = ro.xz - cylC(), d = rd.xz;
        float a = dot(d, d), b = dot(o, d), c = dot(o, o) - cylR() * cylR();
        vec2 s;
        if (a < 1e-8) {
            s = c < 0.0 ? vec2(-1e9, 1e9) : vec2(1e9, -1e9);
        } else {
            float h = b * b - a * c;
            if (h < 0.0) return vec2(1e9, -1e9);
            h = sqrt(h);
            s = vec2(-b - h, -b + h) / a;
        }
        vec2 y = slab(ro.y, rd.y, 0.125, gH - 0.125);
        return vec2(max(s.x, y.x), min(s.y, y.y));
    }
    vec2 x = slab(ro.x, rd.x, 0.0625, gW - 0.0625), y = slab(ro.y, rd.y, 0.0625, gH - 0.0625), z = slab(ro.z, rd.z, 0.02, SLIM_D);
    return vec2(max(x.x, max(y.x, z.x)), min(x.y, min(y.y, z.y)));
}

vec3 glassNormal(vec3 p) {
    if (gShape == 0) return normalize(p - BOWL_C);
    if (gShape == 1) return normalize(vec3(p.x - cylC().x, 0.0, p.z - cylC().y));
    return vec3(0.0, 0.0, 1.0);
}

// ---- the fish ----

int fishCount() {
    int v = (int(info.w + 0.5) & 3);
    if (gShape == 0) return v == 0 ? 2 : v == 1 ? 1 : 3;
    if (gShape == 1) {
        int S = int(gW + 0.5);
        if (S <= 1) return min(2 + 2 * int(gH + 0.5), v == 1 ? 4 : 7);
        if (S == 2) return min(4 + 2 * int(gH + 0.5), 10);
        return min(5 + 2 * int(gH + 0.5), 12);
    }
    return min(int(gW * gH * 2.5 + 2.0), 9);
}

int fishKind(int i) {
    int v = (int(info.w + 0.5) & 3);
    if (gShape == 0) return v == 0 ? 5 : v == 1 ? 6 : 8;                                 // goldfish / a betta / guppies
    if (gShape == 1) { // (what lives in it goes by how wide it is)
        int S = int(gW + 0.5);
        if (S <= 1) {
            if (v == 0) return i < 4 ? 3 : 8;                                               // neon tetras and guppies
            if (v == 1) return i == 0 ? 6 : 8;                                              // a betta and guppies
            return 5;                                                                       // goldfish
        }
        if (S == 2) {
            if (v == 0) return i == 0 ? 4 : i == 1 ? 9 : i == 2 ? 4 : i < 7 ? 3 : 8;        // angelfish, discus, tetras, guppies
            if (v == 1) return i == 0 ? 1 : i == 1 ? 2 : i == 2 ? 7 : i < 6 ? 0 : 28;       // reef: tangs, a pufferfish, clownfish
            return i == 0 ? 6 : 5;                                                          // goldfish and a betta
        }
        if (S == 3) {
            if (v == 0) return i == 0 ? 13 : i == 1 ? 14 : 17;                              // a sea turtle, a grouper, sardines
            if (v == 1) return 15;                                                          // jellyfish
            return i == 0 ? 7 : i < 3 ? 1 : i < 5 ? 2 : 0;                                  // a big reef
        }
        if (v == 0) return i == 0 ? 10 : 17;                                                // a little shark and a school of sardines
        if (v == 1) return 15;                                                              // jellyfish
        return i == 0 ? 12 : i == 1 ? 13 : 17;                                              // a manta ray, a turtle, sardines
    }
    if (v == 0) return 3;                                                                   // a school of neon tetras
    if (v == 1) return i == 0 ? 6 : 8;                                                      // guppies and a betta
    return i == 0 ? 1 : i < 3 ? 0 : 3;                                                      // clownfish, a tang, tetras
}

float fishSize(int kind) {
    if (kind == 10) return 0.55;              // (the sea's big ones, scaled down to the tank)
    if (kind == 12) return 0.5;
    if (kind == 13) return 0.6;
    if (kind == 14) return 0.5;
    if (kind == 15) return 0.75;
    if (kind == 17) return 0.45;
    return kind == 3 || kind == 8 ? 0.5 : kind == 4 || kind == 9 ? 0.62 : kind == 5 ? 0.62 : 0.58;
}

float gSqueeze = 0.0; // (a jellyfish's squeeze, for the fish just placed)

// ---- what's been done to it lately: a tap on the glass (the fish dart away), food sprinkled in (flakes drifting down, the
// fish rising to them, each to its own, and eating it) ----

vec4 gTap = vec4(0.0, 0.0, 0.0, -1.0);  // x, y, z (the tank's space), seconds ago (-1: none)
vec4 gFood = vec4(0.0, 0.0, -1.0, 0.0); // x, z, seconds ago (-1: none), seed
const int FLAKES = 6;

// somewhere a fish can be: inside the water, clear of the glass
vec3 keepIn(vec3 c) {
    c.y = clamp(c.y, floorY() + 0.08, waterTop() - 0.06);
    if (gShape == 2) {
        c.x = clamp(c.x, 0.12, gW - 0.12);
        c.z = clamp(c.z, 0.07, SLIM_D - 0.06);
    } else {
        float R = gShape == 0 ? 0.24 : cylR() - 0.08;
        vec2 o = c.xz - cylC();
        float l = length(o);
        if (l > R) c.xz = cylC() + o * (R / l);
    }
    return c;
}

// flake k: when it's eaten (seconds after the food went in)
float flakeEaten(int k) {
    return 2.6 + float(k) * 1.15 + 1.6 * hash11(float(k) * 3.7 + gFood.w * 91.0);
}

// flake k, a seconds after the food went in (stopping where it was eaten): floating a moment, then sinking slowly
vec3 flakeAt(int k, float a) {
    float h1 = hash11(float(k) * 3.7 + gFood.w * 91.0), h2 = hash11(float(k) * 5.3 + gFood.w * 37.0);
    a = min(a - float(k) * 0.1, flakeEaten(k)); // (sprinkled one after another)
    vec2 xz = gFood.xy + (vec2(h1, h2) - 0.5) * (gShape == 2 ? vec2(0.22, 0.06) : vec2(0.14)) + 0.015 * vec2(sin(a * 1.3 + h1 * 6.0), cos(a * 1.1 + h2 * 6.0));
    float y = max(waterTop() - 0.008 - 0.04 * max(a - 0.8, 0.0), floorY() + 0.012);
    vec3 p = vec3(xz.x, y, xz.y);
    if (gShape == 2) {
        p.x = clamp(p.x, 0.09, gW - 0.09);
        p.z = clamp(p.z, 0.04, SLIM_D - 0.03);
    } else {
        float R = gShape == 0 ? 0.26 : cylR() - 0.04;
        vec2 o = p.xz - cylC();
        float l = length(o);
        if (l > R) p.xz = cylC() + o * (R / l);
    }
    return p;
}

bool flakeShown(int k, float a) {
    return a >= float(k) * 0.1 && a < flakeEaten(k) + float(k) * 0.1;
}

// the fish answering: darting away from a tap, rising to its flake
void tankAnswer(int i, int kind, float size, inout vec3 c, inout vec3 fwd) {
    if (kind == 15) return; // (a jellyfish just drifts)
    if (gFood.z >= 0.0) {
        int k = i - (i / FLAKES) * FLAKES;
        float a = gFood.z, start = float(k) * 0.1, done = flakeEaten(k) + start;
        float w = smoothstep(start + 0.2, start + 1.5, a) * (1.0 - smoothstep(done, done + 1.6, a));
        if (w > 0.0) {
            vec3 fp = flakeAt(k, a);
            vec3 to = fp - c;
            float l = length(to);
            vec3 dirTo = l > 1e-4 ? to / l : fwd;
            float mouth = size * species(kind).body.x * 0.95;
            c = mix(c, fp - dirTo * mouth, w * 0.92);
            fwd = normalize(mix(fwd, dirTo, w * 0.9) + vec3(0.0, 0.0, 1e-4));
        }
    }
    if (gTap.w >= 0.0) {
        vec3 away = c - gTap.xyz;
        float d = length(away) + 1e-3, a = gTap.w;
        float k = smoothstep(0.0, 0.12, a) * exp(-a * 1.5) * clamp(0.3 / (d + 0.08), 0.0, 1.6);
        vec3 dirA = away / d;
        c += dirA * k * 0.16;
        fwd = normalize(mix(fwd, dirA, clamp(k * 0.8, 0.0, 0.85)) + vec3(0.0, 0.0, 1e-4));
    }
    c = keepIn(c);
}

void tankFish(int i, float t, out int kind, out vec3 c, out vec3 fwd, out vec3 up, out vec3 side, out float size) {
    float fi = float(i), s = extra.x * 37.0;
    kind = fishKind(i);
    size = fishSize(kind) * (0.9 + 0.2 * hash11(fi * 3.3 + s));
    if (gShape == 1) size *= 1.0 + 0.3 * (gW - 1.0); // (the wider the tank, the bigger its fish)
    float dir = hash11(fi * 7.1 + s) > 0.5 ? 1.0 : -1.0;
    vec3 vel;
    if (gShape == 2) {
        // end to end along the tank, turning at the ends (a school keeps together)
        bool school = (int(info.w + 0.5) & 3) == 0;
        float w = school ? 0.32 : 0.22 + 0.12 * hash11(fi * 5.5 + s);
        float ph = (school ? 0.0 : fi * 2.3) + s + t * w / max(gW, 1.0) * 1.6 + (school ? fi * 0.09 : 0.0);
        float span = max(gW * 0.5 - 0.2, 0.05);
        float x = gW * 0.5 + span * sin(ph);
        float yl = floorY() + 0.14, yh = waterTop() - 0.1;
        float y = mix(yl, yh, school ? 0.45 + 0.25 * hash11(fi * 2.9 + s) * (gH > 1.5 ? 2.0 : 1.0) * 0.5 : hash11(fi * 4.7 + s)) + 0.04 * sin(t * 0.7 + fi * 1.3);
        y = clamp(y, yl, yh);
        float z = SLIM_D * 0.55 + (school ? 0.05 * sin(fi * 2.0) : 0.0);
        c = vec3(x, y, z);
        float vx = cos(ph);
        vel = vec3(vx, 0.04 * cos(t * 0.7 + fi * 1.3), 0.3 * sin(ph) * (abs(vx) < 0.4 ? 1.0 : 0.3));
    } else {
        // round and round, rising and sinking a little
        float w = (0.35 + 0.2 * hash11(fi * 5.5 + s)) * dir;
        float a = fi * 2.399 + s + t * w;
        float r, y;
        if (gShape == 0) {
            r = gOrn != 0 ? 0.205 + 0.025 * sin(t * 0.31 + fi * 2.0) : 0.15 + 0.04 * sin(t * 0.31 + fi * 2.0); // (round its ornament, wider)
            y = 0.3 + 0.08 * sin(t * 0.23 + fi * 1.7);
        } else {
            float R = cylR();
            bool sardine = kind == 17;
            if (sardine) { // (a school: round together, close)
                w = 0.45 * (hash11(s) > 0.5 ? 1.0 : -1.0);
                dir = w > 0.0 ? 1.0 : -1.0;
                a = s + t * w + fi * 0.13;
            }
            r = (sardine ? 0.55 + 0.08 * sin(fi * 2.1) : 0.25 + 0.4 * hash11(fi * 8.3 + s)) * R + 0.03 * sin(t * 0.3 + fi);
            float yl = floorY() + 0.25, yh = waterTop() - 0.15;
            y = mix(yl, yh, sardine ? 0.5 + 0.08 * sin(fi * 1.7) : hash11(fi * 4.1 + s)) + 0.12 * sin(t * 0.17 + (sardine ? 0.0 : fi * 1.9));
            y = clamp(y, yl, yh);
        }
        c = vec3(cylC().x + r * cos(a), y, cylC().y + r * sin(a));
        vel = vec3(-sin(a), 0.05 * cos(t * 0.23 + fi * 1.7), cos(a)) * dir;
    }
    fwd = normalize(vel);
    tankAnswer(i, kind, size, c, fwd);
    gSqueeze = 0.0;
    if (kind == 15) { // (a jellyfish upright, drifting, squeezing and relaxing)
        float jph = fract(t * 0.4 + fi * 0.37);
        gSqueeze = smoothstep(0.0, 0.12, jph) * (1.0 - smoothstep(0.12, 0.9, jph));
        c.xz = cylC() + (c.xz - cylC()) * 0.8 + 0.05 * vec2(sin(t * 0.13 + fi), cos(t * 0.11 + fi * 2.0));
        c.y += 0.05 * gSqueeze;
        fwd = vec3(1.0, 0.0, 0.0);
    }
    up = vec3(0.0, 1.0, 0.0);
    side = normalize(cross(fwd, up));
    up = cross(side, fwd);
}

void tankSwim(int i, int kind, Species sp, float t, out float wave, out float flap) {
    float fi = float(i);
    wave = t * (9.0 - 5.0 * clamp(sp.body.x, 0.0, 1.0)) + fi * 2.0;
    flap = sin(t * 3.0 + fi * 1.3);
    gBeat = 1.0; gBend = 0.0; gFinSway = sin(t * 1.6 + fi); gMouth = 0.5 + 0.5 * sin(t * 2.3 + fi * 1.7);
    gTime = t; gWalk = 0.0; gPulse = gSqueeze;
}


// ---- the plants: blades of weed swaying ----

int plantCount() {
    return gShape == 0 ? 3 : gShape == 1 ? min(7 * int(gW + 0.5), 16) : min(int(gW * 4.0), 16);
}

// blade j: its foot (x, z), height, and lean
vec4 blade(int j) {
    float fj = float(j), s = extra.x * 11.0;
    if (gShape == 0) return vec4(0.62 + 0.03 * fj, 0.42 + 0.04 * fj, 0.16 + 0.05 * hash11(fj + s), fj - 1.0);
    if (gShape == 1) {
        float a = fj * 2.1 + s;
        float r = cylR() * (0.62 + 0.18 * hash11(fj * 3.0 + s));
        return vec4(cylC().x + r * cos(a), cylC().y + r * sin(a), min(0.5 + (gH - 1.0) * (0.35 + 0.4 * hash11(fj * 5.0 + s)), waterTop() - floorY() - 0.1), hash11(fj * 7.0) - 0.5);
    }
    float x = (fj + 0.5 + 0.6 * (hash11(fj * 3.0 + s) - 0.5)) * gW / float(plantCount());
    return vec4(x, 0.05 + 0.08 * hash11(fj * 9.0 + s), min(0.3 + (gH - 0.4) * 0.6 * hash11(fj * 5.0 + s), waterTop() - floorY() - 0.08), hash11(fj * 7.0) - 0.5);
}

float sdSeg(vec3 p, vec3 a, vec3 b) {
    vec3 pa = p - a, ba = b - a;
    float h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
    return length(pa - ba * h);
}

float plantSDF(vec3 p, float t, out float along) {
    float best = 1e9;
    along = 0.0;
    float fl = floorY();
    int n = plantCount();
    for (int j = 0; j < 16; j++) {
        if (j >= n) break;
        vec4 b = blade(j);
        vec3 base = vec3(b.x, fl - 0.02, b.y);
        if (abs(p.x - base.x) > 0.2 * (gShape == 1 ? gW : 1.0) || abs(p.z - base.z) > 0.2 * (gShape == 1 ? gW : 1.0) || p.y > fl + b.z + 0.05) continue;
        vec3 prev = base;
        for (int k = 1; k <= 3; k++) {
            float u = float(k) / 3.0;
            float sw = (0.03 + 0.04 * b.z) * u * u * sin(t * 0.8 + float(j) * 1.7 + u * 2.0);
            vec3 q = base + vec3(b.w * 0.08 * u + sw, b.z * u, 0.5 * sw * (gShape == 2 ? 0.3 : 1.0));
            float r = mix(0.014, 0.004, u) * (gShape == 1 ? sqrt(gW) : 1.0);
            float d = sdSeg(p, prev, q) - r;
            if (d < best) {
                best = d;
                along = (float(k) - 1.0 + clamp(dot(p - prev, q - prev) / dot(q - prev, q - prev), 0.0, 1.0)) / 3.0;
            }
            prev = q;
        }
    }
    return best;
}

// ---- a fishbowl's ornament (client/SmallTankRenderer: info.w's bits 2-4): 1 a little stone castle, 2 sea pickles (bits
// 5-6: how many, 1 .. 4), glowing; 3 a treasure chest, its lid lifting now and then to let out a burst of bubbles;
// 4 seagrass, swaying. In the middle of the bowl, its fish swimming round it ----


// (how big it's drawn: its shapes below are in its own small units)
float ornScale() { return gOrn == 4 ? 1.2 : 1.65; }

// (sdBox: aqua_creatures')

// (upright, from y 0 to h: radius r0 at its foot, r1 at its top)
float sdCone(vec3 p, float h, float r0, float r1) {
    vec2 q = vec2(length(p.xz), p.y);
    vec2 k1 = vec2(r1, h), k2 = vec2(r1 - r0, h);
    vec2 ca = vec2(q.x - min(q.x, q.y < h * 0.5 ? r0 : r1), abs(q.y - h * 0.5) - h * 0.5);
    vec2 cb = q - vec2(r0, 0.0) + k2 * clamp(dot(vec2(r0, 0.0) - q, k2) / dot(k2, k2), 0.0, 1.0);
    float sg = (cb.x < 0.0 && ca.y < 0.0) ? -1.0 : 1.0;
    return sg * sqrt(min(dot(ca, ca), dot(cb, cb)));
}

float sdCylY(vec3 p, float r, float y0, float y1) {
    vec2 d = vec2(length(p.xz) - r, abs(p.y - (y0 + y1) * 0.5) - (y1 - y0) * 0.5);
    return min(max(d.x, d.y), 0.0) + length(max(d, 0.0));
}

// the treasure chest's lid: how open (0 .. 1) - lifting every seven seconds or so, a burst of bubbles, closing
float chestCycle(float t) { return fract(t / 7.0 + extra.x * 3.0); }
float chestLid(float t) {
    float c = chestCycle(t);
    return smoothstep(0.0, 0.07, c) * (1.0 - smoothstep(0.34, 0.44, c));
}

// sea pickle k: where it stands (x, z from the middle), its height
vec3 pickle(int k) {
    return k == 0 ? vec3(0.0, 0.0, 0.052) : k == 1 ? vec3(0.03, 0.014, 0.04) : k == 2 ? vec3(-0.026, 0.02, 0.034) : vec3(0.008, -0.03, 0.044);
}

// seagrass blade j: its foot (x, z from the middle), height, phase
vec4 grass(int j) {
    float fj = float(j), a = fj * 2.4 + extra.x * 7.0, r = 0.012 + 0.03 * hash11(fj * 5.1 + 2.0);
    return vec4(r * cos(a), r * sin(a), 0.2 + 0.17 * hash11(fj * 3.7 + 1.0), fj * 1.9);
}

// its centre line at u (0 foot .. 1 tip): swaying, a wave running up it
vec3 grassAt(vec4 b, float u, float t) {
    float sw = (0.012 + 0.03 * u) * u * sin(t * 1.1 + b.w - u * 2.2), sw2 = 0.6 * (0.01 + 0.02 * u) * u * cos(t * 0.8 + b.w * 1.3 - u * 1.7);
    vec2 out2 = normalize(b.xy + vec2(1e-4)) * 0.03 * u * u; // (leaning out from the clump)
    return vec3(b.x + out2.x + sw, b.z * u, b.y + out2.y + sw2);
}

// how far p (the bowl's space) is from it; part: 0 stone, 1 a roof, 2 wood, 3 gold, 4 a pickle, 5 a pickle's glowing tip,
// 6 seagrass; along: up a blade (seagrass) / which pickle
float ornSDF(vec3 p, float t, out int part, out float along) {
    float S = ornScale();
    vec3 o = (p - vec3(0.5, floorY(), 0.5)) / S;
    part = 0;
    along = 0.0;
    float d = 1e9;
    if (gOrn == 1) {
        // the keep: a block of wall, a tall round tower rising from its middle (crenellated), two small towers with pointed roofs
        d = sdBox(o - vec3(0.0, 0.03, 0.0), vec3(0.034, 0.045, 0.024)) - 0.002;
        d = min(d, sdCylY(o, 0.024, 0.0, 0.13));
        vec3 c = o - vec3(0.0, 0.13, 0.0);
        float ang = atan(c.z, c.x), sec = 6.2831853 / 8.0;
        float a2 = mod(ang + sec * 0.5, sec) - sec * 0.5;
        vec3 cq = vec3(length(c.xz) * cos(a2), c.y, length(c.xz) * sin(a2));
        d = min(d, sdBox(cq - vec3(0.024, 0.008, 0.0), vec3(0.006, 0.008, 0.0075)));
        d = min(d, sdCylY(c, 0.029, -0.004, 0.002)); // (the walkway's lip)
        for (int k = 0; k < 2; k++) {
            vec3 q = o - vec3(k == 0 ? -0.043 : 0.043, 0.0, 0.0);
            float tw = sdCylY(q, 0.016, 0.0, 0.09);
            if (tw < d) { d = tw; part = 0; }
            float rf = sdCone(q - vec3(0.0, 0.09, 0.0), 0.045, 0.021, 0.0);
            if (rf < d) { d = rf; part = 1; }
        }
        // (the battlements along the wall's top)
        vec3 bq = o - vec3(0.0, 0.077, 0.0);
        bq.x = mod(bq.x + 0.0075, 0.015) - 0.0075;
        float bt = max(sdBox(bq, vec3(0.0042, 0.006, 0.026)), abs(o.x) - 0.036);
        if (bt < d) { d = bt; part = 0; }
    } else if (gOrn == 2) {
        for (int k = 0; k < 4; k++) {
            if (k >= gPickles) break;
            vec3 pk = pickle(k);
            vec3 q = o - vec3(pk.x, 0.0, pk.y);
            float body = sdSeg(q, vec3(0.0, 0.0, 0.0), vec3(0.0, pk.z - 0.012, 0.0)) - 0.0115;
            // (its ribs: a little fluting round it)
            body += 0.0012 * sin(atan(q.z, q.x) * 6.0);
            if (body < d) { d = body; part = q.y > pk.z - 0.018 ? 5 : 4; along = float(k); }
            float wick = sdSeg(q, vec3(0.0, pk.z - 0.006, 0.0), vec3(0.0, pk.z + 0.004, 0.0)) - 0.003;
            if (wick < d) { d = wick; part = 5; along = float(k); }
        }
    } else if (gOrn == 3) {
        // a little chest, turned a bit, half sunk in the gravel; its lid hinged at the back, lifting
        float ca = 0.45, cs = cos(ca), sn = sin(ca);
        vec3 q = vec3(cs * o.x - sn * o.z, o.y + 0.006, sn * o.x + cs * o.z);
        d = sdBox(q - vec3(0.0, 0.021, 0.0), vec3(0.04, 0.021, 0.026)) - 0.0015;
        part = 2;
        float open = chestLid(t) * 0.95;
        vec3 l = q - vec3(0.0, 0.0435, -0.0275); // (about its hinge)
        float lc = cos(open), ls = sin(open);
        l = vec3(l.x, lc * l.y + ls * l.z, -ls * l.y + lc * l.z);
        vec3 lb = l - vec3(0.0, 0.0, 0.0275);
        float lid = max(sdCylY(vec3(lb.y, lb.x, lb.z), 0.0285, -0.0405, 0.0405), -lb.y); // (a rounded top: half a log on its side)
        lid = min(lid, sdBox(lb - vec3(0.0, 0.002, 0.0), vec3(0.0405, 0.002, 0.0275)));
        if (lid < d) d = lid;
        // (gold: its bands, corners and lock; inside, glinting coins)
        float ax = abs(q.x);
        bool band = (ax > 0.024 && ax < 0.03) || ax > 0.037;
        if (band || (abs(q.x) < 0.006 && q.z > 0.02 && q.y > 0.03 && q.y < 0.05)) part = 3;
        if (lid > d - 0.0001 && lid < d + 0.0001) { // (on the lid)
            float lx = abs(lb.x);
            if ((lx > 0.024 && lx < 0.03) || lx > 0.037) part = 3;
        }
        if (open > 0.15 && q.y > 0.0425 && abs(q.x) < 0.036 && abs(q.z) < 0.022 && d > -0.001) part = 3; // (its coins, seen with the lid up)
    } else if (gOrn == 4) {
        for (int j = 0; j < 7; j++) {
            vec4 b = grass(j);
            if (abs(o.x - b.x) > 0.09 || abs(o.z - b.y) > 0.09 || o.y > b.z + 0.02) continue;
            vec3 prev = grassAt(b, 0.0, t) - vec3(0.0, 0.02, 0.0);
            for (int k = 1; k <= 4; k++) {
                float u = float(k) / 4.0;
                vec3 q = grassAt(b, u, t);
                float r = mix(0.0055, 0.0018, u);
                float dd = sdSeg(o, prev, q) - r;
                if (dd < d) { d = dd; part = 6; along = (float(k) - 1.0 + clamp(dot(o - prev, q - prev) / dot(q - prev, q - prev), 0.0, 1.0)) / 4.0; }
                prev = q;
            }
        }
    }
    return d * S;
}

float ornTop() {
    return floorY() + (gOrn == 1 ? 0.14 : gOrn == 2 ? 0.065 : gOrn == 3 ? 0.11 : 0.4) * ornScale();
}

vec3 ornColour(int part, vec3 o, float along, float t) {
    if (part == 0) { // stone bricks: grey, mortar lines, a little moss low down
        vec2 bp = vec2(atan(o.z, o.x) * 0.03 + o.x * 0.6, o.y);
        float row = floor(bp.y / 0.012);
        float bx = fract((o.x + o.z * 0.7 + row * 0.0075) / 0.015), by = fract(bp.y / 0.012);
        float mortar = step(0.88, by) + step(0.9, bx);
        vec3 c = mix(vec3(0.5, 0.5, 0.48), vec3(0.62, 0.61, 0.58), hash11(row * 7.0 + floor((o.x + o.z * 0.7 + row * 0.0075) / 0.015) * 3.0));
        c = mix(c, vec3(0.33, 0.33, 0.32), clamp(mortar, 0.0, 1.0) * 0.6);
        c = mix(c, vec3(0.28, 0.42, 0.2), smoothstep(0.03, 0.0, o.y) * 0.6);
        // (its door and windows: dark)
        if (abs(o.x) < 0.009 && o.y < 0.03 + 0.004 * cos(o.x * 170.0) && abs(o.z) > 0.02) c = vec3(0.05, 0.04, 0.035);
        if (length(o.xz) < 0.026 && o.y > 0.085 && o.y < 0.105 && abs(sin(atan(o.z, o.x) * 2.0)) < 0.18) c = vec3(0.05, 0.04, 0.035);
        return c;
    }
    if (part == 1) return mix(vec3(0.42, 0.12, 0.1), vec3(0.62, 0.2, 0.14), fract(o.y * 160.0) * 0.5); // (red roofs, tiled)
    if (part == 2) { // wood: dark oak planks
        float plank = fract(o.y / 0.011 + 0.3);
        vec3 c = mix(vec3(0.3, 0.18, 0.09), vec3(0.42, 0.26, 0.13), 0.5 + 0.5 * sin(o.x * 300.0 + o.y * 40.0));
        return c * (0.8 + 0.2 * smoothstep(0.0, 0.12, plank) * smoothstep(1.0, 0.88, plank));
    }
    if (part == 3) return vec3(0.95, 0.72, 0.22); // gold
    if (part == 4 || part == 5) { // a sea pickle: olive green, ribbed; its tip glowing
        vec3 c = mix(vec3(0.3, 0.42, 0.12), vec3(0.42, 0.55, 0.18), 0.5 + 0.5 * sin(atan(o.z - pickle(int(along)).y, o.x - pickle(int(along)).x) * 6.0));
        return c;
    }
    return mix(vec3(0.1, 0.35, 0.1), vec3(0.35, 0.7, 0.25), along); // seagrass: deep at its foot, bright up top
}

// how bright the sea pickles' glow (0 .. 1: in the dark, brighter)
float pickleGlow(float light) {
    return mix(1.0, 0.55, light) * (0.85 + 0.15 * sin(TankTime * 1.3 + extra.x * 9.0));
}


float caustic(vec2 p, float t) {
    vec2 q = p * 6.0;
    float c = 0.0;
    for (int k = 0; k < 2; k++) {
        q += vec2(sin(q.y * 1.3 + t * 0.9), cos(q.x * 1.1 - t * 0.8)) * 0.6;
        c += 0.5 / (1.0 + 8.0 * abs(sin(q.x) * sin(q.y)));
    }
    return clamp(c - 0.3, 0.0, 1.0);
}

vec3 gravelColour(vec2 p) {
    vec2 g = p * 16.0;
    vec2 i = floor(g), f = fract(g);
    float best = 9.0, edge = 9.0;
    vec2 id = i;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 o = vec2(x, y);
            vec2 r = o + hash22(i + o) * 0.8 + 0.1 - f;
            float d = dot(r, r);
            if (d < best) { edge = best; best = d; id = i + o; }
            else if (d < edge) edge = d;
        }
    }
    float h = hash12(id * 1.7);
    vec3 c;
    if (gShape == 0) { // (bright aquarium gravel)
        c = h < 0.25 ? vec3(0.95, 0.45, 0.6) : h < 0.5 ? vec3(0.35, 0.6, 0.95) : h < 0.75 ? vec3(0.95, 0.9, 0.85) : vec3(0.95, 0.8, 0.3);
    } else {
        c = mix(vec3(0.42, 0.36, 0.28), vec3(0.78, 0.72, 0.6), h);
    }
    float rim = smoothstep(0.0, 0.25, sqrt(edge) - sqrt(best));
    return c * (0.55 + 0.45 * rim);
}

// the slim tank's backdrop: a painted underwater scene
vec3 backdrop(vec3 p) {
    float yy = p.y / gH;
    vec3 c = mix(vec3(0.05, 0.22, 0.32), vec3(0.3, 0.62, 0.72), yy);
    float hills = 0.25 + 0.1 * sin(p.x * 3.0 + extra.x * 9.0) + 0.06 * sin(p.x * 7.3);
    c = mix(c, vec3(0.08, 0.2, 0.16), smoothstep(hills + 0.01, hills - 0.01, yy) * 0.7);
    float weed = smoothstep(0.55, 0.5, abs(fract(p.x * 5.0 + 0.3 * sin(p.y * 4.0)) - 0.5) * 2.0) * step(yy, 0.45 + 0.3 * hash11(floor(p.x * 5.0)));
    c = mix(c, vec3(0.1, 0.3, 0.15), weed * 0.5);
    return c;
}

void main() {
    gShape = int(info.x + 0.5);
    gW = info.y;
    gH = info.z;
    if (gShape == 0) {
        int iw = int(info.w + 0.5);
        gOrn = (iw >> 2) & 7;
        gPickles = ((iw >> 5) & 3) + 1;
    }
    if (slot > 0.5 && ItemMode < 0.5) {
        int o = (int(slot + 0.5) - 1) * 8;
        gTap = vec4(TankEv[o], TankEv[o + 1], TankEv[o + 2], TankEv[o + 3]);
        gFood = vec4(TankEv[o + 4], TankEv[o + 5], TankEv[o + 6], TankEv[o + 7]);
    }
    float t = TankTime + extra.x * 60.0;
    float light = clamp(extra.y, 0.0, 1.0);
    float lit = gShape == 0 ? max(light, 0.22) : max(light, 0.62); // (the tanks have a lamp; the bowl doesn't)

    vec3 ro = lp;
    vec3 rd = normalize(lray);

    // the slim tank's frame: where the box's face isn't the glass front
    if (gShape == 2 && (lp.x < 0.0625 || lp.x > gW - 0.0625 || lp.y < 0.0625 || lp.y > gH - 0.0625 || lp.z < SLIM_D - 0.002)) {
        vec3 n = lp.z < SLIM_D - 0.002 ? (lp.x < 0.01 ? vec3(-1, 0, 0) : lp.x > gW - 0.01 ? vec3(1, 0, 0) : lp.y > gH - 0.01 ? vec3(0, 1, 0) : vec3(0, -1, 0)) : vec3(0, 0, 1);
        float sh = 0.55 + 0.45 * max(dot(n, normalize(vec3(0.3, 1.0, 0.6))), 0.0);
        vec3 metal = vec3(0.13, 0.13, 0.14) * sh * max(light, 0.25) + vec3(0.25) * pow(max(dot(reflect(rd, n), normalize(vec3(0.3, 1.0, 0.6))), 0.0), 30.0);
        fragColor = vec4(metal, 1.0);
        return;
    }

    vec2 tc = container(ro, rd);
    float t0 = max(tc.x, 0.0), t1 = tc.y;
    if (t1 <= t0) {
        discard;
    }
    float wt = waterTop(), fy = floorY();

    // ---- what the ray meets first: the gravel, the back, a plant, a fish ----
    float hitT = 1e9;
    int what = 0; // 1 gravel, 2 back, 3 plant, 4 fish
    if (rd.y < 0.0) {
        float tf = (fy - ro.y) / rd.y;
        if (tf > t0 && tf < t1) { hitT = tf; what = 1; }
    }
    if (gShape == 2 && t1 < hitT) { hitT = t1; what = 2; }
    if (gShape != 2 && (ro + rd * t0).y < fy) { hitT = t0; what = 1; } // (seen through the glass, into the gravel)
    // (the bowl's bottom inside the gravel: gravel too)
    if (gShape != 2 && what == 0) {
        vec3 pe = ro + rd * t1;
        if (pe.y < fy + 0.005) { hitT = t1; what = 1; }
    }
    // plants: traced through the water
    float plantAlong = 0.0;
    {
        float tm = t0, tEnd = min(hitT, t1);
        for (int k = 0; k < 48; k++) {
            if (tm >= tEnd) break;
            vec3 p = ro + rd * tm;
            if (p.y > wt + 0.05) { // (above the plants, rising: done; else skip down)
                if (rd.y >= 0.0) break;
                tm += max((p.y - wt) / -rd.y, 0.01);
                continue;
            }
            float along;
            float d = plantSDF(p, t, along);
            if (d < 0.0015) { hitT = tm; what = 3; plantAlong = along; break; }
            tm += max(d * 0.85, 0.002);
        }
    }
    // the fishbowl's ornament: traced inside a cylinder round it
    int ornPart = 0;
    float ornAlong = 0.0;
    if (gOrn != 0) {
        vec2 oc2 = ro.xz - vec2(0.5), d2 = rd.xz;
        float R = (gOrn == 4 ? 0.1 : 0.075) * ornScale();
        float a = dot(d2, d2), b = dot(oc2, d2), c = dot(oc2, oc2) - R * R, h = b * b - a * c;
        if (h > 0.0 && a > 1e-8) {
            h = sqrt(h);
            vec2 ys = slab(ro.y, rd.y, fy - 0.02, ornTop() + 0.005);
            float f0 = max(max((-b - h) / a, ys.x), t0), f1 = min(min((-b + h) / a, ys.y), min(hitT, t1));
            float tm = f0;
            for (int k = 0; k < 64; k++) {
                if (tm >= f1) break;
                int part;
                float along;
                float d = ornSDF(ro + rd * tm, t, part, along);
                if (d < 0.0006) { hitT = tm; what = 6; ornPart = part; ornAlong = along; break; }
                tm += max(d * 0.8, 0.0006);
            }
        }
    }
    // fish: each traced only as far as the nearest found so far
    int fishI = -1;
    {
        int n = fishCount();
        for (int i = 0; i < 12; i++) {
            if (i >= n) break;
            int kind;
            vec3 c, fwd, up, side;
            float size;
            tankFish(i, t, kind, c, fwd, up, side, size);
            Species sp = species(kind);
            float reach = size * (length(sp.body) + sp.tail.x * 2.5 + sp.tail.y * (kind == 15 ? 2.5 : 0.6) + sp.fin.z + sp.fin.y + 0.03);
            vec3 oc = ro - c;
            float bq = dot(oc, rd), cq = dot(oc, oc) - reach * reach, disc = bq * bq - cq;
            if (disc < 0.0) continue;
            float f0 = max(-bq - sqrt(disc), t0), f1 = min(-bq + sqrt(disc), min(hitT, t1));
            if (f0 >= f1) continue;
            vec3 lo = vec3(dot(oc, fwd), dot(oc, up), dot(oc, side)) / size;
            vec3 ld = vec3(dot(rd, fwd), dot(rd, up), dot(rd, side));
            if (isFish(kind)) { // a much tighter box round it, in its own frame (the aquariums' own): far less tracing
                float L = sp.body.x;
                float tallest = sp.body.y + max(sp.fin.y * 1.3, sp.body.y * 0.45 * fishShape(kind).w) + (kind == 4 ? sp.body.y : 0.0);
                float xb = -(0.92 * L + 2.3 * sp.tail.x) - 0.01, xf = 1.2 * L;
                float bigP = kind == 10 || kind == 16 || kind == 19 ? 1.7 : 1.0;
                float zb = max(sp.body.z, 0.85 * sp.body.z + 0.4 * L * bigP) + 0.35 * L + 0.01 + (kind == 18 ? 0.3 * sp.fin.y : 0.0);
                float yb = max(max(tallest, 1.25 * sp.tail.y), kind == 7 ? 1.2 * sp.body.y : 0.0) + (kind == 16 ? 0.3 * L : 0.0) + 0.01;
                vec3 lds = mix(ld, vec3(1.0e-6), lessThan(abs(ld), vec3(1.0e-6)));
                vec3 ta = (vec3(xb, -yb, -zb) - lo) / lds, tb = (vec3(xf, yb, zb) - lo) / lds;
                vec3 tn = min(ta, tb), tx = max(ta, tb);
                f0 = max(f0, max(max(tn.x, tn.y), tn.z) * size);
                f1 = min(f1, min(min(tx.x, tx.y), tx.z) * size);
                if (f0 >= f1) continue;
            }
            float wave, flap;
            tankSwim(i, kind, sp, t, wave, flap);
            float tm = f0;
            int part;
            vec3 q;
            for (int k = 0; k < 64; k++) {
                float dd = fishSDF(kind, sp, lo + ld * (tm / size), wave, flap, gSqueeze, part, q) * size;
                if (dd < 0.0006) { hitT = tm; what = 4; fishI = i; break; }
                tm += max(dd * 0.75, 0.0006);
                if (tm > f1) break;
            }
        }
    }

    // food: its flakes, drifting down
    int flakeK = -1;
    if (gFood.z >= 0.0) {
        for (int k = 0; k < FLAKES; k++) {
            if (!flakeShown(k, gFood.z)) continue;
            vec3 oc = ro - flakeAt(k, gFood.z);
            float fr = 0.011;
            float b = dot(oc, rd), cq = dot(oc, oc) - fr * fr, h = b * b - cq;
            if (h <= 0.0) continue;
            float tf = -b - sqrt(h);
            if (tf > t0 && tf < min(hitT, t1)) { hitT = tf; what = 5; flakeK = k; }
        }
    }

    vec3 sunDir = normalize(vec3(0.25, 1.0, 0.35));
    vec3 col = vec3(0.0);
    float alpha = 0.0;
    vec3 hitCol = vec3(0.0);
    bool opaque = what != 0;
    float tEnd = opaque ? hitT : t1;
    vec3 hp = ro + rd * tEnd;
    if (what == 1) {
        hitCol = gravelColour(hp.xz) * (0.7 + 0.6 * caustic(hp.xz, t) * smoothstep(0.0, 0.6, wt - fy)) * lit;
    } else if (what == 2) {
        vec3 b = backdrop(hp);
        if (hp.z > 0.03) b *= 0.55; // (the tank's inner sides and bottom)
        hitCol = b * lit;
    } else if (what == 3) {
        vec3 g = mix(vec3(0.08, 0.3, 0.07), vec3(0.35, 0.72, 0.22), plantAlong);
        hitCol = g * (0.65 + 0.35 * plantAlong + 0.3 * caustic(hp.xz, t)) * lit;
    } else if (what == 4) {
        int kind;
        vec3 c, fwd, up, side;
        float size;
        tankFish(fishI, t, kind, c, fwd, up, side, size);
        Species sp = species(kind);
        float wave, flap;
        tankSwim(fishI, kind, sp, t, wave, flap);
        float fi = float(fishI);
        vec3 oc = ro - c;
        vec3 lo = vec3(dot(oc, fwd), dot(oc, up), dot(oc, side)) / size;
        vec3 ld = vec3(dot(rd, fwd), dot(rd, up), dot(rd, side));
        vec3 pl = lo + ld * (hitT / size);
        int part;
        vec3 q;
        fishSDF(kind, sp, pl, wave, flap, gSqueeze, part, q);
        float ee = max(0.0007, 0.008 * min(sp.body.x, sp.body.y));
        vec2 e = vec2(ee, -ee);
        int dt2;
        vec3 dq;
        vec3 g = e.xyy * fishSDF(kind, sp, pl + e.xyy, wave, flap, gSqueeze, dt2, dq) + e.yyx * fishSDF(kind, sp, pl + e.yyx, wave, flap, gSqueeze, dt2, dq)
               + e.yxy * fishSDF(kind, sp, pl + e.yxy, wave, flap, gSqueeze, dt2, dq) + e.xxx * fishSDF(kind, sp, pl + e.xxx, wave, flap, gSqueeze, dt2, dq);
        vec3 n = normalize(fwd * g.x + up * g.y + side * g.z);
        vec3 base = fishColour(kind, q, part, hash11(fi * 13.3 + extra.x * 5.0));
        bool isEye = false;
        if (isFish(kind) && part == 0 && abs(q.z) > 0.55) {
            float er = sp.body.y * eyeScale(kind);
            vec2 ev = vec2((q.x - eyeAt(kind).x) * sp.body.x, (q.y - eyeAt(kind).y) * sp.body.y) / er;
            float eyeD = length(ev);
            if (eyeD < 0.115) { isEye = true; base = eyeD < 0.07 ? vec3(0.015) : eyeRing(kind); }
            else if (eyeD < 0.13) base *= 0.6;
        }
        float diff = clamp(dot(n, sunDir) * 0.5 + 0.5, 0.0, 1.0);
        vec3 amb = mix(vec3(0.22, 0.32, 0.4), vec3(0.6, 0.75, 0.85), n.y * 0.5 + 0.5);
        vec3 shade = base * (amb * 0.85 + vec3(1.0, 0.97, 0.9) * diff * 0.8);
        shade += vec3(1.0) * pow(max(dot(n, normalize(sunDir - rd)), 0.0), isEye ? 120.0 : 40.0) * (isEye ? 1.2 : 0.4);
        shade += vec3(0.5, 0.8, 1.0) * pow(1.0 - max(dot(n, -rd), 0.0), 3.0) * 0.2;
        shade += vec3(0.6, 0.9, 1.0) * caustic(hp.xz, t) * max(n.y, 0.0) * 0.3;
        if (kind == 3 && part == 0 && abs(q.y - 0.12) < 0.13) shade += vec3(0.1, 0.6, 0.8) * 0.6; // (the neon stripe)
        hitCol = shade * lit;
    } else if (what == 6) { // the ornament: lit as the plants are - the sea pickles' tips glowing
        int dp;
        float da;
        vec2 e = vec2(0.0007, -0.0007);
        vec3 n = normalize(e.xyy * ornSDF(hp + e.xyy, t, dp, da) + e.yyx * ornSDF(hp + e.yyx, t, dp, da)
                         + e.yxy * ornSDF(hp + e.yxy, t, dp, da) + e.xxx * ornSDF(hp + e.xxx, t, dp, da));
        vec3 o = (hp - vec3(0.5, fy, 0.5)) / ornScale();
        vec3 base = ornColour(ornPart, o, ornAlong, t);
        float diff = clamp(dot(n, sunDir) * 0.5 + 0.5, 0.0, 1.0);
        vec3 amb = mix(vec3(0.22, 0.32, 0.4), vec3(0.6, 0.75, 0.85), n.y * 0.5 + 0.5);
        vec3 shade = base * (amb * 0.8 + vec3(1.0, 0.97, 0.9) * diff * 0.75) + vec3(0.6, 0.9, 1.0) * caustic(hp.xz, t) * max(n.y, 0.0) * 0.25;
        if (ornPart == 3) shade += vec3(1.0, 0.85, 0.5) * pow(max(dot(reflect(rd, n), sunDir), 0.0), 24.0) * 0.6; // (gold's shine)
        hitCol = shade * lit;
        if (gOrn == 2) { // (lit up by the pickles' glow, the nearer the brighter)
            hitCol += base * vec3(0.55, 0.75, 0.3) * pickleGlow(light) * 0.35;
            if (ornPart == 5) hitCol = mix(hitCol, vec3(0.92, 1.0, 0.6), pickleGlow(light) * 0.85);
        }
    } else if (what == 5) { // a flake of food: a crumb, warm brown, lit from above
        vec3 n = normalize(hp - flakeAt(flakeK, gFood.z));
        vec3 base = mix(vec3(0.55, 0.32, 0.14), vec3(0.85, 0.6, 0.3), hash11(float(flakeK) * 2.3 + gFood.w * 17.0));
        hitCol = base * (0.45 + 0.55 * clamp(dot(n, sunDir) * 0.5 + 0.5, 0.0, 1.0)) * lit;
    }

    // ---- the water between: how much of the way is under the surface ----
    float under = 0.0;
    {
        float a = t0, b = tEnd;
        float tw = abs(rd.y) > 1e-5 ? (wt - ro.y) / rd.y : 1e9;
        if (ro.y + rd.y * a > wt) a = rd.y < 0.0 ? max(a, tw) : b;
        if (ro.y + rd.y * b > wt) b = rd.y > 0.0 ? min(b, tw) : a;
        under = max(b - a, 0.0);
    }
    vec3 tint = gShape == 2 && (int(info.w + 0.5) & 3) == 2 ? vec3(0.25, 0.6, 0.7) : vec3(0.42, 0.66, 0.6);
    float absorb = gShape == 2 ? 2.2 : gShape == 1 ? 1.4 / pow(gW, 0.8) : 1.4; // (a wide tank no murkier for being wide)
    float T = exp(-under * absorb);
    vec3 waterCol = tint * lit * 0.55;
    if (opaque) {
        col = hitCol * T + waterCol * (1.0 - T);
        alpha = 1.0;
    } else {
        col = waterCol * (1.0 - T);
        alpha = (1.0 - T) * 0.85;
    }

    // ---- the surface, crossed on the way (from above: sky in it, ripples; from below: silvery) ----
    if (abs(rd.y) > 1e-4) {
        float ts = (wt - ro.y) / rd.y;
        if (ts > t0 && ts < tEnd) {
            vec3 sp = ro + rd * ts;
            vec2 rip = vec2(sin(sp.x * 40.0 + t * 2.0) + sin(sp.z * 33.0 - t * 1.7), cos(sp.z * 37.0 + t * 1.9) + cos(sp.x * 29.0 - t * 2.3)) * 0.04;
            vec3 n = normalize(vec3(rip.x, 1.0, rip.y));
            float f = 0.03 + 0.97 * pow(1.0 - abs(dot(n, rd)), 5.0);
            if (rd.y < 0.0) {
                vec3 sky = mix(vec3(0.55, 0.65, 0.75), vec3(0.85, 0.92, 1.0), max(reflect(rd, n).y, 0.0)) * lit;
                col = mix(col, sky, f * 0.6) + vec3(1.0) * pow(max(dot(reflect(rd, n), sunDir), 0.0), 80.0) * 0.5 * lit;
                alpha = max(alpha, f * 0.6 + 0.1);
            } else {
                col = mix(col, vec3(0.6, 0.8, 0.8) * lit, 0.35 + 0.4 * f);
                alpha = max(alpha, 0.5);
            }
        }
    }

    // ---- an air stone's bubbles, rising up the middle (the tall and slim tanks) ----
    if (gShape != 0) {
        vec3 src = gShape == 1 ? vec3(cylC().x, fy, cylC().y) : vec3(gW * 0.15 + 0.1, fy, SLIM_D * 0.4);
        float height = wt - fy;
        for (int k = 0; k < 10; k++) {
            float fk = float(k);
            float rise = fract(t * (0.18 + 0.05 * hash11(fk)) / max(height, 0.3) + hash11(fk * 7.3));
            vec3 bc = src + vec3(0.02 * sin(t * 3.0 + fk * 2.0), rise * height, 0.02 * cos(t * 2.5 + fk));
            float br = 0.008 + 0.006 * hash11(fk * 3.1);
            vec3 oc = ro - bc;
            float b = dot(oc, rd), c = dot(oc, oc) - br * br, h = b * b - c;
            if (h > 0.0) {
                float tb = -b - sqrt(h);
                if (tb > t0 && tb < tEnd) {
                    vec3 bn = normalize(oc + rd * tb);
                    float rim = pow(1.0 - abs(dot(bn, rd)), 2.0);
                    col += vec3(0.8, 0.95, 1.0) * (0.15 + 0.6 * rim) * lit;
                    alpha = max(alpha, 0.25 + 0.5 * rim);
                }
            }
        }
    }

    // ---- the sea pickles' glow, softly lighting the water round them ----
    if (gOrn == 2) {
        vec3 gc = vec3(0.5, floorY() + 0.045 * ornScale(), 0.5);
        vec3 oc = gc - ro;
        float tc = clamp(dot(oc, rd), t0, tEnd);
        float dd = length(ro + rd * tc - gc);
        float halo = exp(-dd * dd / 0.012) * pickleGlow(light) * (0.18 + 0.05 * float(gPickles)) * (1.0 - 0.6 * light);
        col += vec3(0.55, 0.85, 0.35) * halo;
        alpha = max(alpha, min(halo * 0.9, 0.8));
    }
    // ---- the treasure chest's bubbles: a burst as its lid lifts, wobbling up to the surface ----
    if (gOrn == 3) {
        float cyc = chestCycle(t) * 7.0;
        for (int k = 0; k < 9; k++) {
            float fk = float(k);
            float age = cyc - 0.35 - fk * 0.18 - 0.1 * hash11(fk * 3.3);
            if (age < 0.0 || age > 3.0) continue;
            float rise = min(age * (0.12 + 0.03 * hash11(fk)), wt - fy - 0.1);
            vec3 bc = vec3(0.5 + 0.02 * sin(fk * 2.3) + 0.008 * sin(t * 4.0 + fk), fy + 0.095 + rise, 0.5 - 0.006 + 0.02 * cos(fk * 1.7) + 0.008 * cos(t * 3.5 + fk));
            if (bc.y >= wt - 0.012) continue;
            float br = 0.005 + 0.004 * hash11(fk * 3.1);
            vec3 oc = ro - bc;
            float b = dot(oc, rd), c = dot(oc, oc) - br * br, h = b * b - c;
            if (h > 0.0) {
                float tb = -b - sqrt(h);
                if (tb > t0 && tb < tEnd) {
                    vec3 bn = normalize(oc + rd * tb);
                    float rim = pow(1.0 - abs(dot(bn, rd)), 2.0);
                    col += vec3(0.8, 0.95, 1.0) * (0.15 + 0.6 * rim) * lit;
                    alpha = max(alpha, 0.25 + 0.5 * rim);
                }
            }
        }
    }

    // ---- the glass: a sheen, a highlight ----
    {
        vec3 pe = ro + rd * t0;
        bool onGlass = gShape == 2 || (gShape == 0 ? pe.y < 0.69 : (pe.y > 0.13 && pe.y < gH - 0.13));
        if (onGlass) {
            vec3 n = glassNormal(pe);
            float cosv = abs(dot(n, rd));
            float fres = 0.04 + 0.5 * pow(1.0 - cosv, 4.0);
            vec3 rf = reflect(rd, n);
            vec3 sky = mix(vec3(0.3, 0.32, 0.35), vec3(0.8, 0.88, 1.0), smoothstep(-0.2, 0.6, rf.y)) * max(light, 0.3);
            float spec = pow(max(dot(rf, normalize(vec3(0.4, 1.0, 0.3))), 0.0), 60.0);
            col = col * (1.0 - fres) + sky * fres + vec3(spec) * 0.7 * max(light, 0.3);
            alpha = clamp(alpha + fres * (1.0 - alpha) + spec * 0.5, 0.0, 1.0);
            alpha = max(alpha, 0.06);
            if (gShape == 0) { // (the bowl's rim: a thicker lip of glass)
                float lip = smoothstep(0.66, 0.69, pe.y);
                col += vec3(0.6, 0.7, 0.75) * lip * 0.4 * max(light, 0.3);
                alpha = max(alpha, lip * 0.5);
            }
        }
    }
    fragColor = vec4(clamp(col, 0.0, 1.0), clamp(alpha, 0.0, 1.0));
}
