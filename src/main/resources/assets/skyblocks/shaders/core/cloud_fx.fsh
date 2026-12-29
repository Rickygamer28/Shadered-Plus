#version 150

uniform float GameTime;

in vec3 world;
in vec4 info;
in vec3 nrm;
flat in int kind;
flat in float flash;
flat in int shell;
flat in vec3 tint;

out vec4 fragColor;

float hash3(vec3 p) {
    p = fract(p * 0.3183099 + 0.1);
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float cnoise(vec3 x) {
    vec3 i = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash3(i), hash3(i + vec3(1, 0, 0)), f.x), mix(hash3(i + vec3(0, 1, 0)), hash3(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash3(i + vec3(0, 0, 1)), hash3(i + vec3(1, 0, 1)), f.x), mix(hash3(i + vec3(0, 1, 1)), hash3(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float fluff(vec3 p) {
    float v = 0.0, a = 0.55;
    for (int i = 0; i < 4; i++) {
        v += a * cnoise(p);
        p = p * 2.07 + vec3(3.1, 1.7, 5.3);
        a *= 0.48;
    }
    return v;
}

void main() {
    float t = GameTime * 24000.0;
    // (drifting slowly, and slowly changing shape)
    vec3 p = world * 1.15 + vec3(t * 0.012, t * 0.004, t * 0.007);
    float d = fluff(p + 0.35 * vec3(cnoise(p * 0.5 + t * 0.003), 0.0, cnoise(p * 0.5 - t * 0.002)));
    // the face itself nearly solid; further out, only the thicker fluff, its wisps
    // (towards an outside edge - info.a: 0 at it - thinner: the outline rounded and wispy)
    float edge = info.a;
    float th = (shell == 0 ? 0.18 : shell == 1 ? 0.46 : 0.6) + (1.0 - edge) * 0.32;
    float a = smoothstep(th, th + 0.16, d);
    if (shell == 0) {
        a = max(a, 0.82 * smoothstep(0.0, 0.55, edge));
    }
    if (a < 0.01) {
        discard;
    }
    vec3 n = normalize(nrm);
    // lit like a cloud: bright on top, a little darker at the sides, grey underneath; denser fluff a shade darker
    float shade = n.y > 0.5 ? 1.0 : n.y < -0.5 ? 0.62 : 0.84;
    shade *= 0.88 + 0.2 * smoothstep(0.3, 0.8, d) - 0.08 * float(shell == 0);
    vec3 base = kind == 1 ? vec3(0.74, 0.78, 0.86) : kind == 2 ? vec3(0.95, 0.98, 1.04) : kind == 3 ? vec3(0.36, 0.37, 0.45) : tint;
    vec3 col = base * shade;
    // the sky's light on it: sunset gold and pink, rain grey, night blue
    col = mix(col, col * vec3(1.15, 0.72, 0.62) + vec3(0.12, 0.04, 0.06), info.g);
    col = mix(col, col * vec3(0.72, 0.74, 0.8), info.b);
    float lit = info.r;
    col *= mix(vec3(0.16, 0.2, 0.34), vec3(1.0), lit);
    if (kind == 3) {
        // a storm cloud: lightning inside - its flash, and little flickers now and then
        float flick = step(0.985, hash3(floor(world * 0.5) + floor(t / 3.0))) * 0.7;
        float glow = max(flash, flick) * smoothstep(0.25, 0.7, d);
        col += vec3(0.75, 0.82, 1.0) * glow * 1.4;
    }
    fragColor = vec4(col, a * (shell == 0 ? 0.92 : 0.72));
}
