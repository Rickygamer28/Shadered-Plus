#version 150

// Shadered+'s jellyfish tank (our own code): the view ray goes through the glass into blue water lit from above,
// past rising bubbles, and finds the jellyfish - pulsing bells with frilly arms and long trailing tentacles, drifting
// slowly up and down, glowing. Everything in px, the tank's box from (2, 3.3, 2) to (14, 29, 14).

in vec3 wray;
in vec3 lpos;
in float lit;
in vec4 vColor;
flat in float slot;
flat in float kind;

uniform float JellyTime;
uniform float JellyBeat;    // the music near (0 none .. 1): the bells pulse harder, glow brighter
uniform float JellyEv[64];  // per slot: a tap on the glass (x, y, z in pixels, seconds ago or -1) - client/TankEvents

out vec4 fragColor;

const vec3 LO = vec3(2.0, 3.3, 2.0);
const vec3 HI = vec3(14.0, 29.0, 14.0);

float hash1(float n) {
    return fract(sin(n * 12.9898) * 43758.5453);
}

float sdEllipsoid(vec3 p, vec3 r) {
    float k0 = length(p / r);
    float k1 = length(p / (r * r));
    return k0 * (k0 - 1.0) / max(k1, 1e-6);
}

vec2 boxHit(vec3 ro, vec3 rd, vec3 lo, vec3 hi) {
    vec3 inv = 1.0 / rd;
    vec3 a = (lo - ro) * inv, b = (hi - ro) * inv;
    vec3 n = min(a, b), f = max(a, b);
    return vec2(max(max(n.x, n.y), n.z), min(min(f.x, f.y), f.z));
}

vec4 gTap = vec4(0.0, 0.0, 0.0, -1.0); // a tap on the glass: where (pixels), seconds ago (-1: none)
int gKind = 0; // which jellyfish: 0 moon jellies, 1 lion's manes, 2 comb jellies, 3 crystal jellies
vec3 gFood = vec3(0.0); // food sprinkled in: where (x, z, pixels), and how far they've gathered up to it (0 .. 1)
const vec3 GREEN = vec3(0.3, 1.0, 0.5); // (a crystal jelly's glowing ring)
int gZero = 0;  // 0, but not known to be when compiled: loops starting there stay loops (not copied out many times over)

// how hard a tap made jellyfish at p flinch, now (0 .. 1.5): a sudden squeeze, easing off
float flinch(vec3 p) {
    if (gTap.w < 0.0) return 0.0;
    float d = length(p - gTap.xyz);
    return smoothstep(0.0, 0.1, gTap.w) * exp(-gTap.w * 1.4) * clamp(7.0 / (d + 3.0), 0.0, 1.5);
}

// where jellyfish k is, how big, and how far through its pulse
vec4 jelly(int k, float t) {
    float fk = float(k);
    float ph = hash1(fk * 7.3) * 6.2831;
    float y = 16.5 + 8.0 * sin(t * 0.11 + ph) + 1.2 * sin(t * 0.37 + ph * 2.0);
    float x = 8.0 + 2.6 * sin(t * 0.17 + ph * 1.7);
    float z = 8.0 + 2.6 * cos(t * 0.13 + ph * 2.3);
    float size = 0.8 + 0.35 * hash1(fk * 3.1);
    if (gFood.z > 0.0) { // (fed: gathered up near the top, round where the food went in)
        float a = fk * 2.1 + t * 0.2;
        x = mix(x, gFood.x + 2.2 * cos(a), gFood.z * 0.8);
        z = mix(z, gFood.y + 2.2 * sin(a), gFood.z * 0.8);
        y = mix(y, 23.5 + 1.2 * sin(t * 0.5 + ph) - fk * 0.6, gFood.z);
    }
    if (gTap.w >= 0.0) { // (darting away from the tap, and up: a jellyfish's escape)
        vec3 p = vec3(x, y, z), away = p - gTap.xyz;
        float d = length(away) + 0.01, f = flinch(p);
        p += away / d * f * 2.2 + vec3(0.0, f * 2.6, 0.0);
        x = clamp(p.x, 4.5, 11.5);
        y = clamp(p.y, 7.0, 25.5);
        z = clamp(p.z, 4.5, 11.5);
    }
    return vec4(x, y, z, size);
}

