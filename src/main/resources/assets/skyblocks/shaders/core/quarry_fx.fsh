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
