#version 150

// Shadered+'s lava lamp (our own code): the view ray, inside the block, finds the round glass, then the blobs of wax
// in the liquid - rising from the warm bottom, stretching, merging and breaking up, sinking again. Glowing.

in vec3 lp;
in vec3 lray;
flat in float seedIn;
flat in float paceIn;
flat in vec4 vColor;
flat in float secondIn; // (two-colour wax: the second colour's dye, -1 none)
in vec2 uv; // (big lamp or not, a glitter lamp or not)

uniform float LampTime;

out vec4 fragColor;

float hash1(vec3 p) {
    return fract(sin(dot(p, vec3(12.9898, 78.233, 37.719))) * 43758.5453);
}

float hash11(float n) {
    return fract(sin(n * 12.9898) * 43758.5453);
}

float smin(float a, float b, float k) {
    float h = max(k - abs(a - b), 0.0) / k;
    return min(a, b) - h * h * k * 0.25;
}

// the glass: round, widest low down, narrowing towards the top (block coordinates: y 0.32 .. 0.8)
float radiusAt(float y) {
    float u = clamp((y - 0.32) / 0.48, 0.0, 1.0);
    return 0.158 - 0.075 * u * u - 0.025 * smoothstep(0.1, 0.0, u);
}

float glass(vec3 p) {
    return max(length(p.xz - 0.5) - radiusAt(p.y), max(0.315 - p.y, p.y - 0.8)) * 0.9;
}

// one of the rising blobs: where its middle is, how big, how stretched it is (going up or down)
void blob(int k, float t, float on, out vec3 c, out float r, out float stretch) {
    float fk = float(k);
    float sp = 0.035 + 0.035 * hash11(fk * 3.7);
    float ph = hash11(fk * 7.1) * 6.2831;
    float up = 0.5 - 0.5 * cos(t * sp * 6.2831 + ph); // (0 at the bottom .. 1 at the top)
    float rising = sin(t * sp * 6.2831 + ph);          // (which way it's going: it stretches as it goes)
    float y = mix(0.355, 0.75, up * on);
    float a = ph * 3.0 + t * 0.05;
    float rr = (0.015 + 0.04 * hash11(fk * 1.3)) * radiusAt(y) / 0.158;
    c = vec3(0.5 + rr * cos(a), y, 0.5 + rr * sin(a));
    r = mix(0.05, 0.03, up) * (0.75 + 0.5 * hash11(fk * 5.9)) * (0.6 + 0.4 * on);
    stretch = 1.0 + 0.35 * abs(rising) * on;
}

float blobDist(vec3 p, vec3 c, float r, float stretch) {
    vec3 q = p - c;
    q.y /= stretch;
    return (length(q) - r) * min(stretch, 1.0 / stretch + 0.5);
}

float wax(vec3 p, float t, float on) {
    // the pool of wax at the bottom, and a little at the top
    float d = (length(vec3(p.x - 0.5, (p.y - 0.33) * 2.6, p.z - 0.5)) - 0.13) / 2.6;
    d = smin(d, (length(vec3(p.x - 0.5, (p.y - 0.795) * 3.0, p.z - 0.5)) - 0.06) / 3.0, 0.02);
    for (int k = 0; k < 6; k++) {
        vec3 c;
        float r, stretch;
        blob(k, t, on, c, r, stretch);
        d = smin(d, blobDist(p, c, r, stretch), 0.06);
    }
    return max(d, glass(p) + 0.006); // (always inside the glass)
}

// two-colour wax: how much of the wax here is the second colour (every other blob, and the pool at the top) - blending
// smoothly where blobs of the two colours have melted together
float waxSecond(vec3 p, float t, float on) {
    float d0 = (length(vec3(p.x - 0.5, (p.y - 0.33) * 2.6, p.z - 0.5)) - 0.13) / 2.6;
    float d1 = (length(vec3(p.x - 0.5, (p.y - 0.795) * 3.0, p.z - 0.5)) - 0.06) / 3.0;
    float w0 = exp(-max(d0, -0.02) * 70.0), w1 = exp(-max(d1, -0.02) * 70.0);
    for (int k = 0; k < 6; k++) {
        vec3 c;
        float r, stretch;
        blob(k, t, on, c, r, stretch);
        float w = exp(-max(blobDist(p, c, r, stretch), -0.02) * 70.0);
        if ((k & 1) == 1) w1 += w; else w0 += w;
    }
    return smoothstep(0.3, 0.7, w1 / max(w0 + w1, 1e-6));
}

