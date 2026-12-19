#version 150

uniform float GameTime;

in vec4 col;
in vec2 uv;
flat in int mode;

out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

void main() {
    float t = GameTime * 24000.0;
    vec3 c = col.rgb;
    float k = 0.0;
    if (mode == 0) {
        // a beam: a white-hot core in a coloured glow, flickering along it
        float x = abs(uv.x);
        float core = exp(-x * x * 60.0), glow = exp(-x * x * 5.0);
        float flick = 0.8 + 0.2 * sin(uv.y * 9.0 - t * 1.3) * sin(uv.y * 3.1 + t * 0.7);
        c = mix(c, vec3(1.0), core * 0.8);
        k = (core * 1.4 + glow * 0.6) * flick;
    } else if (mode == 1) {
        // the area's outline: a thin glowing line, dashes running along it
        float x = abs(uv.x);
        float line = exp(-x * x * 18.0);
        float dash = 0.55 + 0.45 * step(0.5, fract(uv.y * 0.5 - t * 0.02));
        k = line * dash * 0.9;
    } else if (mode == 2) {
        // the scan plane: a faint sheet, its grid a block apart, bright bands sweeping across
        vec2 g = abs(fract(uv) - 0.5);
        float grid = smoothstep(0.47, 0.5, max(g.x, g.y));
        float sweep = exp(-pow(fract((uv.x + uv.y) * 0.06 - t * 0.01) - 0.5, 2.0) * 120.0);
        k = 0.06 + 0.35 * grid + 0.5 * sweep;
    } else if (mode == 3) {
        // an ore through the ground: its edges glowing, pulsing
        vec2 e = min(uv, 1.0 - uv);
        float edge = exp(-min(e.x, e.y) * 30.0);
        k = (0.12 + edge) * (0.75 + 0.25 * sin(t * 0.15 + uv.x));
    } else if (mode == 4) {
        // the sky hole's rim: a soft glow fading outwards, shimmering
        float x = abs(uv.x);
        k = exp(-x * 3.0) * (0.7 + 0.3 * sin(uv.y * 2.0 + t * 0.08));
    } else if (mode == 6) {
        // the laser's beam: a pulsing white-hot core, a wide soft glow, bright bands spiralling down it
        float x = abs(uv.x);
        float core = exp(-x * x * 90.0) * (0.9 + 0.1 * sin(t * 1.7 + uv.y * 4.0));
        float halo = exp(-x * x * 3.0);
        float spiral = smoothstep(0.6, 1.0, sin(uv.y * 7.0 - t * 0.9 + uv.x * 3.1416)) * exp(-x * x * 1.5);
        c = mix(c, vec3(1.0, 0.95, 0.85), core);
        k = core * 1.6 + halo * 0.45 + spiral * 0.55;
    } else if (mode == 7) {
        // scorch round the laser's cut: embers glowing in the ground, fading out from the middle, flickering
        vec2 d = (uv - vec2(0.5)) * 2.0;
        float r = length(d);
        vec2 cell = floor(uv * 14.0);
        float ember = smoothstep(0.55, 0.95, hash(cell + floor(t * 0.05)));
        float flick = 0.75 + 0.25 * sin(t * 0.4 + hash(cell) * 6.28);
        k = (1.0 - smoothstep(0.1, 1.0, r)) * (0.18 + ember * 0.7) * flick;
        c = mix(vec3(0.9, 0.16, 0.02), vec3(1.0, 0.65, 0.2), ember);
    } else if (mode == 8) {
        // a ring of sound: a bright thin circle, a faint inside
        vec2 d = (uv - vec2(0.5)) * 2.0;
        float r = length(d);
        float line = exp(-pow((r - 0.92) * 16.0, 2.0));
        k = line + 0.05 * step(r, 0.92);
    } else if (mode == 9) {
        // a soft round glow (halos, flares)
        vec2 d = (uv - vec2(0.5)) * 2.0;
        float r2 = dot(d, d);
        k = exp(-r2 * 4.0) * (1.0 - smoothstep(0.8, 1.0, r2));
    } else {
        // a glowing pixel
        vec2 e = abs(uv - 0.5);
        k = smoothstep(0.5, 0.3, max(e.x, e.y));
    }
    k *= col.a;
    if (k < 0.004) {
        discard;
    }
    fragColor = vec4(c * k, 1.0);
}
