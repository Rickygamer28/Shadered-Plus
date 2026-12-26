#version 150

// Shadered+'s galaxy projector (our own code): the light it throws on the room. At each pixel, where the world already
// drawn there is (from the depth: Sampler0), the direction from the projector to it, and the sky that way, slowly
// turning - a galaxy (glowing nebulae, a band of stars, a bright core), a starry night (with now and then a shooting
// star), the light of the sea (rippling caustics), the real night sky (this world's: its stars turning with the time,
// the moon in its phase, the sun's glow at dusk), a meteor shower, aurora waves, a spiral galaxy or a nebula drift -
// with made-up constellations and little planets (and a comet now and then) on the starry ones. Only on surfaces turned towards it, not where a block stands in
// between (Sampler1: the solid blocks round it), fading out at the edge of its reach. Added on top.

uniform sampler2D Sampler0; // depth
uniform sampler2D Sampler1; // the solid blocks round it: x + 17 z across, y up
uniform mat4 InvViewProj;
uniform vec3 Center;   // the projector's lens, relative to the camera
uniform vec3 GridMin;  // the block map's corner, relative to the camera
uniform float Range;
uniform float Mode;
uniform float Strength;
uniform float GalTime;
uniform float Celestial; // the world's time of day (0 noon), for the real night sky
uniform float MoonPhase; // 0 full .. 4 new .. 7
uniform float Flags;     // 1: constellations shown, 2: planets shown
uniform float Hover;     // the constellation looked at (lit brighter), -1 none
uniform float ConstStars[192]; // the constellations' stars (x y z each: client/GalaxySky - keep alike)
uniform float ConstEnds[8];    // where each constellation's stars end

out vec4 fragColor;