// the dyes' colours (Minecraft's), for the second wax colour
vec3 dyeColour(int i) {
    const vec3 DYES[16] = vec3[16](vec3(0.976, 1.0, 0.996), vec3(0.976, 0.502, 0.114), vec3(0.78, 0.306, 0.741), vec3(0.227, 0.702, 0.855),
        vec3(0.996, 0.847, 0.239), vec3(0.502, 0.78, 0.122), vec3(0.953, 0.545, 0.667), vec3(0.278, 0.31, 0.322),
        vec3(0.616, 0.616, 0.592), vec3(0.086, 0.612, 0.612), vec3(0.537, 0.196, 0.722), vec3(0.235, 0.267, 0.667),
        vec3(0.514, 0.329, 0.196), vec3(0.369, 0.486, 0.086), vec3(0.69, 0.18, 0.149), vec3(0.114, 0.114, 0.129));
    return DYES[clamp(i, 0, 15)];
}

// a glitter lamp's flakes at q (the small lamp's space): tiny sparkles swirling round in the liquid, carried up by the
// warmth and drifting down; switched off, they settle into a glittering layer on the bottom. How much sparkle there is.
float flakes(vec3 q, float t, float warm, vec3 rd) {
    vec3 c = q - vec3(0.5, 0.0, 0.5);
    float swirl = t * 0.12 + q.y * 6.0 * warm; // (slowly round; twisting up through it while it's warm)
    float cs = cos(swirl), sn = sin(swirl);
    c.xz = mat2(cs, -sn, sn, cs) * c.xz;
    float fall = t * 0.012; // (drifting down a little as they go round)
    vec3 g = vec3(c.x, q.y + fall, c.z) * 46.0;
    vec3 cell = floor(g);
    float h = hash1(cell);
    // (how many cells have one: all through it when warm; cooled, none high up, a thick layer on the bottom)
    float has = mix(0.65 * smoothstep(0.40, 0.335, q.y), 0.3, warm);
    if (h > has) return 0.0;
    vec3 at = vec3(hash1(cell + 1.7), hash1(cell + 4.1), hash1(cell + 7.3)) * 0.6 + 0.2;
    float d = length(fract(g) - at);
    // (each flake catches the light as it turns)
    float glint = pow(abs(sin(t * (2.0 + 3.0 * h) + h * 60.0 + dot(rd, vec3(3.0, 5.0, 7.0)))), 12.0);
    return smoothstep(0.22, 0.0, d) * (0.25 + 1.6 * glint);
}

