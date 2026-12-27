#version 150

// Shadered+'s stage spotlight: a broad soft cone of light (UV0.x 0-1 along it, UV0.y -1..1 across), brightest at the
// lamp; the pool of light where it lands (UV0.x 2-4) - added to what's behind.

in vec2 uv;
in vec4 col;

out vec4 fragColor;

void main() {
    float a;
    if (uv.x > 1.5) {
        float k = floor((uv.x - 1.5) / 10.0); // (its pattern: client/SpotlightRenderer adds 10 for each)
        vec2 q = vec2(uv.x - 3.0 - k * 10.0, uv.y);
        float r = length(q);
        a = smoothstep(1.0, 0.55, r) * 0.75 + exp(-r * r * 4.0) * 0.35;
        if (k > 0.5) {
            float ang = atan(q.y, q.x);
            float edge = smoothstep(1.0, 0.85, r);
            float m = 1.0;
            if (k < 1.5) { // stars: five round the pool, one in the middle
                float best = 1e9;
                for (int i = 0; i < 6; i++) {
                    vec2 c = i == 0 ? vec2(0.0) : 0.56 * vec2(cos(float(i) * 1.2566), sin(float(i) * 1.2566));
                    vec2 d = q - c;
                    float s = length(d), an = atan(d.y, d.x);
                    float star = 0.19 * (0.55 + 0.45 * cos(5.0 * an)); // (a five-pointed outline)
                    best = min(best, s - star);
                }
                m = smoothstep(0.03, -0.01, best);
            } else if (k < 2.5) { // dots: two rings of little round spots
                vec2 g = vec2(r, ang);
                float ring = r < 0.45 ? 0.28 : 0.68, count = r < 0.45 ? 6.0 : 12.0;
                float seg = 6.2832 / count, a2 = mod(ang + seg * 0.5, seg) - seg * 0.5;
                vec2 d = vec2(r * cos(a2) - ring, r * sin(a2));
                m = smoothstep(0.11, 0.08, length(d));
            } else if (k < 3.5) { // a ring of light, a dark middle
                m = smoothstep(0.42, 0.5, r) * smoothstep(0.92, 0.84, r);
            } else { // leaves: light dappled as through branches
                vec2 p = q * 3.2;
                float n = sin(p.x * 2.1 + sin(p.y * 1.7)) * sin(p.y * 2.3 + sin(p.x * 1.3)) + 0.5 * sin(p.x * 4.7 - p.y * 3.9);
                m = smoothstep(0.05, 0.35, n);
            }
            a = (0.85 * m + 0.06) * edge;
        }
    } else {
        float v = uv.y;
        a = exp(-v * v * 2.2) * 0.5 * (1.0 - uv.x * 0.55) * smoothstep(0.0, 0.04, uv.x);
        a += exp(-v * v * 30.0) * 0.12 * (1.0 - uv.x); // (a brighter middle)
    }
    // (added as light, blended ONE, ONE; its alpha next to nothing - see spin_aura.fsh: with a shader pack it's drawn in
    // iris/IrisIslandTarget's picture, where a real alpha would darken the world behind it)
    fragColor = vec4(col.rgb * a * col.a, 1.0 / 255.0);
}