// lion's manes: two big flat bells, slow beats, a thick mane of long hair-fine tentacles and curtains of frilly arms
vec2 manes(vec3 p, float t, vec2 res) {
    for (int k = gZero; k < 2; k++) {
        vec4 j = jelly(k, t);
        float s = j.w * 1.2;
        vec3 q = (p - j.xyz) / s;
        float pulse = sin(t * 1.4 + float(k) * 2.6) * (1.0 + 0.8 * JellyBeat) - 1.4 * flinch(j.xyz);
        vec3 bq = vec3(q.x, q.y - clamp(q.y, -13.0, 2.0), q.z);
        float bound = length(bq) - 4.3;
        if (bound > 0.6) {
            res.x = min(res.x, bound * s);
            continue;
        }
        vec3 r = vec3(2.9 * (1.0 + 0.08 * pulse), 1.3 * (1.0 - 0.12 * pulse), 2.9 * (1.0 + 0.08 * pulse));
        float bell = max(sdEllipsoid(q, r), -sdEllipsoid(q + vec3(0.0, 0.45, 0.0), r * vec3(0.86, 0.8, 0.86)));
        bell = max(bell, -q.y - 0.2) * s;
        if (bell < res.x) res = vec2(bell, 0.0);
        float tent = 1e9;
        for (int i = gZero; i < 12; i++) { // (two rows round the rim, hanging long and fine)
            float fi = float(i);
            float a = fi * 0.5236 + 0.26 * mod(fi, 2.0);
            float ring = mod(fi, 2.0) < 0.5 ? 0.9 : 0.72;
            vec3 A = vec3(cos(a) * r.x * ring, -0.15, sin(a) * r.z * ring);
            float L = 11.0 + 2.0 * hash1(fi * 5.7 + float(k));
            float u = clamp((A.y - q.y) / L, 0.0, 1.0);
            vec3 C = A + vec3(sin(u * 3.0 - t * 1.1 + a) * 1.2 * u, -u * L, cos(u * 2.6 - t * 0.9 + a) * 1.2 * u);
            C.xz *= 1.0 - 0.3 * u;
            tent = min(tent, length(q - C) - 0.085 * (1.0 - 0.4 * u));
        }
        for (int i = gZero; i < 4; i++) { // (the arms: wide, ruffled curtains)
            float a = float(i) * 1.571 + t * 0.15;
            float L = 7.0;
            float u = clamp((-0.3 - q.y) / L, 0.0, 1.0);
            vec3 C = vec3(cos(a) * 0.6, -0.3 - u * L, sin(a) * 0.6) + vec3(sin(u * 4.0 - t * 1.0 + a), 0.0, cos(u * 3.4 - t * 0.8 + a)) * 0.6 * u;
            tent = min(tent, length(q - C) - 0.4 * (1.0 - 0.55 * u) - 0.1 * sin(u * 34.0 + a * 3.0) * sin(atan(q.z - C.z, q.x - C.x) * 5.0));
        }
        tent *= s * 0.8;
        if (tent < res.x) res = vec2(tent, 1.0);
    }
    return res;
}

// comb jellies: little clear eggs that glide without beating (their combs row them along), two fine trailing tentacles
vec2 combs(vec3 p, float t, vec2 res) {
    for (int k = gZero; k < 3; k++) {
        vec4 j = jelly(k, t);
        float s = j.w * 0.85;
        vec3 q = (p - j.xyz) / s;
        vec3 bq = vec3(q.x, q.y - clamp(q.y, -7.5, 2.2), q.z);
        float bound = length(bq) - 2.4;
        if (bound > 0.6) {
            res.x = min(res.x, bound * s);
            continue;
        }
        float squeeze = 1.0 - 0.25 * flinch(j.xyz);
        vec3 e = vec3(q.x * (1.0 + 0.07 * q.y), q.y, q.z * (1.0 + 0.07 * q.y)); // (an egg: wider at the bottom)
        float body = sdEllipsoid(e, vec3(1.45 * squeeze, 2.2, 1.45 * squeeze)) * s;
        if (body < res.x) res = vec2(body, 0.0);
        float tent = 1e9;
        for (int i = gZero; i < 2; i++) {
            float side = i == 0 ? -1.0 : 1.0;
            vec3 A = vec3(side * 1.1, -0.6, 0.0);
            float L = 6.5;
            float u = clamp((A.y - q.y) / L, 0.0, 1.0);
            vec3 C = A + vec3(side * (0.9 * u + 0.5 * sin(u * 4.0 - t * 1.3 + side)) * u, -u * L, 0.7 * sin(u * 3.0 - t + side * 2.0) * u);
            tent = min(tent, length(q - C) - 0.07 * (1.0 - 0.5 * u));
        }
        tent *= s * 0.8;
        if (tent < res.x) res = vec2(tent, 1.0);
    }
    return res;
}

