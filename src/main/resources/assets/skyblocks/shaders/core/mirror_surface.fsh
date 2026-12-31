#version 150

// A mirror's face: shows its wall's reflection, looked up where this point was in the picture when it was taken (so
// a picture from a few frames ago still lines up with the mirror). The variants (our own code):
//   round   - a round mirror in its frame (seed): a gold ring, a silver one, dark wood, a gold sunburst, or a bathroom
//             oval with little warm bulbs round it (the wall showing round it);
//   cracked - split into shards round where it was hit, each a little askew, bright cracks between;
//   vanity  - a white lacquered frame round the outside of the whole mirror, warm bulbs along its sides and top;
//   portal  - the world past the linked portal (client/MirrorRenderer), its edge glowing in its colour, shimmering.

uniform sampler2D Sampler0;
// how far into the picture it was drawn (the rest is left over from before)
uniform vec2 MirrorTexMax;
uniform float GameTime;
// sharpening (drawn smaller: the Medium and Low modes)
uniform float Sharpen;
uniform float Looks; // 1: real glass, 2: glow in the reflection (MirrorSettings)
// where something went through the portal lately (from the camera; w: how long ago in seconds - below 0, none): a ring
// of ripples spreading from there over its face
uniform vec4 Ripple0;
uniform vec4 Ripple1;
uniform vec4 Ripple2;
uniform vec4 Ripple3;

float rippleOne(vec3 at, vec4 r) {
    if (r.w < 0.0 || r.w > 2.4) return 0.0;
    float d = length(at - r.xyz), front = 0.15 + r.w * 1.5;
    float fade = (1.0 - r.w / 2.4);
    return sin((d - front) * 16.0) * exp(-(d - front) * (d - front) * 5.0) * fade * fade;
}

// the ripples here (-1 .. 1: a trough to a crest)
float ripples(vec3 at) {
    return rippleOne(at, Ripple0) + rippleOne(at, Ripple1) + rippleOne(at, Ripple2) + rippleOne(at, Ripple3);
}

in vec4 pictureClip;
in vec2 faceUv;
in vec3 viewPos;
flat in vec3 faceCode;

out vec4 fragColor;

float hash11(float n) {
    return fract(sin(n * 12.9898 + 4.1414) * 43758.5453);
}

vec3 reflection(vec2 shift) {
    vec2 uv = pictureClip.xy / pictureClip.w * 0.5 + 0.5 + shift;
    vec3 c = texture(Sampler0, clamp(uv, vec2(0.0), MirrorTexMax)).rgb;
    if (Sharpen > 0.0) {
        // drawn smaller (the Medium and Low modes): sharpened back up, against the four pixels round it
        vec2 px = 1.0 / vec2(textureSize(Sampler0, 0));
        vec3 n = texture(Sampler0, clamp(uv + vec2(px.x, 0.0), vec2(0.0), MirrorTexMax)).rgb
               + texture(Sampler0, clamp(uv - vec2(px.x, 0.0), vec2(0.0), MirrorTexMax)).rgb
               + texture(Sampler0, clamp(uv + vec2(0.0, px.y), vec2(0.0), MirrorTexMax)).rgb
               + texture(Sampler0, clamp(uv - vec2(0.0, px.y), vec2(0.0), MirrorTexMax)).rgb;
        c = clamp(c + (c - n * 0.25) * Sharpen, 0.0, 1.0);
    }
    return c;
}

// real glass (a look of its own, on or off): a mirror's silvering is behind a sheet of glass - a faint green-grey tint
// and a little light lost, more reflected at a slant, and its outer edge bevelled (another bit of the room, darker,
// a bright line where the bevel meets the flat)
float slant; // (how much at a slant the face is seen: worked out first thing, before anything is discarded)

vec3 glass(vec3 c, vec2 p, int edges) {
    if ((int(Looks + 0.5) & 1) == 0) return c;
    float fres = slant;
    vec3 g = c * vec3(0.9, 0.95, 0.93) * (0.94 + 0.06 * fres) + vec3(0.012, 0.016, 0.016);
    float left = (edges & 1) != 0 ? 9.0 : p.x;
    float right = (edges & 2) != 0 ? 9.0 : 1.0 - p.x;
    float bottom = (edges & 4) != 0 ? 9.0 : p.y;
    float top = (edges & 8) != 0 ? 9.0 : 1.0 - p.y;
    float m = min(min(left, right), min(bottom, top)); // (blocks from the mirror's outer edge)
    const float W = 0.045;
    float bevel = 1.0 - smoothstep(W * 0.85, W, m);
    vec2 bend = vec2(left < right ? 1.0 : -1.0, bottom < top ? 1.0 : -1.0) * 0.012;
    g = mix(g, reflection(bend) * vec3(0.62, 0.67, 0.65) + vec3(0.05, 0.06, 0.06), bevel * 0.7);
    g += vec3(0.9, 0.95, 0.95) * (1.0 - smoothstep(0.0, 0.004, abs(m - W))) * 0.22;
    return g;
}