void main() {
    vec3 p0 = lp;
    vec3 rd = normalize(lray);
    if (uv.x > 0.5) {
        // the big lamp: work in the small lamp's space (stretched across and up; client/LavaLampRenderer's numbers)
        vec3 sc = vec3(1.55, 2.2, 1.55);
        p0 = vec3((p0.x - 0.5) / sc.x + 0.5, (p0.y + 0.143) / sc.y, (p0.z - 0.5) / sc.z + 0.5);
        rd = normalize(rd / sc);
    }
    float seed = seedIn;
    float pace = paceIn < 0.5 ? 0.5 : paceIn > 1.5 ? 1.9 : 1.0; // (lazy, as ever, lively)
    float t = LampTime * pace + seed * 137.0;
    // (alpha: lit from 128 up; how warm its wax is, 0..1, in the rest - warming up once it's switched on, cooling once off)
    float a255 = vColor.a * 255.0;
    float on = a255 > 127.5 ? 1.0 : 0.0;
    float warm = smoothstep(0.0, 1.0, clamp((on > 0.5 ? a255 - 128.0 : a255) / 127.0, 0.0, 1.0)); // (slow to start, slow to settle)
    vec3 wc = vColor.rgb;

    // find the glass
    float tt = 0.0;
    bool hit = false;
    for (int i = 0; i < 48; i++) {
        float d = glass(p0 + rd * tt);
        if (d < 0.0008) {
            hit = true;
            break;
        }
        tt += max(d, 0.0015);
        if (tt > 0.9) {
            break;
        }
    }
    if (!hit) {
        discard;
    }
    vec3 pg = p0 + rd * tt;
    vec3 gn = normalize(vec3(pg.x - 0.5, 0.25 * (radiusAt(pg.y - 0.01) - radiusAt(pg.y + 0.01)) / 0.02, pg.z - 0.5));
    if (pg.y > 0.795) gn = vec3(0.0, 1.0, 0.0);
    if (pg.y < 0.32) gn = vec3(0.0, -1.0, 0.0);

    // the liquid, lit from the warm bottom (when on)
    vec3 liquid = wc * 0.18 + vec3(0.035, 0.02, 0.05);
    float bottomGlow = on * (0.35 + 0.65 * smoothstep(0.62, 0.32, pg.y));
    vec3 col = liquid * (0.5 + 1.6 * bottomGlow);

    if (uv.y > 0.5) { // a glitter lamp: brighter coloured liquid, the flakes through it
        col = (wc * 0.32 + vec3(0.03, 0.02, 0.05)) * (0.6 + 1.3 * bottomGlow);
        vec3 sparkle = vec3(0.0);
        float ts2 = tt + 0.002;
        for (int i = 0; i < 28; i++) {
            vec3 q2 = p0 + rd * ts2;
            if (glass(q2) > 0.002) break;
            float f = flakes(q2, t, warm, rd);
            sparkle += mix(wc, vec3(1.0), 0.55) * f * (0.5 + 0.8 * on);
            ts2 += 0.011;
        }
        col += sparkle * 0.18;
        float fres = pow(1.0 - abs(dot(gn, -rd)), 3.0);
        col += vec3(0.55, 0.62, 0.7) * fres * 0.35;
        col += vec3(1.0) * pow(max(dot(reflect(rd, gn), normalize(vec3(0.3, 1.0, 0.2))), 0.0), 40.0) * 0.5;
        fragColor = vec4(col, 1.0);
        return;
    }
    // the wax
    float ts = tt + 0.002;
    bool w = false;
    vec3 q;
    for (int i = 0; i < 64; i++) {
        q = p0 + rd * ts;
        if (glass(q) > 0.003) {
            break;
        }
        float d = wax(q, t, warm);
        if (d < 0.0012) {
            w = true;
            break;
        }
        ts += max(d * 0.8, 0.0025);
    }
    if (w) {
        vec2 e = vec2(0.002, -0.002);
        vec3 n = normalize(e.xyy * wax(q + e.xyy, t, warm) + e.yyx * wax(q + e.yyx, t, warm)
                         + e.yxy * wax(q + e.yxy, t, warm) + e.xxx * wax(q + e.xxx, t, warm));
        float heat = on * (0.55 + 0.45 * smoothstep(0.65, 0.33, q.y));
        float rim = pow(1.0 - max(dot(n, -rd), 0.0), 2.0);
        if (secondIn > -0.5) {
            wc = mix(wc, dyeColour(int(secondIn + 0.5)), waxSecond(q, t, warm));
        }
        vec3 waxCol = wc * (0.25 + 1.1 * heat) * (0.75 + 0.25 * n.y) + wc * rim * 0.6 * (0.3 + on);
        col = mix(waxCol, col, clamp((ts - tt) * 2.0, 0.0, 0.35)); // (deeper in, a little of the liquid's colour)
    }
    // the glass: a sheen at the edges, a highlight
    float fres = pow(1.0 - abs(dot(gn, -rd)), 3.0);
    col += vec3(0.55, 0.62, 0.7) * fres * 0.35;
    col += vec3(1.0) * pow(max(dot(reflect(rd, gn), normalize(vec3(0.3, 1.0, 0.2))), 0.0), 40.0) * 0.5;
    fragColor = vec4(col, 1.0);
}