// the scene: x = distance, y = what (0 bell, 1 arms / tentacles, 2 bubble)
vec2 scene(vec3 p, float t) {
    vec2 res = vec2(1e9, 0.0);
    if (gKind == 1) res = manes(p, t, res);
    else if (gKind == 2) res = combs(p, t, res);
    else for (int k = 0; k < 3; k++) {
        vec4 j = jelly(k, t);
        float s = j.w;
        vec3 q = (p - j.xyz) / s;
        // (its pulse: harder with the music; a tap squeezes it shut)
        float pulse = sin(t * 2.1 + float(k) * 2.0) * (1.0 + 0.8 * JellyBeat) - 1.4 * flinch(j.xyz);
        vec3 bq = vec3(q.x, q.y - clamp(q.y, -10.0, 2.0), q.z); // (far from this one: skip it)
        float bound = length(bq) - 3.7;
        if (bound > 0.6) {
            res.x = min(res.x, bound * s);
            continue;
        }
        bool crystal = gKind == 3; // (a crystal jelly: a wider, flatter bell, more and finer tentacles)
        vec3 r = crystal ? vec3(2.6 * (1.0 + 0.08 * pulse), 1.25 * (1.0 - 0.12 * pulse), 2.6 * (1.0 + 0.08 * pulse))
                         : vec3(2.3 * (1.0 + 0.1 * pulse), 1.7 * (1.0 - 0.14 * pulse), 2.3 * (1.0 + 0.1 * pulse));
        float bell = max(sdEllipsoid(q, r), -sdEllipsoid(q + vec3(0.0, 0.55, 0.0), r * vec3(0.84, 0.82, 0.84)));
        bell = max(bell, -q.y - 0.25) * s;
        if (bell < res.x) res = vec2(bell, 0.0);
        // long thin tentacles from the rim, trailing and swaying
        float tent = 1e9;
        int tents = crystal ? 10 : 6;
        for (int i = 0; i < tents; i++) {
            float a = float(i) * (6.2832 / float(tents)) + 0.3;
            vec3 A = vec3(cos(a) * r.x * 0.86, -0.15, sin(a) * r.z * 0.86);
            float L = 9.0;
            float u = clamp((A.y - q.y) / L, 0.0, 1.0);
            vec3 C = A + vec3(sin(u * 4.0 - t * 1.6 + a) * 0.9 * u, -u * L, cos(u * 3.5 - t * 1.3 + a) * 0.9 * u);
            C.xz *= 1.0 - 0.25 * u;
            tent = min(tent, length(q - C) - (crystal ? 0.07 : 0.11) * (1.0 - 0.5 * u));
        }
        // a few frilly arms under the middle
        for (int i = 0; i < 4; i++) {
            float a = float(i) * 1.571 + t * 0.2;
            float L = 5.0;
            float u = clamp((-0.3 - q.y) / L, 0.0, 1.0);
            vec3 C = vec3(cos(a) * 0.45, -0.3 - u * L, sin(a) * 0.45) + vec3(sin(u * 5.0 - t * 1.2 + a), 0.0, cos(u * 4.0 - t + a)) * 0.45 * u;
            tent = min(tent, length(q - C) - 0.3 * (1.0 - 0.6 * u) - 0.06 * sin(u * 30.0 + a * 3.0));
        }
        tent *= s * 0.8;
        if (tent < res.x) res = vec2(tent, 1.0);
    }
    // bubbles rising in four streams
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        vec2 c = vec2(3.6 + 8.8 * step(1.5, fi), 3.6 + 8.8 * mod(fi, 2.0));
        float sp = 4.0 + fi;
        float py = mod(p.y - t * sp + fi * 1.7, 2.4) - 1.2;
        vec3 q = vec3(p.x - c.x - 0.25 * sin(p.y * 1.3 + fi), py, p.z - c.y - 0.25 * cos(p.y * 1.1 + fi));
        float d = length(q) - 0.2 - 0.05 * fi;
        d = max(d, max(4.0 - p.y, p.y - 28.5));
        if (d < res.x) res = vec2(d, 2.0);
    }
    return res;
}