// glow in the reflection (a look of its own): lamps, torches, lava and the like seen in the mirror get the soft halo
// they'd have in a real one. Bright points nearby spill a little light over this one - most in the dark, where a halo
// shows; little in daylight, where white blocks and the sky are bright too and shouldn't bloom
vec3 glow(vec3 c) {
    if ((int(Looks + 0.5) & 2) == 0) return c;
    vec2 uv = pictureClip.xy / pictureClip.w * 0.5 + 0.5;
    vec3 halo = vec3(0.0);
    float around = 0.0;
    const float turn = 0.26; // (the two rings' points between each other's)
    for (int i = 0; i < 12; i++) {
        float a = float(i) * 0.5236 + turn;
        float r = (i % 2 == 0) ? 0.009 : 0.022;
        vec3 t = texture(Sampler0, clamp(uv + vec2(cos(a), sin(a)) * r, vec2(0.0), MirrorTexMax)).rgb;
        float l = dot(t, vec3(0.2126, 0.7152, 0.0722));
        around += l;
        halo += t * smoothstep(0.78, 0.98, l) * (r < 0.015 ? 1.0 : 0.55);
    }
    float dark = 1.0 - smoothstep(0.25, 0.6, around / 12.0);
    return min(c + halo * (0.06 * dark), vec3(1.0));
}

