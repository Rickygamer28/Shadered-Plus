#version 150

// The shaft: from where you look through the top, straight on down to where the ray meets one of the hole's walls -
// the ground round it, block after block down, darker and darker - with dust drifting slowly down through it, caught in
// the light from above, until it's all dark.

uniform sampler2D Sampler0;
uniform float GameTime;
// (the render test: eyes shown, wide open, now)
uniform float TestEyes;
// lights falling down the shaft (a torch dropped in, say): where, from the camera, and how bright (0: none)
uniform vec4 PitLight0;
uniform vec4 PitLight1;

in vec3 eyeDir;
in vec2 local;
flat in vec4 rect;
flat in ivec2 spriteAt;
flat in int spriteSize;
flat in float bright;
flat in vec3 eyes;
flat in vec3 origin;

out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

vec3 wallAt(float u, float depth, float lod) {
    int level = int(clamp(lod, 0.0, 4.0));
    int size = max(spriteSize >> level, 1);
    ivec2 texel = ivec2(int(floor(fract(u) * float(size))), int(floor(fract(depth) * float(size))));
    return texelFetch(Sampler0, (spriteAt >> level) + texel, level).rgb;
}

void main() {
    vec3 d = normalize(eyeDir);
    if (d.y > -1.0e-4) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }
    vec3 o = vec3(local.x, 0.0, local.y);
    // where the ray leaves the hole: through an x wall or a z wall
    float tx = d.x > 1.0e-5 ? (rect.z - o.x) / d.x : d.x < -1.0e-5 ? (rect.x - o.x) / d.x : 1.0e9;
    float tz = d.z > 1.0e-5 ? (rect.w - o.z) / d.z : d.z < -1.0e-5 ? (rect.y - o.z) / d.z : 1.0e9;
    float t = min(tx, tz);
    vec3 h = o + d * t;
    float depth = -h.y;
    bool xWall = tx < tz;
    float u = xWall ? h.z : h.x;
    // (the texture blurred as it gets small with distance, so it doesn't shimmer)
    vec2 wuv = vec2(u, depth) * float(spriteSize);
    float lod = 0.5 * log2(max(max(dot(dFdx(wuv), dFdx(wuv)), dot(dFdy(wuv), dFdy(wuv))), 1.0e-6));
    vec3 wall = wallAt(u, depth, lod);
    float side = xWall ? 0.78 : 0.62;
    // the light from above dying away down the shaft; a shadow right under the rim, and in the wall's corners
    // (quickly: a few blocks down it's nearly black, and it never ends)
    float fall = exp(-depth * 1.05) * (0.75 + 0.25 * smoothstep(0.0, 0.5, depth));
    vec2 inRect = vec2(min(h.x - rect.x, rect.z - h.x), min(h.z - rect.y, rect.w - h.z));
    float corner = smoothstep(0.0, 0.35, xWall ? inRect.y : inRect.x);
    vec3 c = wall * side * fall * mix(0.55, 1.0, corner) * max(bright, 0.04);
    // lit up by anything glowing falling past: warm, fading with distance from it
    vec3 hitCam = origin + vec3(h.x, 1.0 + h.y, h.z);
    for (int k = 0; k < 2; k++) {
        vec4 L = k == 0 ? PitLight0 : PitLight1;
        if (L.w <= 0.0) continue;
        vec3 q = hitCam - L.xyz;
        c += wall * side * vec3(1.0, 0.72, 0.42) * L.w * 2.0 * exp(-dot(q, q) * 0.3) * mix(0.6, 1.0, corner);
    }

    // dust drifting down through the dark: a few layers of motes, slowly falling, lit less the deeper they are
    float ticks = GameTime * 24000.0;
    for (int k = 0; k < 6; k++) {
        float layer = mod(float(k) * 4.7 + ticks * 0.012 * (1.0 + float(k) * 0.13), 28.0) + 0.8;
        float tl = layer / -d.y;
        if (tl >= t) {
            continue;
        }
        vec2 q = (o + d * tl).xz * 3.0 + float(k) * 17.3;
        vec2 cell = floor(q);
        float pick = hash(cell);
        if (pick > 0.88) {
            vec2 spot = vec2(hash(cell + 3.1), hash(cell + 7.7)) * 0.6 + 0.2;
            float r = length(fract(q) - spot);
            float twinkle = 0.6 + 0.4 * sin(ticks * 0.05 + pick * 40.0);
            c += vec3(0.85, 0.8, 0.7) * smoothstep(0.09, 0.0, r) * exp(-layer * 0.12) * 0.9 * twinkle * (0.3 + 0.7 * bright);
        }
    }
    // eyes (if it has them): now and then, far down in the dark, a pair of glowing eyes looking up - opening, blinking
    // once or twice, and closing again; somewhere else in the hole, and at another depth, each time
    if (eyes.x > 0.5) {
        float period = 560.0;
        float shifted = ticks + eyes.y * 5000.0;
        float cycle = floor(shifted / period), at = mod(shifted, period);
        if (TestEyes > 0.5) {
            at = 40.0;
        }
        if (at < 150.0 && (TestEyes > 0.5 || hash(vec2(cycle, eyes.z * 97.0 + 1.3)) > 0.4)) {
            float layer = 3.0 + hash(vec2(cycle, 4.1)) * 3.5;
            float tl = layer / -d.y;
            if (tl < t) {
                vec2 size = rect.zw - rect.xy;
                vec2 margin = min(vec2(0.7), size * 0.5);
                vec2 centre = rect.xy + mix(margin, size - margin, vec2(hash(vec2(cycle, 5.7)), hash(vec2(cycle, 9.3))));
                vec2 p = (o + d * tl).xz - centre;
                float turn = hash(vec2(cycle, 2.9)) * 6.2832;
                p = mat2(cos(turn), -sin(turn), sin(turn), cos(turn)) * p;
                // (open: in at first, out at the end; shut a moment for each blink)
                float shown = smoothstep(0.0, 14.0, at) * smoothstep(150.0, 128.0, at);
                float blink = min(smoothstep(0.0, 3.5, abs(at - 58.0)), smoothstep(0.0, 3.5, abs(at - 101.0)));
                float open = max(shown * blink, 0.0);
                float glow = 0.0;
                for (int k = 0; k < 2; k++) {
                    vec2 q = p - vec2(k == 0 ? -0.21 : 0.21, 0.0);
                    vec2 e = vec2(q.x / 0.11, q.y / max(0.075 * open, 0.002));
                    float r = length(e);
                    float iris = smoothstep(1.0, 0.75, r);
                    float slit = smoothstep(0.18, 0.08, abs(q.x) / 0.11) * smoothstep(1.0, 0.4, r);
                    glow += iris * (1.0 - 0.75 * slit) + 0.25 * exp(-dot(q, q) * 45.0) * open;
                }
                c += vec3(1.0, 0.78, 0.28) * glow * open * 1.4;
            }
        }
    }
    fragColor = vec4(c, 1.0);
}
