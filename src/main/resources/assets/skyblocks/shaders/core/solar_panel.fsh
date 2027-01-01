#version 150

// A solar collector's bloom. Its petals' faces (uv 0..1: across, out along): deep blue cells, 3 across and 4 along, with
// clipped corners on a white backsheet in a silver frame, fine fingers across each and busbars along it; glossy - the sky
// reflected in them (stars at night), a thin-film sheen sliding with the angle you see them at, the sun's glint - and
// pulses of energy running in along the busbars to the core, as strongly as the sun shines on it. Their backs, edges and
// the hub (uv 2 .. 3.5): brushed aluminium, a rib down each back. The core (uv 4 .. 5): a lens over a swirl of gathered
// light, spokes turning in it, bright as it's working - gold by day, silver by moonlight. The status light (uv 6 .. 7):
// green working, amber a little, dark. A sun lens (uv 8 .. 9): a faceted crystal, each facet its own tint, the sky and the
// sun flashing in it, the core's light inside. A prism's beam (uv 10 .. 11): a rainbow ribbon, sparks running along it.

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
    float glint = pow(toSun, 500.0) * 7.0 * day;
    if (uv.x > 9.5) { // a prism's rainbow beam (added on)
        float q = uv.x - 10.0;
        vec3 rainbow = clamp(abs(fract(0.8 - q * 0.8 + vec3(0.0, 0.667, 0.333)) * 6.0 - 3.0) - 1.0, 0.0, 1.0); // (red to violet across it)
        float across = smoothstep(0.0, 0.12, q) * (1.0 - smoothstep(0.88, 1.0, q));
        float spark = pow(fract(uv.y * 1.6 - t * 1.3), 6.0);
        float k = across * (0.55 + 0.6 * spark);
        if (k < 0.15) discard; // (no faint fringe: with a shader pack it would darken)
        fragColor = vec4(mix(rainbow, vec3(1.0), spark * 0.4) * k, 1.0);
        return;
    }
    if (uv.x > 7.5) { // a sun lens: a faceted crystal
        float facet = floor((uv.x - 8.0) * 8.0);
        vec3 tint = mix(vec3(1.0, 0.93, 0.7), vec3(0.85, 0.95, 1.0), hash(vec2(facet, 3.0)));
        float fres = 0.15 + 0.85 * pow(1.0 - ndv, 3.0);
        float inner = (0.25 + power * 0.9) * (1.0 - uv.y * 0.6); // (the core's light, inside it)
        vec3 warm = mix(vec3(0.75, 0.8, 1.0), vec3(1.0, 0.75, 0.35), day);
        float flash = pow(toSun, 60.0) * 3.0 * day + step(0.985, hash(vec2(facet, floor(t * 3.0)))) * 0.8 * power; // (glints, and sparkles now and then)
        vec3 c = tint * warm * inner + sky(r, day) * fres * light * tint + vec3(flash) * light;
        fragColor = vec4(c, 1.0);
        return;
    }
    if (uv.x > 5.5) { // the status light
        vec2 q = vec2(uv.x - 6.0, uv.y) - 0.5;
        float dome = 1.0 - smoothstep(0.32, 0.5, length(q));
        vec3 lamp = power < 0.002 ? vec3(0.06, 0.07, 0.06) * light : power < 0.3 ? vec3(1.0, 0.6, 0.12) : vec3(0.3, 1.0, 0.4);
        float pulse = power < 0.002 ? 1.0 : 0.85 + 0.15 * sin(t * 4.0);
        vec3 c = mix(vec3(0.2) * light, lamp * pulse * (1.0 + dome * 0.6), dome) + vec3(0.5) * pow(max(1.0 - length(q - vec2(-0.12, 0.14)) * 6.0, 0.0), 2.0) * light;
        fragColor = vec4(c, 1.0);
        return;
    }
    if (uv.x > 3.5) { // the core: a lens over gathered light
        vec2 q = (vec2(uv.x - 4.0, uv.y) - 0.5) * 2.0;
        float rr = length(q), ang = atan(q.y, q.x);
        if (rr > 0.8) { // (its brass rim)
            vec3 brass = vec3(0.78, 0.6, 0.3) * (0.75 + 0.25 * noise(vec2(ang * 12.0, rr * 30.0)));
            fragColor = vec4(brass * light * (0.6 + 0.4 * max(dot(n, SunDir), 0.0) * day) + vec3(pow(toSun, 16.0) * 0.4 * day) * light, 1.0);
            return;
        }
        float glow = 0.12 + power * 1.5;
        float spokes = pow(0.5 + 0.5 * cos(ang * 8.0 - t * 1.8 + rr * 7.0), 5.0) * (1.0 - rr);
        float swirl = noise(vec2(ang * 3.0 + t * 0.6 - rr * 4.0, rr * 6.0 - t * 0.9));
        vec3 hot = mix(vec3(1.0, 0.62, 0.2), vec3(1.0, 0.97, 0.85), exp(-rr * 4.0));
        hot = mix(mix(vec3(0.55, 0.65, 0.95), vec3(0.92, 0.95, 1.0), exp(-rr * 4.0)), hot, day); // (by moonlight: silver)
        vec3 c = hot * glow * (exp(-rr * 2.5) * 0.9 + spokes * 0.7 + swirl * 0.25 * (1.0 - rr));
        c += vec3(0.18, 0.12, 0.06) * light; // (its glass, dark amber when it's idle)
        c += sky(r, day) * (0.04 + 0.5 * pow(1.0 - ndv, 4.0)) * light + glint * light; // (the lens: the sky in it)
        fragColor = vec4(c, 1.0);
        return;
    }
    if (uv.x > 1.5) {
        vec2 q = uv - 2.0;
        float brush = noise(vec2(q.x * 3.0, q.y * 160.0)) * 0.6 + noise(vec2(q.x * 7.0, q.y * 420.0)) * 0.4;
        vec3 base = vec3(0.6, 0.62, 0.66) * (0.82 + 0.18 * brush);
        base *= 1.0 + 0.18 * (1.0 - smoothstep(0.02, 0.05, abs(q.x - 0.5))) - 0.12 * (1.0 - smoothstep(0.05, 0.08, abs(q.x - 0.5))); // (a rib down the back)
        float lambert = 0.5 + 0.5 * max(dot(n, SunDir), 0.0) * day;
        vec3 c = base * light * lambert + vec3(pow(toSun, 20.0) * 0.5 * day) * light + sky(r, day) * 0.1 * light;
        fragColor = vec4(c, 1.0);
        return;
    }
    vec2 g = uv * vec2(3.0, 4.0);
    vec2 c = fract(g), id = floor(g);
    float edge = min(min(c.x, 1.0 - c.x), min(c.y, 1.0 - c.y));
    float corner = abs(c.x - 0.5) + abs(c.y - 0.5);
    float back = max(1.0 - smoothstep(0.022, 0.032, edge), smoothstep(0.9, 0.92, corner)); // (white between the cells)
    vec3 cell = vec3(0.03, 0.055, 0.16) * (0.82 + 0.36 * noise(g * 5.0 + id * 13.0)); // (its crystal, faintly)
    float finger = smoothstep(0.86, 0.97, abs(fract(c.y * 9.0) * 2.0 - 1.0));
    float bus = 1.0 - smoothstep(0.008, 0.016, min(abs(c.x - 0.33), abs(c.x - 0.67)));
    vec3 base = mix(mix(cell, vec3(0.62, 0.65, 0.7), max(finger * 0.28, bus)), vec3(0.8, 0.82, 0.84), back);
    float frame = 1.0 - smoothstep(0.035, 0.05, min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y) * 1.6)); // (its silver frame)
    base = mix(base, vec3(0.72, 0.74, 0.78), frame);
    back = max(back, frame * 0.7);
    float fres = 0.05 + 0.95 * pow(1.0 - ndv, 5.0);
    float gloss = mix(1.0, 0.25, back);
    vec3 refl = sky(r, day) * mix(0.18, 1.0, fres) * gloss;
    vec3 film = (0.5 + 0.5 * cos(6.2832 * (vec3(0.0, 0.33, 0.67) + ndv * 1.7 + 0.15))) * pow(1.0 - ndv, 1.5) * 0.12 * (1.0 - back);
    float sheen = pow(toSun, 24.0) * 0.22 * day * gloss;
    // energy: bright pulses running in along each busbar to the core, faint along the fingers they gather from
    float run = fract(uv.y * 2.0 + t * 0.8 + hash(vec2(id.x, 0.0)) * 0.5);
    float pulse = smoothstep(0.0, 0.02, run) * (1.0 - smoothstep(0.0, 0.25, run));
    vec3 flow = vec3(0.35, 0.85, 1.0) * (bus * (0.25 + 1.6 * pulse) + finger * 0.12 * pulse) * power * (1.0 - back);
    float lambert = 0.35 + 0.65 * max(dot(n, SunDir), 0.0) * day;
    vec3 colour = base * light * lambert + (refl + film + sheen) * light + glint * light + flow;
    fragColor = vec4(colour, 1.0);
}