void main() {
    float t = JellyTime;
    gKind = int(kind + 0.5);
    gZero = min(int(JellyTime), 0);
    if (slot > 0.5) {
        int o = (int(slot + 0.5) - 1) * 8;
        gTap = vec4(JellyEv[o], JellyEv[o + 1], JellyEv[o + 2], JellyEv[o + 3]);
        float fed = JellyEv[o + 6]; // (seconds since it was fed, -1 not lately: gathering up for 3 seconds, drifting off after 30)
        if (fed >= 0.0) gFood = vec3(JellyEv[o + 4], JellyEv[o + 5], smoothstep(0.0, 3.0, fed) * smoothstep(40.0, 30.0, fed));
    }
    float g = clamp(lit, 0.0, 1.0);
    g = g * g * (3.0 - 2.0 * g);
    vec3 jc = vColor.rgb;
    vec3 rd = normalize(wray);
    vec3 ro = lpos;
    float tEnd = max(boxHit(ro, rd, LO, HI).y, 0.0);

    // march
    float tt = 0.02;
    vec2 hit = vec2(-1.0);
    float halo = 0.0;
    for (int i = 0; i < 64; i++) {
        vec3 p = ro + rd * tt;
        vec2 s = scene(p, t);
        if (s.y < 1.5) {
            halo += exp(-max(s.x, 0.0) * 0.9) * 0.012;
        }
        if (s.x < 0.03) {
            hit = vec2(tt, s.y);
            break;
        }
        tt += max(s.x * 0.8, 0.04);
        if (tt > tEnd) {
            break;
        }
    }
    float tw = hit.x > 0.0 ? hit.x : tEnd;
    vec3 pe = ro + rd * tw;

    // the water behind: deep blue, lighter up towards the lamp at the top, soft shafts of light; sand at the bottom
    vec3 deep = vec3(0.01, 0.03, 0.08), shallow = vec3(0.06, 0.32, 0.5);
    vec3 water = mix(deep, shallow, smoothstep(3.0, 29.0, pe.y) * (0.25 + 0.75 * g));
    float shafts = 0.5 + 0.5 * sin(pe.x * 0.9 + pe.z * 0.6 + t * 0.25) * sin(pe.x * 0.37 - pe.z * 0.8 - t * 0.17);
    water += vec3(0.05, 0.12, 0.14) * shafts * smoothstep(10.0, 29.0, pe.y) * g;
    vec3 col = water;
    if (hit.x < 0.0 && pe.y < LO.y + 0.05) { // (the sandy floor, with light rippling on it)
        float cs = 0.5 + 0.5 * sin(pe.x * 2.1 + t * 1.3) * sin(pe.z * 1.9 - t * 1.1);
        col = vec3(0.55, 0.5, 0.38) * (0.25 + 0.6 * g) + vec3(0.25, 0.35, 0.35) * cs * g * 0.6;
    }
    if (hit.x > 0.0) {
        vec3 n = vec3(0.0);
        for (int i = gZero; i < 3; i++) { // (the same six samples round it, in a loop: the scene written out twice, not six times)
            vec3 e = vec3(i == 0 ? 0.04 : 0.0, i == 1 ? 0.04 : 0.0, i == 2 ? 0.04 : 0.0);
            n[i] = scene(pe + e, t).x - scene(pe - e, t).x;
        }
        n = normalize(n);
        float fres = pow(1.0 - abs(dot(n, rd)), 2.0);
        if (hit.y > 1.5) { // a bubble: a bright silvery rim
            col = mix(water, vec3(0.8, 0.95, 1.0), 0.25 + 0.6 * fres);
        } else if (gKind == 2 && hit.y < 0.5) { // a comb jelly: clear, its eight rows of combs shimmering rainbow as they beat
            vec3 q = vec3(0.0);
            float best = 1e9;
            for (int k = 0; k < 3; k++) {
                vec4 j = jelly(k, t);
                vec3 d = (pe - j.xyz) / (j.w * 0.85);
                float dd = dot(d, d);
                if (dd < best) {
                    best = dd;
                    q = d;
                }
            }
            float a = atan(q.z, q.x) + t * 0.3;
            float rows = smoothstep(0.72, 0.97, cos(a * 8.0)) * smoothstep(-2.0, -1.1, q.y) * smoothstep(2.15, 1.3, q.y);
            float hue = fract(q.y * 0.35 + t * 0.9 + a * 0.16);
            vec3 rainbow = 0.5 + 0.5 * cos(6.2831 * (hue + vec3(0.0, 0.33, 0.67)));
            float beatWave = 0.5 + 0.5 * sin(q.y * 6.0 - t * 9.0 * (1.0 + 0.5 * JellyBeat));
            vec3 body = mix(water, jc * 0.3 + water * 0.7, 0.35) + vec3(0.3) * fres;
            col = body + rainbow * rows * (0.45 + 0.85 * beatWave) * (0.55 + 0.45 * g) * (1.0 + 0.4 * JellyBeat);
        } else if (gKind == 3 && hit.y < 0.5) { // a crystal jelly: clear as glass, a ring of green light round its rim, faint canals
            vec3 q = vec3(0.0);
            float best = 1e9;
            for (int k = 0; k < 3; k++) {
                vec4 j = jelly(k, t);
                vec3 d = (pe - j.xyz) / j.w;
                float dd = dot(d, d);
                if (dd < best) {
                    best = dd;
                    q = d;
                }
            }
            float rr = length(q.xz) / 2.6;
            float ring = smoothstep(0.74, 0.9, rr) * smoothstep(1.04, 0.94, rr) * smoothstep(-0.7, 0.0, q.y);
            float canal = smoothstep(0.9, 0.99, cos(atan(q.z, q.x) * 16.0)) * smoothstep(0.95, 0.5, rr) * smoothstep(0.2, 0.6, rr);
            float dots = smoothstep(0.75, 0.97, cos(atan(q.z, q.x) * 48.0)) * ring;
            vec3 body = mix(water, jc * 0.25 + water * 0.75, 0.3) + vec3(0.35) * fres;
            // (its green light its own: as bright in the dark, brighter fed or to music)
            col = body + GREEN * (ring * 1.3 + dots * 0.9 + canal * 0.3) * (1.0 + 0.4 * JellyBeat + 0.6 * gFood.z);
        } else {
            float glow = (0.45 + 0.55 * g) * (1.0 + 0.45 * JellyBeat) * (1.0 + 0.7 * gFood.z);
            if (gKind == 3) glow *= 0.5; // (a crystal jelly's tentacles: fine and faint)
            vec3 jelly = jc * (hit.y > 0.5 ? 0.55 : 0.35) + jc * fres * 1.3 + vec3(0.25) * fres * fres;
            jelly *= glow;
            col = mix(water, jelly + water * 0.4, hit.y > 0.5 ? 0.8 : 0.7);
        }
    }
    vec3 haloColour = gKind == 3 ? mix(jc, GREEN, 0.7) : jc;
    col += haloColour * halo * (0.6 + 0.6 * g + (gKind == 3 ? 0.5 : 0.0)) * (1.0 + 0.9 * JellyBeat) * (1.0 + 0.8 * gFood.z) * (gKind == 2 ? 0.4 : 1.0);
    // a little murk with distance
    col = mix(col, water, 1.0 - exp(-tw * 0.025));

    // the glass on the sides: clear, soft reflections at grazing angles, a faint sheen
    vec3 n = abs(ro.x - LO.x) < 0.05 ? vec3(-1, 0, 0) : abs(ro.x - HI.x) < 0.05 ? vec3(1, 0, 0)
           : abs(ro.z - LO.z) < 0.05 ? vec3(0, 0, -1) : abs(ro.z - HI.z) < 0.05 ? vec3(0, 0, 1) : vec3(0.0);
    if (dot(n, n) > 0.5) {
        float c = abs(dot(rd, n));
        float fres = 0.04 + 0.5 * pow(1.0 - c, 4.0);
        vec3 rf = reflect(rd, n);
        vec3 sky = mix(vec3(0.3, 0.33, 0.32), vec3(0.85, 0.92, 1.0), smoothstep(-0.2, 0.5, rf.y));
        float u = n.x != 0.0 ? ro.z : ro.x;
        float sheen = smoothstep(2.5, 0.0, abs(u * 0.9 + ro.y * 0.45 - 14.0)) * 0.06;
        col = mix(col, sky, clamp(fres + sheen, 0.0, 0.6));
    }
    fragColor = vec4(col, 1.0);
}
