#version 150

// A solar collector's panel. Its face (uv 0..1): 4 x 4 deep blue cells with clipped corners on a white backsheet, fine
// silver fingers across each and two busbars down it; glossy - the sky reflected in it (stars at night), a thin-film
// sheen sliding with the angle you see it at, the sun's glint - and pulses of energy running down the busbars as strongly
// as the sun shines on it. Its back and edges (uv from 2): brushed aluminium.

uniform float GameTime;
uniform vec3 SunDir;

in vec2 uv;
in vec4 col;
in vec3 nrm;
in vec3 pos;

out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), u.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x), u.y);
}

vec3 sky(vec3 r, float day) {
    vec3 zenith = mix(vec3(0.015, 0.02, 0.06), vec3(0.22, 0.42, 0.86), day);
    vec3 horizon = mix(vec3(0.04, 0.05, 0.1), vec3(0.74, 0.84, 0.96), day);
    vec3 c = mix(horizon, zenith, smoothstep(0.0, 0.75, r.y));
    c = mix(c, vec3(0.22, 0.24, 0.2) * day + 0.015, smoothstep(0.0, -0.25, r.y)); // (the ground, below the horizon)
    vec2 sp = r.xz / (abs(r.y) + 0.25) * 30.0;
    c += step(0.993, hash(floor(sp))) * (1.0 - day) * step(0.05, r.y) * 0.9; // (stars)
    return c;
}

void main() {
    vec3 n = normalize(nrm);
    vec3 v = normalize(pos);
    float light = max(col.r, max(col.g, col.b));
    float day = clamp(SunDir.y * 4.0 + 0.35, 0.0, 1.0);
    float t = GameTime * 1200.0;
    float power = col.a;
    vec3 r = reflect(v, n);
    float ndv = max(dot(-v, n), 0.0);
    float toSun = max(dot(r, SunDir), 0.0);
    if (uv.x > 1.5) {
        vec2 q = uv - 2.0;
        float brush = noise(vec2(q.x * 3.0, q.y * 160.0)) * 0.6 + noise(vec2(q.x * 7.0, q.y * 420.0)) * 0.4;
        vec3 base = vec3(0.6, 0.62, 0.66) * (0.82 + 0.18 * brush);
        float lambert = 0.5 + 0.5 * max(dot(n, SunDir), 0.0) * day;
        vec3 c = base * light * lambert + vec3(pow(toSun, 20.0) * 0.5 * day) * light + sky(r, day) * 0.1 * light;
        fragColor = vec4(c, 1.0);
        return;
    }
    vec2 g = uv * 4.0;
    vec2 c = fract(g), id = floor(g);
    float edge = min(min(c.x, 1.0 - c.x), min(c.y, 1.0 - c.y));
    float corner = abs(c.x - 0.5) + abs(c.y - 0.5);
    float back = max(1.0 - smoothstep(0.022, 0.032, edge), smoothstep(0.9, 0.92, corner)); // (white between the cells)
    vec3 cell = vec3(0.03, 0.055, 0.16) * (0.82 + 0.36 * noise(g * 5.0 + id * 13.0)); // (its crystal, faintly)
    float finger = smoothstep(0.86, 0.97, abs(fract(c.y * 18.0) * 2.0 - 1.0));
    float bus = 1.0 - smoothstep(0.008, 0.016, min(abs(c.x - 0.33), abs(c.x - 0.67)));
    vec3 base = mix(mix(cell, vec3(0.62, 0.65, 0.7), max(finger * 0.28, bus)), vec3(0.8, 0.82, 0.84), back);
    float fres = 0.05 + 0.95 * pow(1.0 - ndv, 5.0);
    float gloss = mix(1.0, 0.25, back);
    vec3 refl = sky(r, day) * mix(0.18, 1.0, fres) * gloss;
    vec3 film = (0.5 + 0.5 * cos(6.2832 * (vec3(0.0, 0.33, 0.67) + ndv * 1.7 + 0.15))) * pow(1.0 - ndv, 1.5) * 0.12 * (1.0 - back);
    float glint = pow(toSun, 500.0) * 7.0 * day;
    float sheen = pow(toSun, 24.0) * 0.22 * day * gloss;
    // energy: bright pulses running down each busbar to the panel's bottom edge, faint along the fingers they gather from
    float run = fract(uv.y * 2.0 - t * 0.8 + hash(vec2(id.x, 0.0)) * 0.5);
    float pulse = smoothstep(0.75, 1.0, run) * (1.0 - smoothstep(0.98, 1.0, run));
    vec3 flow = vec3(0.35, 0.85, 1.0) * (bus * (0.25 + 1.6 * pulse) + finger * 0.12 * pulse) * power * (1.0 - back);
    float lambert = 0.35 + 0.65 * max(dot(n, SunDir), 0.0) * day;
    vec3 colour = base * light * lambert + (refl + film + sheen) * light + glint * light + flow;
    fragColor = vec4(colour, 1.0);
}
