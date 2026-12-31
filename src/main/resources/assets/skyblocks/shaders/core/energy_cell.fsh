#version 150

// An energy cell's glass sides (uv x round them 0..4, y up them 0..1). Below how full it is: the energy, a glowing liquid -
// deep blue to bright cyan, swirling, bright veins through it, bubbles rising - its surface rippling, a white-hot band at
// it. Above it: empty glass, a faint tint, a highlight down it, lit by the liquid's glow just over the surface.

uniform float GameTime;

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

float fbm(vec2 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += noise(p) * a;
        p = p * 2.03 + 17.1;
        a *= 0.5;
    }
    return v;
}

void main() {
    float t = GameTime * 1200.0;
    float fill = col.a;
    float light = max(col.r, max(col.g, col.b));
    vec3 n = normalize(nrm), v = normalize(pos);
    float ndv = max(dot(-v, n), 0.0);
    float x = uv.x, y = uv.y;
    // (x wraps round the four sides: everything along it repeats every 4)
    float wx = x * 1.5707963;
    float ripple = 0.013 * sin(wx * 4.0 + t * 2.3) + 0.008 * sin(wx * 8.0 - t * 3.9) + 0.005 * sin(wx * 12.0 + t * 5.3);
    float level = fill <= 0.002 ? -1.0 : mix(0.035, 0.975, fill) + ripple * (1.0 - smoothstep(0.96, 1.0, fill));
    float d = level - y;
    if (d > 0.0) {
        vec2 p = vec2(cos(wx), sin(wx)) * 1.3 + vec2(0.0, y * 2.2 - t * 0.22);
        vec2 warp = vec2(fbm(p * 1.4 + t * 0.07), fbm(p * 1.4 - t * 0.09 + 5.2));
        float sw = fbm(p + warp * 1.3);
        float vein = pow(1.0 - abs(noise(p * 2.6 + warp * 2.0) * 2.0 - 1.0), 7.0);
        vec3 c = mix(vec3(0.04, 0.12, 0.42), vec3(0.08, 0.62, 1.0), smoothstep(0.25, 0.75, sw));
        c += vec3(0.7, 0.95, 1.0) * vein * 0.75;
        // bubbles rising (their columns wrapping round with x)
        vec2 bq = vec2(fract(x / 4.0) * 24.0, y * 6.0 - t * 0.85);
        vec2 bi = floor(bq), bf = fract(bq) - 0.5;
        float h = hash(vec2(mod(bi.x, 24.0), bi.y));
        vec2 off = vec2(hash(bi + 3.1) - 0.5, hash(bi + 7.7) - 0.5) * 0.45;
        float br = 0.1 + 0.12 * h;
        float bub = step(0.62, h) * smoothstep(br, br * 0.55, length(bf - off)) * smoothstep(0.0, 0.08, d);
        c += vec3(0.55, 0.9, 1.0) * bub * 0.55;
        c *= 0.75 + 0.25 * smoothstep(0.0, 0.6, d + 0.2); // (a little darker deep down)
        float band = 1.0 - smoothstep(0.0, 0.03, d);
        c = mix(c, vec3(0.9, 1.0, 1.0) * 1.5, band * 0.85);
        c *= 0.88 + 0.12 * light; // (it glows: lit by itself, mostly)
        fragColor = vec4(c, 0.93);
        return;
    }
    float above = -d;
    float streak = smoothstep(0.05, 0.0, abs(fract(x) - 0.2)) * 0.45 + smoothstep(0.025, 0.0, abs(fract(x) - 0.29)) * 0.3;
    float fres = 0.07 + 0.55 * pow(1.0 - ndv, 4.0);
    float glow = level < 0.0 ? 0.0 : exp(-above * 12.0) * (0.35 + 0.65 * fill);
    vec3 c = vec3(0.72, 0.86, 0.96) * light * (0.8 + streak) + vec3(0.35, 0.85, 1.0) * glow * 1.2;
    fragColor = vec4(c, clamp(0.07 + fres * 0.35 + streak * 0.35 + glow * 0.55, 0.0, 1.0));
}
