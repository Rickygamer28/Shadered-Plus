#version 150

// Shadered+'s aquarium glow (our own code): the tank's rippling light on the world's surfaces round it.

uniform sampler2D DepthTex;
uniform mat4 InvProj;
uniform mat4 InvView;
uniform vec2 ScreenSize;
uniform float Time;
uniform vec3 BoxMin;    // the tank's corner, relative to the camera
uniform vec3 BoxSize;
uniform vec3 GlowCol;   // its light's colour
uniform float Strength; // how strong (more in the dark)

out vec4 fragColor;

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

// the bright web of light under rippling water (two layers of moving cells)
float web(vec2 p, float t) {
    float c = 0.0;
    for (int k = 0; k < 2; k++) {
        vec2 q = p * (k == 0 ? 1.0 : 1.7) + vec2(t * 0.25, -t * 0.19) * (k == 0 ? 1.0 : -1.3);
        vec2 i = floor(q), f = fract(q);
        float d1 = 9.0, d2 = 9.0;
        for (int y = -1; y <= 1; y++) {
            for (int x = -1; x <= 1; x++) {
                vec2 g = vec2(x, y);
                vec2 o = 0.5 + 0.42 * sin(t * 0.8 + 6.2831 * hash22(i + g));
                float d = length(g + o - f);
                if (d < d1) { d2 = d1; d1 = d; } else if (d < d2) d2 = d;
            }
        }
        c += pow(clamp(1.0 - (d2 - d1) * 2.4, 0.0, 1.0), 4.0) * (k == 0 ? 0.6 : 0.4);
    }
    return c;
}

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    float z = texture(DepthTex, uv).r;
    if (z >= 1.0) discard; // (the sky)
    vec4 v = InvProj * vec4(uv * 2.0 - 1.0, z * 2.0 - 1.0, 1.0);
    v /= v.w;
    vec3 p = (InvView * vec4(v.xyz, 1.0)).xyz; // (relative to the camera)
    vec3 q = p - BoxMin;
    vec3 closest = clamp(q, vec3(0.0), BoxSize);
    vec3 toBox = closest - q;
    float d = length(toBox);
    if (d < 0.02 || d > 4.0) discard; // (the tank itself, or too far)
    vec3 n = normalize(cross(dFdx(p), dFdy(p)));
    if (dot(n, -p) < 0.0) n = -n; // (facing the eye)
    float facing = clamp(dot(n, toBox / d), 0.0, 1.0);
    if (facing <= 0.0) discard;
    // the pattern: across the surface, as the light from the water falls on it
    vec2 pq = abs(n.y) > 0.6 ? q.xz : abs(n.x) > 0.6 ? q.zy : q.xy;
    float c = 0.5 + 0.9 * web(pq * 1.2, Time);
    float fall = 1.0 / (1.0 + d * d * 0.9) * smoothstep(4.0, 2.5, d);
    float glow = c * facing * fall * Strength;
    fragColor = vec4(GlowCol * glow, 1.0);
}