float hash13(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

float vnoise3(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash13(i), hash13(i + vec3(1, 0, 0)), f.x), mix(hash13(i + vec3(0, 1, 0)), hash13(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash13(i + vec3(0, 0, 1)), hash13(i + vec3(1, 0, 1)), f.x), mix(hash13(i + vec3(0, 1, 1)), hash13(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float fbm3(vec3 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) {
        v += a * vnoise3(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        a *= 0.5;
    }
    return v;
}

// stars on the sky: points in cells round the sphere of directions (cells scale per unit), how bright
vec3 stars(vec3 d, float scale, float density, float t) {
    vec3 g = d * scale;
    vec3 base = floor(g - 0.5);
    vec3 col = vec3(0.0);
    for (int z = 0; z <= 1; z++) {
        for (int y = 0; y <= 1; y++) {
            for (int x = 0; x <= 1; x++) {
                vec3 c = base + vec3(x, y, z);
                float h = hash13(c);
                if (h > density) continue;
                vec3 sp = c + vec3(hash13(c + 7.1), hash13(c + 3.3), hash13(c + 5.9));
                vec3 dir = normalize(sp);
                float ang = length(cross(d, dir)) * scale; // (how far, in cells)
                float b = hash13(c + 11.0);
                float tw = 0.7 + 0.3 * sin(t * (1.5 + 3.0 * b) + h * 40.0);
                float r = 0.05 + 0.07 * b;
                float s = smoothstep(r, 0.0, ang) * tw * (0.5 + 1.2 * b * b);
                vec3 tint = b > 0.85 ? vec3(1.0, 0.75, 0.6) : b > 0.7 ? vec3(0.7, 0.8, 1.0) : vec3(1.0);
                col += tint * s;
            }
        }
    }
    return col;
}

float caustic(vec2 p, float t) {
    vec2 q = p;
    float c = 0.0;
    for (int k = 0; k < 2; k++) {
        q += vec2(sin(q.y * 1.3 + t * 0.7), cos(q.x * 1.1 - t * 0.6)) * 0.6;
        c += 0.5 / (1.0 + 8.0 * abs(sin(q.x) * sin(q.y)));
    }
    return clamp(c - 0.3, 0.0, 1.0);
}

vec3 rotY(vec3 d, float a) {
    float c = cos(a), s = sin(a);
    return vec3(c * d.x - s * d.z, d.y, s * d.x + c * d.z);
}

// the sky's own frame (its stars fixed in it): turning slowly; the real night sky, with the world's time, about the
// north-south line as the game's sky does (client/GalaxySky.frame - keep alike)
vec3 frameDir(vec3 d, int mode, float t) {
    if (mode == 3) {
        float a = -Celestial * 6.2831853;
        float c = cos(a), s = sin(a);
        return vec3(c * d.x - s * d.y, s * d.x + c * d.y, d.z);
    }
    return rotY(d, t * 0.035);
}

// a line across the sky from head back to tail, brightest at its head; how bright here
float streak(vec3 d, vec3 head, vec3 tail, float width) {
    vec3 pa = d - tail, ba = head - tail;
    float h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
    return smoothstep(width, 0.0, length(pa - ba * h)) * h;
}

vec3 cstar(int i) {
    return vec3(ConstStars[i * 3], ConstStars[i * 3 + 1], ConstStars[i * 3 + 2]);
}

// the constellations: their stars, and faint lines from one to the next (the one looked at, brighter)
vec3 constellations(vec3 r) {
    vec3 col = vec3(0.0);
    int start = 0;
    for (int c = 0; c < 8; c++) {
        int end = int(ConstEnds[c] + 0.5);
        if (end > start && dot(r, cstar(start)) > 0.72) {
            float hl = abs(float(c) - Hover) < 0.5 ? 1.0 : 0.0;
            for (int i = start; i < end; i++) {
                vec3 a = cstar(i);
                float ang = acos(clamp(dot(r, a), -1.0, 1.0));
                col += vec3(0.9, 0.93, 1.0) * smoothstep(0.022, 0.0, ang) * (0.9 + 0.8 * hl);
                if (i + 1 < end) {
                    vec3 b = cstar(i + 1);
                    vec3 n = normalize(cross(a, b));
                    if (dot(cross(a, r), n) > 0.0 && dot(cross(r, b), n) > 0.0) {
                        col += vec3(0.45, 0.6, 1.0) * smoothstep(0.006, 0.0, abs(dot(r, n))) * (0.3 + 0.7 * hl);
                    }
                }
            }
        }
        start = end;
    }
    return col;
}

// little planets along a tilted path, each going round at its own pace - shaded, one banded with rings, some with moons
// - and now and then a comet
vec3 planets(vec3 r, float t) {
    vec3 N = normalize(vec3(0.2, 1.0, -0.3));
    vec3 U = normalize(cross(N, vec3(0.0, 0.0, 1.0)));
    vec3 V = cross(N, U);
    vec3 col = vec3(0.0);
    for (int i = 0; i < 5; i++) {
        float fi = float(i);
        float th = t * (0.05 / (1.0 + fi * 0.6)) + fi * 1.9;
        vec3 p = normalize(U * cos(th) + V * sin(th) + N * (0.12 * sin(fi * 2.3)));
        float R = i == 2 ? 0.085 : i == 1 ? 0.05 : i == 3 ? 0.045 : 0.035;
        float ang = acos(clamp(dot(r, p), -1.0, 1.0));
        if (ang > R * 3.4) {
            continue;
        }
        vec3 T1 = normalize(cross(p, N)), T2 = cross(p, T1);
        vec2 uv = vec2(dot(r, T1), dot(r, T2)) / R;
        float rr = dot(uv, uv);
        vec3 base = i == 0 ? vec3(0.85, 0.4, 0.25) : i == 1 ? vec3(0.55, 0.75, 1.0) : i == 2 ? vec3(0.9, 0.75, 0.5) : i == 3 ? vec3(0.4, 0.95, 0.9) : vec3(0.75, 0.5, 1.0);
        // its rings (the big one): behind it where it covers them, in front below its middle
        if (i == 2) {
            float ring = length(vec2(uv.x, uv.y * 3.2));
            if (ring > 1.35 && ring < 2.05 && (rr > 1.0 || uv.y < 0.0)) {
                col += vec3(0.85, 0.78, 0.6) * 0.45 * (0.6 + 0.4 * sin(ring * 22.0));
            }
        }
        if (rr < 1.0) {
            float z = sqrt(1.0 - rr);
            float light = clamp(0.15 + 0.85 * dot(normalize(vec3(uv, z)), normalize(vec3(0.6, 0.3, 0.75))), 0.0, 1.0);
            vec3 c = base;
            if (i == 2) {
                c *= 0.8 + 0.2 * sin(uv.y * 16.0 + sin(uv.x * 3.0));
            }
            col = c * light;
        }
        // moons, going round it
        if (i == 1 || i == 2) {
            for (int m = 0; m < 2; m++) {
                float a = t * (0.9 + float(m) * 0.5) + fi + float(m) * 2.5;
                vec2 mp = vec2(cos(a) * (2.4 + float(m) * 0.6), sin(a) * 0.7);
                col += vec3(0.9) * smoothstep(0.18, 0.0, length(uv - mp)) * (sin(a) < 0.0 || length(mp) > 1.0 ? 1.0 : 0.0);
            }
        }
    }
    // a comet, every forty seconds, for a while: a bright head and a long fading tail
    float slot = floor(t / 40.0), ph = fract(t / 40.0);
    if (ph < 0.45 && hash13(vec3(slot, 7.0, 3.0)) > 0.3) {
        vec3 a = normalize(vec3(hash13(vec3(slot, 1, 9)) - 0.5, 0.2 + 0.5 * hash13(vec3(slot, 2, 9)), hash13(vec3(slot, 3, 9)) - 0.5));
        vec3 b = normalize(cross(a, vec3(0.0, 1.0, 0.0)));
        vec3 head = normalize(a + b * (ph / 0.45 - 0.5) * 0.9);
        vec3 tail = normalize(head - b * 0.25 + vec3(0.0, 0.06, 0.0));
        float fade = sin(ph / 0.45 * 3.14159);
        col += vec3(0.7, 0.9, 1.0) * (streak(r, head, tail, 0.03) * 0.5 + smoothstep(0.02, 0.0, length(r - head)) * 1.5) * fade;
    }
    return col;
}

// this world's sky: its stars (always there, brighter at night), the sun's glow at dusk and dawn and its disc by day, the
// moon in its phase opposite it
vec3 realSky(vec3 d, vec3 r, float t) {
    vec3 sun = vec3(-sin(Celestial * 6.2831853), cos(Celestial * 6.2831853), 0.0);
    float night = clamp(-sun.y * 3.0 + 0.3, 0.3, 1.0);
    vec3 col = mix(vec3(0.05, 0.09, 0.2), vec3(0.01, 0.015, 0.05), night);
    col += (stars(r, 22.0, 0.45, t) * 1.2 + stars(r, 50.0, 0.32, t) * 0.55) * night;
    // dusk and dawn: a warm glow along the horizon towards the sun
    vec2 hd = normalize(vec2(d.x, d.z) + vec2(1e-5)), hs = normalize(vec2(sun.x, sun.z) + vec2(1e-5));
    float dusk = exp(-abs(sun.y) * 7.0) * pow(max(dot(hd, hs), 0.0), 2.0) * exp(-abs(d.y) * 3.5);
    col += vec3(1.0, 0.45, 0.2) * dusk * 0.9;
    float sd = dot(d, sun);
    if (sun.y > -0.15) {
        col += vec3(1.0, 0.85, 0.55) * (smoothstep(0.9990, 0.9996, sd) * 1.5 + pow(max(sd, 0.0), 120.0) * 0.4);
    }
    vec3 moon = -sun;
    float md = acos(clamp(dot(d, moon), -1.0, 1.0));
    if (md < 0.05) {
        vec3 T1 = normalize(cross(moon, vec3(0.0, 0.0, 1.0))), T2 = cross(moon, T1);
        vec2 uv = vec2(dot(d, T1), dot(d, T2)) / 0.05;
        float edge = sqrt(max(0.0, 1.0 - uv.y * uv.y));
        int p = int(MoonPhase + 0.5);
        float k = cos(float(p) * 0.785398);
        float side = p <= 4 ? -1.0 : 1.0;
        bool lit = uv.x * side > -k * edge;
        col = lit ? vec3(0.9, 0.9, 0.82) * (0.85 + 0.15 * vnoise3(vec3(uv * 6.0, 1.0))) : vec3(0.05, 0.06, 0.09);
    } else {
        col += vec3(0.6, 0.65, 0.8) * exp(-md * 18.0) * 0.12 * abs(float(int(MoonPhase + 0.5)) - 4.0) / 4.0; // (a glow round it, the fuller the brighter)
    }
    return col;
}

vec3 sky(vec3 d, float t) {
    int mode = int(Mode + 0.5);
    if (mode == 2) { // the sea's light: the bright web of caustics, drifting, blue
        vec3 a = abs(d);
        a /= a.x + a.y + a.z;
        float c = caustic(d.xz * 5.0, t) * a.y + caustic(d.xy * 5.0 + 3.0, t) * a.z + caustic(d.zy * 5.0 + 7.0, t) * a.x;
        return vec3(0.02, 0.1, 0.25) + vec3(0.3, 0.8, 1.0) * c * c * 1.3;
    }
    vec3 r = frameDir(d, mode, t);
    vec3 col;
    if (mode == 3) {
        col = realSky(d, r, t);
    } else if (mode == 1 || mode == 4) { // a starry night (now and then a shooting star) - or a meteor shower
        col = vec3(0.02, 0.035, 0.11) * (0.7 + 0.6 * fbm3(r * 2.0));
        col += stars(r, 22.0, 0.45, t) * 1.3 + stars(r, 50.0, 0.35, t) * 0.6;
        if (mode == 1) {
            float slot = floor(t / 7.0);
            float ph = fract(t / 7.0);
            if (hash13(vec3(slot, 1.0, 2.0)) > 0.4 && ph < 0.12) {
                vec3 a = normalize(vec3(hash13(vec3(slot, 3, 1)) - 0.5, 0.25 + 0.4 * hash13(vec3(slot, 4, 1)), hash13(vec3(slot, 5, 1)) - 0.5));
                vec3 b = normalize(cross(a, vec3(0.0, 1.0, 0.0)));
                vec3 head = normalize(a + b * (ph / 0.12 - 0.5) * 0.6);
                vec3 tail = normalize(head - b * 0.15);
                col += vec3(0.9, 0.95, 1.0) * streak(d, head, tail, 0.012) * (1.0 - ph / 0.12) * 2.0;
            }
        } else {
            // many meteors, streaking out from one point of the sky
            vec3 rad = normalize(vec3(0.3, 0.85, 0.45));
            vec3 B1 = normalize(cross(rad, vec3(0.0, 0.0, 1.0))), B2 = cross(rad, B1);
            for (int k = 0; k < 7; k++) {
                float tt = t * 0.55 + float(k) * 1.618;
                float slot = floor(tt), ph = fract(tt);
                if (hash13(vec3(slot, float(k), 4.0)) < 0.25 || ph > 0.3) {
                    continue;
                }
                float phi = hash13(vec3(slot, float(k), 8.0)) * 6.2831853;
                vec3 w = cos(phi) * B1 + sin(phi) * B2;
                float s0 = 0.2 + 0.5 * hash13(vec3(slot, float(k), 9.0)), s = s0 + ph / 0.3 * 0.45;
                vec3 head = rad * cos(s) + w * sin(s), tail = rad * cos(s - 0.14) + w * sin(s - 0.14);
                col += vec3(0.95, 0.95, 1.0) * streak(d, head, tail, 0.01) * (1.0 - ph / 0.3) * 2.2;
            }
        }
    } else if (mode == 5) { // aurora waves: curtains of green and violet light rippling over a dark sky
        col = vec3(0.01, 0.02, 0.06) + stars(r, 26.0, 0.35, t) * 0.5;
        float az = atan(d.z, d.x);
        for (int k = 0; k < 2; k++) {
            float fk = float(k);
            float y0 = 0.25 - fk * 0.32 + 0.09 * sin(az * 3.0 + t * 0.25 + fk * 2.0) + 0.05 * sin(az * 7.0 - t * 0.4);
            float h = d.y - y0;
            float rise = smoothstep(-0.01, 0.05, h) * exp(-max(h, 0.0) * 4.5);
            float rays = 0.55 + 0.45 * sin(az * 55.0 + fbm3(vec3(az * 3.0, t * 0.15, fk)) * 9.0);
            float wave = 0.6 + 0.4 * sin(az * 2.0 - t * 0.3 + fk);
            vec3 tint = mix(vec3(0.1, 1.0, 0.45), vec3(0.65, 0.3, 1.0), clamp(h * 3.0, 0.0, 1.0));
            col += tint * rise * rays * wave * (k == 0 ? 0.9 : 0.5);
        }
    } else if (mode == 6) { // a spiral galaxy, seen face on: a bright core, arms winding out from it, pink knots in them
        col = vec3(0.005, 0.008, 0.02) + stars(r, 24.0, 0.3, t) * 0.6;
        vec3 G = normalize(vec3(0.0, 0.75, 0.66));
        vec3 A1 = normalize(cross(G, vec3(1.0, 0.0, 0.0))), A2 = cross(G, A1);
        float rho = acos(clamp(dot(r, G), -1.0, 1.0));
        if (rho < 1.1) {
            float phi = atan(dot(r, A2), dot(r, A1));
            float arm = pow(0.5 + 0.5 * cos(2.0 * (phi - log(rho + 0.04) * 2.6 - t * 0.03)), 3.0);
            float disc = exp(-rho * 3.2);
            float n = fbm3(r * 9.0);
            vec3 armCol = mix(vec3(0.35, 0.45, 1.0), vec3(0.75, 0.55, 1.0), n);
            col += armCol * arm * disc * (0.6 + 0.6 * n) * 1.4;
            col += vec3(1.0, 0.45, 0.65) * smoothstep(0.72, 0.85, n) * arm * disc * 1.2;
            col += vec3(1.0, 0.9, 0.7) * exp(-rho * rho * 70.0) * 1.6;
        }
    } else if (mode == 7) { // a nebula drift: clouds of colour slowly drifting and turning into each other
        float a = fbm3(r * 1.8 + vec3(t * 0.02, 0.0, 0.0));
        float b = fbm3(r * 2.6 + vec3(0.0, t * 0.015, 3.0));
        float c = fbm3(r * 3.4 + vec3(5.0, 0.0, t * 0.025));
        col = vec3(0.1, 0.8, 0.75) * smoothstep(0.45, 0.8, a) * 0.6 + vec3(0.9, 0.25, 0.6) * smoothstep(0.5, 0.85, b) * 0.55
                + vec3(1.0, 0.6, 0.2) * smoothstep(0.6, 0.9, c) * 0.4;
        col += stars(r, 30.0, 0.25, t) * 0.5;
    } else { // a galaxy: nebulae in a band, a bright core, stars
        vec3 bandN = normalize(vec3(0.25, 1.0, 0.35));
        float lat = dot(r, bandN);
        float band = exp(-lat * lat / 0.08);
        float n = fbm3(r * 2.4 + vec3(0.0, t * 0.01, 0.0));
        float n2 = fbm3(r * 5.0 + 4.0);
        float neb = smoothstep(0.38, 0.85, n) * (0.35 + 0.9 * band);
        col = mix(vec3(0.35, 0.08, 0.6), vec3(0.08, 0.25, 0.75), smoothstep(0.3, 0.7, n2));
        col = mix(col, vec3(0.85, 0.2, 0.55), smoothstep(0.62, 0.8, n2) * 0.7);
        col *= neb * 0.9;
        col -= vec3(0.15) * smoothstep(0.55, 0.75, fbm3(r * 7.0 + 9.0)) * band; // (dark dust lanes)
        col = max(col, vec3(0.0));
        vec3 coreDir = normalize(cross(bandN, vec3(1.0, 0.0, 0.0)));
        col += vec3(1.0, 0.85, 0.6) * pow(max(dot(r, coreDir), 0.0), 18.0) * band * 0.8; // (the core)
        col += stars(r, 24.0, 0.32 + 0.25 * band, t) * 0.9 + stars(r, 50.0, 0.25, t) * 0.45;
    }
    int f = int(Flags + 0.5);
    if ((f & 1) != 0) {
        col += constellations(r);
    }
    if ((f & 2) != 0) {
        col += planets(r, t);
    }
    return col;
}

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy);
    vec2 size = vec2(textureSize(Sampler0, 0));
    float dep = texelFetch(Sampler0, px, 0).r;
    if (dep >= 1.0) {
        discard;
    }
    vec4 w = InvViewProj * vec4(gl_FragCoord.xy / size * 2.0 - 1.0, dep * 2.0 - 1.0, 1.0);
    vec3 P = w.xyz / w.w;
    vec3 rel = P - Center;
    float dist = length(rel);
    if (dist > Range || dist < 0.3) {
        discard;
    }
    vec3 dir = rel / dist;
    // turned towards it? (the surface's normal from the neighbouring pixels, towards the camera)
    vec3 n = cross(dFdx(P), dFdy(P));
    float nl = length(n);
    if (nl < 1e-9) {
        discard;
    }
    n /= nl;
    if (dot(n, P) > 0.0) n = -n;
    float facing = dot(n, -dir);
    if (facing <= 0.02) {
        discard;
    }
    // a block in between: no light
    float lit = 1.0;
    vec3 from = P + n * 0.04;
    vec3 to = Center;
    float len = length(to - from);
    int steps = int(min(len / 0.2, 48.0));
    for (int i = 1; i < 48; i++) {
        if (i >= steps) break;
        vec3 q = from + (to - from) * (float(i) / float(steps));
        if (length(q - Center) < 0.45) break;
        ivec3 c = ivec3(floor(q - GridMin));
        if (any(lessThan(c, ivec3(0))) || any(greaterThanEqual(c, ivec3(17)))) continue;
        if (texelFetch(Sampler1, ivec2(c.x + 17 * c.z, c.y), 0).r > 0.5) {
            lit = 0.0;
            break;
        }
    }
    if (lit <= 0.0) {
        discard;
    }
    float fade = 1.0 - smoothstep(Range * 0.6, Range, dist);
    float near = clamp(2.4 / (dist + 0.8), 0.35, 1.6);
    vec3 col = sky(dir, GalTime) * (0.35 + 0.65 * facing) * fade * near * Strength * 2.2;
    fragColor = vec4(col, 0.0);
}