void main() {
    vec3 n = normalize(cross(dFdx(viewPos), dFdy(viewPos)));
    slant = pow(1.0 - clamp(abs(dot(n, normalize(viewPos))), 0.0, 1.0), 5.0);
    int kind = int(faceCode.x + 0.5);
    float seed = faceCode.y;
    int edges = int(faceCode.z + 0.5);
    vec2 p = faceUv;

    if (kind == 4) { // portal: its colour (seed: the dye's number) glowing round the outside of the whole portal
        const vec3 DYES[16] = vec3[16](vec3(0.976, 1.0, 0.996), vec3(0.976, 0.502, 0.114), vec3(0.78, 0.306, 0.741), vec3(0.227, 0.702, 0.855),
            vec3(0.996, 0.847, 0.239), vec3(0.502, 0.78, 0.122), vec3(0.953, 0.545, 0.667), vec3(0.278, 0.31, 0.322),
            vec3(0.616, 0.616, 0.592), vec3(0.086, 0.612, 0.612), vec3(0.537, 0.196, 0.722), vec3(0.235, 0.267, 0.667),
            vec3(0.514, 0.329, 0.196), vec3(0.369, 0.486, 0.086), vec3(0.69, 0.18, 0.149), vec3(0.114, 0.114, 0.129));
        vec3 tint = DYES[int(clamp(seed, 0.0, 15.0) + 0.5)];
        float left = (edges & 1) != 0 ? 9.0 : p.x;
        float right = (edges & 2) != 0 ? 9.0 : 1.0 - p.x;
        float bottom = (edges & 4) != 0 ? 9.0 : p.y;
        float top = (edges & 8) != 0 ? 9.0 : 1.0 - p.y;
        float m = min(min(left, right), min(bottom, top)); // (how far in from the portal's edge, in blocks)
        float t = GameTime * 1200.0;
        float rim = exp(-m * 9.0);
        // the world through it ripples a little near the edge
        vec2 wob = vec2(sin(p.y * 23.0 + t * 2.1 + p.x * 7.0), cos(p.x * 19.0 - t * 1.7 + p.y * 5.0)) * 0.006 * rim;
        float rip = ripples(viewPos); // (and where something went through it lately, rings spreading)
        wob += vec2(rip * 0.014, rip * 0.011);
        vec3 c = reflection(wob);
        float spark = pow(max(0.0, sin(p.x * 40.0 + t * 3.0) * sin(p.y * 37.0 - t * 2.3)), 12.0);
        float glow = rim * (0.75 + 0.25 * sin(t * 2.0 + (p.x + p.y) * 9.0));
        c = mix(c, tint * 1.2, clamp(glow * 0.8, 0.0, 1.0)) + tint * (pow(rim, 4.0) * 0.8 + spark * rim * 0.6);
        c += tint * 0.04; // (a faint tint over all of it)
        c += tint * max(rip, 0.0) * 0.5; // (the ripples' crests catching its colour)
        // (a gleam running slowly round its edge)
        c += tint * pow(0.5 + 0.5 * sin((p.x - p.y) * 2.5 + (p.x + p.y) * 0.7 - t * 1.3), 24.0) * rim * 0.9;
        fragColor = vec4(min(c, vec3(1.0)), 1.0);
        return;
    }

    if (kind == 1) { // round: its frame (seed: 0 gold, 1 silver, 2 dark wood, 3 sunburst, 4 bathroom oval with bulbs)
        int frame = int(seed + 0.5);
        vec2 q = p - 0.5;
        float a = atan(q.y, q.x);
        vec2 dir = normalize(q + vec2(1e-5));
        if (frame == 4) {
            // an oval, chrome round it, eight warm bulbs set in the chrome
            vec2 e = q / vec2(0.36, 0.47);
            float r = length(e) * 0.5;
            if (r > 0.5) discard;
            if (r > 0.44) {
                float k = (r - 0.44) / 0.06;
                float bevel = 0.55 + 0.45 * dot(dir * (k < 0.5 ? -1.0 : 1.0), normalize(vec2(-0.6, 0.8)));
                vec3 c = mix(vec3(0.5, 0.52, 0.55), vec3(0.97, 0.98, 1.0), bevel) * (0.8 + 0.2 * sin(k * 3.14159));
                float bulbs = 1e3;
                for (int i = 0; i < 8; i++) {
                    float t = (float(i) + 0.5) * 0.7853982;
                    vec2 b = vec2(cos(t) * 0.36, sin(t) * 0.47) * 0.94;
                    bulbs = min(bulbs, length(q - b));
                }
                vec3 warm = vec3(1.0, 0.86, 0.6);
                c = mix(c, warm * 1.25, smoothstep(0.03, 0.018, bulbs));
                c += warm * 0.35 * smoothstep(0.07, 0.0, bulbs);
                fragColor = vec4(min(c, vec3(1.0)), 1.0);
                return;
            }
            vec3 c = glass(glow(reflection(vec2(0.0))), p, 15);
            c *= 1.0 - 0.2 * smoothstep(0.38, 0.44, r);
            fragColor = vec4(c, 1.0);
            return;
        }
        float r = length(q);
        if (frame == 3) {
            // a sunburst: a little round glass in a gold ring, gold rays out from it, long and short in turn
            if (r < 0.27) {
                vec3 c = glass(glow(reflection(vec2(0.0))), p, 15);
                c *= 1.0 - 0.25 * smoothstep(0.22, 0.27, r);
                fragColor = vec4(c, 1.0);
                return;
            }
            float u = a / 6.2831853 * 24.0;
            float i = floor(u + 0.5);
            float off = abs(u - i); // (from the ray's middle, in rays)
            float len = mod(i, 2.0) < 0.5 ? 0.5 : 0.42;
            float width = mix(0.3, 0.06, clamp((r - 0.31) / (len - 0.31), 0.0, 1.0));
            bool ring = r < 0.315;
            if (!ring && (r > len || off > width)) discard;
            float bevel = ring ? 0.55 + 0.45 * dot(-dir, normalize(vec2(-0.6, 0.8))) : 0.5 + 0.5 * sign(u - i) * dot(vec2(-dir.y, dir.x), normalize(vec2(-0.6, 0.8)));
            vec3 gold = mix(vec3(0.55, 0.38, 0.1), vec3(1.0, 0.85, 0.4), clamp(bevel, 0.0, 1.0)) * (ring ? 1.0 : 0.85 + 0.15 * (1.0 - off / max(width, 1e-3)));
            fragColor = vec4(gold, 1.0);
            return;
        }
        if (r > 0.5) {
            discard;
        }
        float inner = frame == 2 ? 0.39 : 0.43;
        if (r > inner) {
            float k = (r - inner) / (0.5 - inner);
            float bevel = 0.55 + 0.45 * dot(dir * (k < 0.5 ? -1.0 : 1.0), normalize(vec2(-0.6, 0.8)));
            vec3 c;
            if (frame == 2) { // dark wood, its grain round the ring
                float grain = 0.5 + 0.5 * sin(r * 170.0 + sin(a * 5.0) * 1.6 + hash11(floor(a * 3.0)) * 4.0);
                c = mix(vec3(0.2, 0.11, 0.06), vec3(0.36, 0.22, 0.12), grain) * (0.75 + 0.35 * bevel) * (0.85 + 0.15 * sin(k * 3.14159));
            } else if (frame == 1) { // silver
                c = mix(vec3(0.5, 0.52, 0.56), vec3(0.97, 0.98, 1.0), bevel) * (0.8 + 0.2 * sin(k * 3.14159));
            } else { // gold
                c = mix(vec3(0.55, 0.38, 0.1), vec3(1.0, 0.85, 0.4), bevel) * (0.8 + 0.2 * sin(k * 3.14159));
            }
            fragColor = vec4(c, 1.0);
            return;
        }
        vec3 c = glass(glow(reflection(vec2(0.0))), p, 15); // (the round mirror's own ring is its edge)
        c *= 1.0 - 0.25 * smoothstep(inner - 0.07, inner, r); // (a soft edge to the glass)
        fragColor = vec4(c, 1.0);
        return;
    }

    if (kind == 2) { // cracked: hit hard in one spot - straight cracks running out from it, rings of cracks round it
        // joining them, every shard tilted its own way (its reflection jumps across the cracks), some fallen out
        const int N = 10;
        const float TAU = 6.2831853;
        vec2 hit = vec2(0.32 + 0.36 * hash11(seed * 3.1 + 1.0), 0.32 + 0.36 * hash11(seed * 5.7 + 2.0));
        vec2 d = p - hit;
        float r = length(d);
        float a = atan(d.y, d.x) + 3.14159265;
        // the spokes: each at its own angle; which two this point lies between
        float u = a / TAU * float(N);
        float s0 = floor(u);
        float sec = s0;
        float b0 = s0 + 0.7 * (hash11(mod(s0, float(N)) + seed * 17.0) - 0.5);
        if (u < b0) {
            sec = s0 - 1.0;
        } else {
            float b1 = s0 + 1.0 + 0.7 * (hash11(mod(s0 + 1.0, float(N)) + seed * 17.0) - 0.5);
            if (u >= b1) sec = s0 + 1.0;
        }
        float sA = sec, sB = sec + 1.0;
        float angA = (sA + 0.7 * (hash11(mod(sA, float(N)) + seed * 17.0) - 0.5)) / float(N) * TAU;
        float angB = (sB + 0.7 * (hash11(mod(sB, float(N)) + seed * 17.0) - 0.5)) / float(N) * TAU;
        vec2 dA = -vec2(cos(angA), sin(angA)), dB = -vec2(cos(angB), sin(angB)); // (atan + pi: the angle's turned round)
        float crack = min(abs(d.x * dA.y - d.y * dA.x), abs(d.x * dB.y - d.y * dB.x)); // (straight out from the hit)
        // the rings: straight pieces from spoke to spoke
        float ring = 0.0;
        for (int k = 0; k < 3; k++) {
            float fk = float(k);
            float ra = (0.07 + 0.13 * fk) * (0.75 + 0.5 * hash11(mod(sA, float(N)) * 7.0 + fk * 3.0 + seed * 5.0));
            float rb = (0.07 + 0.13 * fk) * (0.75 + 0.5 * hash11(mod(sB, float(N)) * 7.0 + fk * 3.0 + seed * 5.0));
            if (k == 2 && hash11(sec * 3.7 + seed) < 0.35) continue; // (the outer ring not all the way round)
            vec2 A = dA * ra, B = dB * rb;
            vec2 e = B - A;
            vec2 nrm = normalize(vec2(e.y, -e.x));
            if (dot(nrm, -A) > 0.0) nrm = -nrm; // (pointing away from the hit)
            float side = dot(d - A, nrm);
            if (side > 0.0) ring += 1.0;
            float h = clamp(dot(d - A, e) / dot(e, e), 0.0, 1.0);
            crack = min(crack, length(d - A - e * h));
        }
        float shard = mod(sec, float(N)) * 5.0 + ring + seed * 53.0;
        vec2 rnd = vec2(hash11(shard * 1.3), hash11(shard * 2.7)) - 0.5;
        // each shard tilted: its reflection shifted, and turned a little across it
        vec2 shift = rnd * 0.035 + vec2(-d.y, d.x) * (hash11(shard * 5.3) - 0.5) * 0.06;
        shift *= smoothstep(0.0, 0.04, r);
        vec3 c = glow(reflection(shift)) * (0.82 + 0.25 * hash11(shard * 4.1));
        // fallen out: the dark back of the frame showing
        bool gone = ring >= 1.0 && ring <= 2.0 && hash11(shard * 9.1) < 0.1;
        if (gone) {
            c = vec3(0.07, 0.065, 0.06) * (0.8 + 0.4 * hash11(floor(p.x * 32.0) + floor(p.y * 32.0) * 31.0));
        }
        // the crushed middle: tiny chips, every which way, white with powdered glass
        if (r < 0.05) {
            float ua = a / TAU * 26.0, ur = r * 70.0 + 0.5 * hash11(floor(ua) + seed);
            vec2 cell = vec2(floor(ua), floor(ur));
            vec2 cr = vec2(hash11(cell.x * 3.1 + cell.y * 7.7 + seed), hash11(cell.x * 5.3 + cell.y * 2.9 + seed)) - 0.5;
            c = reflection(cr * 0.05) * (0.7 + 0.3 * hash11(cell.x + cell.y * 13.0)) + vec3(0.3) * (1.0 - r / 0.05);
            vec2 f = fract(vec2(ua, ur));
            crack = min(crack, min(min(f.x, 1.0 - f.x) * r * TAU / 26.0, min(f.y, 1.0 - f.y) / 70.0));
        }
        // the cracks: a dark line, the broken edge beside it catching the light
        float line = 1.0 - smoothstep(0.0012, 0.0028, crack);
        float glint = (1.0 - smoothstep(0.0028, 0.0065, crack)) * (1.0 - line);
        c = mix(c, vec3(0.04), line * 0.85);
        c += vec3(0.85, 0.9, 1.0) * glint * 0.45 * (0.6 + 0.4 * hash11(shard * 6.6));
        fragColor = vec4(min(c, vec3(1.0)), 1.0);
        return;
    }

    if (kind == 3) { // vanity: a frame round the outside, bulbs on it
        const float B = 0.16;
        // (how far from each side's frame, in frame widths; a side joined on to more of the mirror has none)
        float left = (edges & 1) != 0 ? 99.0 : p.x / B;
        float right = (edges & 2) != 0 ? 99.0 : (1.0 - p.x) / B;
        float bottom = (edges & 4) != 0 ? 99.0 : p.y / B;
        float top = (edges & 8) != 0 ? 99.0 : (1.0 - p.y) / B;
        float m = min(min(left, right), min(bottom, top));
        vec3 c;
        if (m < 1.0) {
            // the frame: white lacquer, a little rounded towards the glass
            c = vec3(0.93, 0.9, 0.84) * (0.75 + 0.25 * sin(m * 3.14159));
            // bulbs: two along each side and the top of the frame (not the bottom)
            float bd = 9.0;
            for (int k = 0; k < 2; k++) {
                float at = (float(k) + 0.5) / 2.0;
                if (left < 1.0) bd = min(bd, length(p - vec2(B * 0.5, at)));
                if (right < 1.0) bd = min(bd, length(p - vec2(1.0 - B * 0.5, at)));
                if (top < 1.0) bd = min(bd, length(p - vec2(at, 1.0 - B * 0.5)));
            }
            float glow = smoothstep(0.055, 0.035, bd);
            c = mix(c, vec3(1.0, 0.93, 0.75), glow);
            c += vec3(1.0, 0.8, 0.5) * 0.35 * exp(-bd * bd / 0.004) * (1.0 - glow);
            fragColor = vec4(min(c, vec3(1.0)), 1.0);
            return;
        }
        c = glass(glow(reflection(vec2(0.0))), p, 15); // (its frame is its edge)
        // the bulbs' warm light on the glass near the frame
        float near = min(min(left, right), top);
        c += vec3(0.25, 0.18, 0.08) * exp(-(near - 1.0) * 3.0) * 0.6;
        fragColor = vec4(min(c, vec3(1.0)), 1.0);
        return;
    }

    fragColor = vec4(glass(glow(reflection(vec2(0.0))), p, edges), 1.0);
}
