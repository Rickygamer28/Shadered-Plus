#version 150

// The filters (The Valley Mod's, by D0nkey100 - used with permission: its shaders/program/filters.fsh, the effects
// themselves as they are). Here they're drawn on the filter block's faces over a copy of the picture drawn so far, instead
// of in a pass over the whole screen: this pixel's filter is the face's own (mode), the world behind it the copy's.
// 1 inverted, 2 posterize, 3 grayscale, 4 chromatic aberration, 5 blueprint (21: dyed), 6 Game Boy, 7 pixelation,
// 8 cross stitch, 9 red, 14 screen, 20 tint (dyed); Shadered+'s own: 30 .. 32 lens glass (33, 34: frosted and
// rippled, dyed), 40 sepia, 41 thermal, 42 night vision, 43 halftone, 44 pencil sketch, 45 oil painting, 46 ASCII text,
// 47 VHS tape.

uniform sampler2D Sampler0; // the picture so far
uniform sampler2D Sampler1; // the Screen's light pattern (Shadered's pixel.png, by noodlegamer76)
uniform vec2 ScreenSize;
uniform float GameTime;     // (the VHS tape's rolling)
uniform vec3 CamPos;        // the camera's place in the world (kept under 1024 blocks: only its grid matters)

in vec3 point;
in vec2 onFace;
flat in int frame;
flat in int mode;
flat in vec3 dye;

out vec4 fragColor;

#define DiffuseSampler Sampler0
#define LedSampler Sampler1

vec2 texCoord;
vec2 oneTexel;
vec2 InSize;
float PixelSize;

float luma(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

float lumaAt(vec2 uv) {
    return luma(texture(DiffuseSampler, uv).rgb);
}

// 4 x 4 ordered dither threshold, 0..1.
float bayer(vec2 pixel) {
    int x = int(mod(pixel.x, 4.0));
    int y = int(mod(pixel.y, 4.0));
    int table[16] = int[16](0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5);
    return (float(table[x + y * 4]) + 0.5) / 16.0;
}

vec2 crossStitchCell() {
    float size = PixelSize * 2.5;
    return (floor(texCoord * InSize / size) + 0.5) * size / InSize;
}

vec3 crossStitch(vec3 thread) {
    float size = PixelSize * 2.5;
    vec2 pixel = texCoord * InSize;
    vec2 cellIndex = floor(pixel / size);
    vec2 local = (pixel - cellIndex * size) / size;
    thread = floor(thread * 6.0 + 0.5) / 6.0;
    float under = abs(local.x - local.y) * 0.7071;
    float over = abs(local.x + local.y - 1.0) * 0.7071;
    float width = 0.13;
    vec2 fromCenter = abs(local - 0.5);
    float inside = step(max(fromCenter.x, fromCenter.y), 0.46);
    float weave = 0.04 * (step(0.5, fract(pixel.x / 2.0)) - step(0.5, fract(pixel.y / 2.0)));
    vec3 cloth = vec3(0.93, 0.89, 0.80) + weave;
    float corner = length(min(local, 1.0 - local));
    cloth = mix(vec3(0.55, 0.50, 0.42), cloth, smoothstep(0.06, 0.12, corner));
    vec3 color = cloth;
    if (inside > 0.5 && under < width) {
        float shade = 1.0 - under / width;
        color = thread * (0.70 + 0.35 * shade);
    }
    if (inside > 0.5 && over < width) {
        float shade = 1.0 - over / width;
        color = thread * (0.75 + 0.40 * shade);
    } else if (inside > 0.5 && over < width + 0.03 && under < width) {
        color *= 0.75;
    }
    return clamp(color, 0.0, 1.0);
}

vec2 faceCoords(vec3 world, vec3 normal) {
    vec3 n = abs(normal);
    if (n.y >= n.x && n.y >= n.z) return world.xz;
    if (n.x >= n.z) return world.zy;
    return world.xy;
}

// The Screen (from the Shadered mod by noodlegamer76, its "Screen" pass, as TVM wrote it for its filters): close up, the
// face is a wall of little lights, 64 to a block, each showing the world at its middle through a red / green / blue
// light pattern; further away it fades to a plain window.
void ledCell(out vec2 coord, out vec3 led, out float strength) {
    vec2 grid = faceCoords(CamPos + point, cross(dFdx(point), dFdy(point))) * 64.0;
    strength = clamp((2.4 - length(point)) / (2.4 - 0.7), 0.0, 1.0);
    vec2 toCenter = floor(grid) + 0.5 - grid;
    vec2 dGdx = dFdx(grid);
    vec2 dGdy = dFdy(grid);
    float det = dGdx.x * dGdy.y - dGdx.y * dGdy.x;
    vec2 offset = vec2(0.0);
    if (abs(det) > 0.00001) {
        offset.x = (toCenter.x * dGdy.y - toCenter.y * dGdy.x) / det;
        offset.y = (toCenter.y * dGdx.x - toCenter.x * dGdx.y) / det;
    }
    coord = (clamp(gl_FragCoord.xy + offset, vec2(0.5), InSize - 0.5)) / InSize;
    led = clamp(texture(LedSampler, fract(grid)).rgb, 0.0, 1.0);
}

vec3 posterize(vec3 c) {
    return min(floor(c * 4.0), 3.0) / 3.0;
}

vec3 gameBoy(vec3 c) {
    vec2 cell = floor(texCoord * InSize / 2.0);
    float shade = clamp(luma(c) * 3.0 + bayer(cell) - 0.5, 0.0, 3.0);
    int level = int(floor(shade + 0.5));
    vec3 palette[4] = vec3[4](vec3(0.06, 0.22, 0.06), vec3(0.19, 0.38, 0.19), vec3(0.55, 0.67, 0.06), vec3(0.61, 0.74, 0.06));
    return palette[clamp(level, 0, 3)];
}

vec3 redLens(vec3 c) {
    float l = luma(c);
    return vec3(0.12 + 0.88 * sqrt(l), 0.35 * l * l, 0.35 * l * l);
}

vec3 tintLens(vec3 c, vec3 d) {
    float l = luma(c);
    return mix(vec3(0.35 * l * l), vec3(0.12 + 0.88 * sqrt(l)), d);
}

vec3 blueprintPaper(float line, vec3 d, bool dyed) {
    vec3 paper = dyed ? d * 0.62 + 0.02 : vec3(0.10, 0.30, 0.60);
    vec3 ink = dyed ? mix(d, vec3(1.0), 0.8) : vec3(0.80, 0.90, 1.00);
    return mix(paper, ink, line);
}

float blueprintGrid() {
    vec2 pixel = texCoord * InSize;
    return (mod(pixel.x, 24.0) < 1.0 || mod(pixel.y, 24.0) < 1.0) ? 0.15 : 0.0;
}


// ---- lens glass (Shadered+'s own): 30 frosted, 31 magnifying, 32 rippled ----

float lensHash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

// a step across the face (in face coordinates g) as a step across the screen (pixels): how far the picture behind
// must be looked to one side for the glass to bend it that much
vec2 faceToScreen(vec2 g, vec2 step) {
    vec2 dGdx = dFdx(g);
    vec2 dGdy = dFdy(g);
    float det = dGdx.x * dGdy.y - dGdx.y * dGdy.x;
    if (abs(det) < 1e-9) return vec2(0.0);
    return vec2(step.x * dGdy.y - step.y * dGdy.x, step.y * dGdx.x - step.x * dGdx.y) / det;
}

vec3 behind(vec2 pixel) {
    return texture(DiffuseSampler, clamp(pixel, vec2(0.5), InSize - 0.5) / InSize).rgb;
}

vec3 frosted(vec2 g) {
    // a soft blur a few hundredths of a block wide (on the glass), milky, with a fine frost grain
    vec3 sum = vec3(0.0);
    float turn = lensHash(floor(gl_FragCoord.xy)) * 6.2831;
    for (int i = 0; i < 16; i++) {
        float a = float(i) * 2.39996 + turn;
        float r = sqrt((float(i) + 0.5) / 16.0) * 0.06;
        sum += behind(gl_FragCoord.xy + faceToScreen(g, vec2(cos(a), sin(a)) * r));
    }
    vec3 c = sum / 16.0;
    float grain = lensHash(floor(g * 48.0));
    c = mix(c, vec3(0.90, 0.93, 0.97), 0.26) + (grain - 0.5) * 0.04;
    return c;
}

vec3 magnifying(vec2 f) {
    // in each block: a round lens (what's behind it pulled in from its middle - bigger), a brass ring, dark wood round it
    vec2 d = f - 0.5;
    float r = length(d);
    if (r < 0.40) {
        float k = 0.42;
        vec2 toMid = -d * k;
        vec3 c = vec3(behind(gl_FragCoord.xy + faceToScreen(f, toMid * 1.04)).r,
                      behind(gl_FragCoord.xy + faceToScreen(f, toMid)).g,
                      behind(gl_FragCoord.xy + faceToScreen(f, toMid * 0.96)).b);
        // the glass's curve catching the light: brighter at its rim, a glint up one side
        c += vec3(1.0) * pow(smoothstep(0.26, 0.40, r), 3.0) * 0.18;
        c += vec3(1.0) * pow(max(0.0, 1.0 - length(d - vec2(-0.14, 0.15)) * 9.0), 2.0) * 0.55;
        return c;
    }
    if (r < 0.46) {
        float a = atan(d.y, d.x);
        float shine = 0.75 + 0.25 * sin(a * 2.0 + 1.0);
        return vec3(0.78, 0.58, 0.28) * shine * (r < 0.415 || r > 0.448 ? 0.7 : 1.0);
    }
    vec2 px = floor(f * 16.0);
    float grain = lensHash(vec2(px.y, 3.0)) * 0.5 + lensHash(px) * 0.5;
    return vec3(0.27, 0.18, 0.10) * (0.75 + 0.35 * grain);
}

vec3 rippled(vec2 g) {
    // old window glass: slow waves bending the view, faintly green, a seed bubble here and there
    vec2 bend = vec2(sin(g.y * 11.0 + sin(g.x * 3.1)) * 0.022, sin(g.x * 9.0 + g.y * 2.0) * 0.012);
    vec3 c = behind(gl_FragCoord.xy + faceToScreen(g, bend)) * vec3(0.9, 0.98, 0.93);
    float streak = pow(max(0.0, sin(g.y * 11.0 + sin(g.x * 3.1))), 12.0);
    c += vec3(0.06) * streak;
    vec2 cell = floor(g * 20.0);
    if (lensHash(cell) > 0.985 && length(fract(g * 20.0) - 0.5) < 0.18) c += vec3(0.25);
    return c;
}

// ---- Shadered+'s own filters: 40 sepia, 41 thermal, 42 night vision, 43 halftone ----

// how far this pixel is from the middle of the screen (0 middle, about 1 at the corners): for dark corners
float fromMiddle() {
    vec2 d = (texCoord - 0.5) * vec2(InSize.x / InSize.y, 1.0);
    return length(d) * 1.25;
}

vec3 sepia(vec3 c) {
    // an old photograph: brown tones, a little faded, grainy, darker towards its corners
    float l = luma(c);
    vec3 tone = mix(vec3(0.16, 0.10, 0.06), vec3(1.0, 0.92, 0.76), smoothstep(0.0, 1.0, l));
    tone = mix(tone, vec3(0.86, 0.78, 0.64), 0.12);
    float grain = lensHash(floor(gl_FragCoord.xy / max(1.0, PixelSize * 0.35))) - 0.5;
    tone += grain * 0.07;
    return tone * (1.0 - 0.45 * smoothstep(0.55, 1.25, fromMiddle()));
}

vec3 heat(float t) {
    // a heat camera's colours, cold to hot: black, deep blue, purple, red, orange, yellow, white
    t = clamp(t, 0.0, 1.0);
    vec3 c = mix(vec3(0.0, 0.0, 0.05), vec3(0.10, 0.05, 0.55), smoothstep(0.0, 0.2, t));
    c = mix(c, vec3(0.55, 0.05, 0.60), smoothstep(0.2, 0.38, t));
    c = mix(c, vec3(0.90, 0.10, 0.12), smoothstep(0.38, 0.56, t));
    c = mix(c, vec3(1.00, 0.55, 0.05), smoothstep(0.56, 0.74, t));
    c = mix(c, vec3(1.00, 0.95, 0.25), smoothstep(0.74, 0.9, t));
    return mix(c, vec3(1.0), smoothstep(0.9, 1.0, t));
}

vec3 thermal() {
    // a heat camera: warm things (bright, red and orange - fire, lava, lamps, the sun) hot; the rest cooler, softened
    vec3 sum = vec3(0.0);
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            sum += texture(DiffuseSampler, texCoord + vec2(float(x), float(y)) * oneTexel * 2.0).rgb;
        }
    }
    vec3 c = sum / 9.0;
    float warm = clamp((c.r - c.b) * 0.9 + 0.5, 0.0, 1.0);
    return heat(luma(c) * 0.62 + warm * 0.38);
}

vec3 nightVision(vec3 c) {
    // night-vision goggles: everything brightened, in greens, grainy, faint lines across, dark round the edges
    float l = pow(clamp(luma(c) * 1.7, 0.0, 1.0), 0.55);
    float grain = lensHash(floor(gl_FragCoord.xy / max(1.0, PixelSize * 0.4)) + vec2(17.0, 3.0)) - 0.5;
    l = clamp(l + grain * 0.16, 0.0, 1.0);
    vec3 g = mix(vec3(0.02, 0.10, 0.03), vec3(0.62, 1.0, 0.55), l);
    g *= 0.9 + 0.1 * step(0.5, fract(gl_FragCoord.y / max(2.0, PixelSize * 0.5)));
    return g * (1.0 - smoothstep(0.75, 1.3, fromMiddle()));
}

vec3 pencil() {
    // a pencil sketch on paper: the outlines drawn, the shadows hatched - one way where it's dim, crossed where it's dark
    vec2 px = gl_FragCoord.xy;
    float s = max(1.0, PixelSize * 0.35);
    float l = lumaAt(texCoord);
    float gx = lumaAt(texCoord + vec2(oneTexel.x * s, 0.0)) - lumaAt(texCoord - vec2(oneTexel.x * s, 0.0));
    float gy = lumaAt(texCoord + vec2(0.0, oneTexel.y * s)) - lumaAt(texCoord - vec2(0.0, oneTexel.y * s));
    float edge = smoothstep(0.06, 0.3, length(vec2(gx, gy)));
    float w = max(3.0, PixelSize * 1.1);
    float h1 = smoothstep(0.35, 0.0, abs(fract((px.x + px.y) / w) - 0.5) * 2.0 - 0.45);
    float h2 = smoothstep(0.35, 0.0, abs(fract((px.x - px.y) / w) - 0.5) * 2.0 - 0.45);
    float hatch = h1 * smoothstep(0.62, 0.42, l) + h2 * smoothstep(0.34, 0.16, l) * 0.9;
    float wobble = lensHash(floor(px / max(2.0, PixelSize * 0.6))) * 0.25;
    float ink = clamp(max(edge, hatch * (0.75 + wobble)), 0.0, 1.0);
    vec3 paper = vec3(0.96, 0.95, 0.9) * (0.96 + 0.04 * lensHash(floor(px / 2.0)));
    return mix(paper, vec3(0.22, 0.22, 0.25), ink * 0.85);
}

vec3 oilPaint() {
    // an oil painting: the colours laid on in daubs (each spot the calmest of the four patches round it - Kuwahara),
    // the brush's ridges catching the light
    int r = int(clamp(floor(PixelSize * 1.2), 3.0, 5.0));
    vec3 bestMean = vec3(0.0);
    float bestVar = 1e9;
    for (int q = 0; q < 4; q++) {
        vec2 dir = vec2(q == 0 || q == 2 ? -1.0 : 1.0, q < 2 ? -1.0 : 1.0);
        vec3 sum = vec3(0.0), sum2 = vec3(0.0);
        float n = 0.0;
        for (int j = 0; j <= 5; j++) {
            for (int i = 0; i <= 5; i++) {
                if (i > r || j > r) continue;
                vec3 c = texture(DiffuseSampler, texCoord + dir * vec2(float(i), float(j)) * oneTexel * 1.8).rgb;
                sum += c;
                sum2 += c * c;
                n += 1.0;
            }
        }
        vec3 m = sum / n;
        vec3 v = sum2 / n - m * m;
        float var = v.r + v.g + v.b;
        if (var < bestVar) {
            bestVar = var;
            bestMean = m;
        }
    }
    vec2 px = gl_FragCoord.xy / max(2.0, PixelSize * 0.7);
    // (the brush's strokes: short ridges, each patch of them turned its own way)
    vec2 patch_ = floor(px / 9.0);
    float ang = lensHash(patch_) * 3.14159;
    vec2 along = vec2(cos(ang), sin(ang));
    float ridge = sin(dot(px, vec2(-along.y, along.x)) * 1.1 + lensHash(patch_ + 7.0) * 6.0) * 0.5 + 0.5;
    vec3 c = pow(bestMean, vec3(0.9)) * 1.06;
    c = mix(vec3(luma(c)), c, 1.3); // (richer colours, as paint is)
    c = floor(c * 10.0 + 0.5) / 10.0 * 0.35 + c * 0.65;
    return clamp(c * (0.95 + 0.08 * ridge), 0.0, 1.0);
}

// one character of the ASCII picture, by how much ink it has (0 .. 9: " .:-=+*#%@"), as a 5 x 5 bitmap; on at (x, y)
float glyph(int k, ivec2 at) {
    int rows[50] = int[50](
        0, 0, 0, 0, 0,          // ' '
        0, 0, 0, 0, 4,          // '.'
        0, 4, 0, 4, 0,          // ':'
        0, 0, 14, 0, 0,         // '-'
        0, 14, 0, 14, 0,        // '='
        0, 4, 14, 4, 0,         // '+'
        21, 14, 31, 14, 21,     // '*'
        10, 31, 10, 31, 10,     // '#'
        25, 26, 4, 11, 19,      // '%'
        14, 17, 23, 22, 15);    // '@'
    if (at.x < 0 || at.y < 0 || at.x > 4 || at.y > 4) return 0.0;
    int row = rows[k * 5 + (4 - at.y)];
    return float((row >> (4 - at.x)) & 1);
}

vec3 asciiText() {
    // the world as text on a dark screen: each little cell one character, heavier where it's brighter, in its colour
    float size = max(6.0, PixelSize * 1.75);
    vec2 cell = floor(gl_FragCoord.xy / size);
    vec2 centre = (cell + 0.5) * size;
    vec3 c = texture(DiffuseSampler, clamp(centre, vec2(0.5), InSize - 0.5) / InSize).rgb;
    float l = luma(c);
    int k = int(clamp(floor(pow(l, 0.85) * 10.0), 0.0, 9.0));
    vec2 in_ = (gl_FragCoord.xy - cell * size) / size; // (0 .. 1 in the cell)
    ivec2 at = ivec2(floor((in_ - 0.1) / 0.8 * 5.0));
    float on = glyph(k, at);
    vec3 ink = normalize(c + 0.02) * 1.2 * (0.55 + 0.45 * l);
    return mix(vec3(0.02, 0.025, 0.03), ink, on);
}

vec3 vhs() {
    // an old video tape: the colours bleeding sideways and a little blurred, scan lines, snow, and now and then a band
    // of tracking trouble rolling up the picture, the lines in it jerked sideways
    float t = GameTime * 24000.0 / 20.0; // (seconds)
    vec2 uv = texCoord;
    float y = uv.y;
    float band = fract(t * 0.07);
    float inBand = smoothstep(0.06, 0.0, abs(y - band)) * step(0.5, fract(t * 0.031 + 0.2));
    float line = floor(gl_FragCoord.y / max(1.0, PixelSize * 0.5));
    uv.x += (lensHash(vec2(line, floor(t * 12.0))) - 0.5) * 0.02 * inBand;
    uv.x += sin(y * 40.0 + t * 3.0) * 0.0007;
    float bleed = oneTexel.x * max(4.0, PixelSize * 2.2);
    vec3 c = vec3(0.0);
    for (int i = -3; i <= 3; i++) {
        c += texture(DiffuseSampler, uv + vec2(float(i) * oneTexel.x * max(1.0, PixelSize * 0.4), 0.0)).rgb;
    }
    c /= 7.0;
    c.r = mix(c.r, texture(DiffuseSampler, uv + vec2(bleed, 0.0)).r, 0.75);
    c.b = mix(c.b, texture(DiffuseSampler, uv - vec2(bleed, 0.0)).b, 0.75);
    c = mix(vec3(luma(c)), c, 0.75) * vec3(1.05, 0.95, 1.1) + vec3(0.03, 0.0, 0.04); // (washed out, a magenta cast)
    float scan = 0.78 + 0.22 * step(0.5, fract(gl_FragCoord.y / max(2.0, PixelSize * 0.5)));
    float snow = lensHash(gl_FragCoord.xy + vec2(floor(t * 24.0) * 13.0, 0.0));
    c = c * scan + (snow - 0.5) * (0.09 + 0.5 * inBand);
    c += vec3(0.18) * inBand * step(0.93, lensHash(vec2(line * 0.37, floor(t * 30.0)))); // (white streaks in the band)
    return clamp(c, 0.0, 1.0);
}

vec3 halftone() {
    // a comic-book print: the picture in flat, bright colours, its shadows as dots of ink on a slanted grid
    float size = PixelSize * 1.6;
    mat2 turn = mat2(0.7071, -0.7071, 0.7071, 0.7071);
    vec2 q = turn * gl_FragCoord.xy / size;
    vec2 cell = floor(q) + 0.5;
    vec2 centre = transpose(turn) * cell * size;
    vec3 c = texture(DiffuseSampler, clamp(centre, vec2(0.5), InSize - 0.5) / InSize).rgb;
    vec3 flat_ = floor(c * 4.0 + 0.5) / 4.0;
    float r = sqrt(clamp(1.0 - luma(c), 0.0, 1.0)) * 0.62;
    float d = length(q - cell);
    vec3 paper = mix(flat_, vec3(1.0, 0.98, 0.92), 0.3);
    vec3 ink = flat_ * 0.28;
    return mix(ink, paper, smoothstep(r - 0.06, r + 0.06, d));
}

void main() {
    InSize = max(ScreenSize, vec2(1.0));
    texCoord = gl_FragCoord.xy / InSize;
    oneTexel = 1.0 / InSize;
    PixelSize = max(4.0, floor(InSize.y / 270.0 + 0.5));
    vec3 color = texture(DiffuseSampler, texCoord).rgb;
    vec3 result = color;
    if (mode == 1) {
        result = 1.0 - color;
    } else if (mode == 2) {
        result = posterize(color);
    } else if (mode == 3) {
        result = vec3(luma(color));
    } else if (mode == 4) {
        vec2 shift = vec2(oneTexel.x * max(3.0, InSize.y / 270.0), 0.0);
        result = vec3(texture(DiffuseSampler, texCoord + shift).r, color.g, texture(DiffuseSampler, texCoord - shift).b);
    } else if (mode == 5 || mode == 21) {
        float gx = lumaAt(texCoord + vec2(oneTexel.x, 0.0)) - lumaAt(texCoord - vec2(oneTexel.x, 0.0));
        float gy = lumaAt(texCoord + vec2(0.0, oneTexel.y)) - lumaAt(texCoord - vec2(0.0, oneTexel.y));
        float edge = smoothstep(0.05, 0.25, length(vec2(gx, gy)));
        result = blueprintPaper(max(edge, blueprintGrid()), dye, mode == 21);
    } else if (mode == 6) {
        result = gameBoy(color);
    } else if (mode == 7) {
        vec2 cell = (floor(texCoord * InSize / PixelSize) + 0.5) * PixelSize / InSize;
        result = texture(DiffuseSampler, cell).rgb;
    } else if (mode == 8) {
        result = crossStitch(texture(DiffuseSampler, crossStitchCell()).rgb);
    } else if (mode == 9) {
        result = redLens(color);
    } else if (mode == 14) {
        vec2 coord;
        vec3 led;
        float strength;
        ledCell(coord, led, strength);
        result = mix(color, led * texture(DiffuseSampler, coord).rgb, strength);
    } else if (mode == 20) {
        result = tintLens(color, dye);
    } else if (mode == 30 || mode == 32 || mode == 33 || mode == 34) {
        vec2 g = faceCoords(CamPos + point, cross(dFdx(point), dFdy(point)));
        result = mode == 30 || mode == 33 ? frosted(g) : rippled(g);
        if (mode == 33) result = result * mix(vec3(1.0), dye, 0.7) + dye * 0.08; // (stained: frosted glass in the dye's colour)
        if (mode == 34) result = result / vec3(0.9, 0.98, 0.93) * mix(vec3(1.0), dye, 0.6); // (stained: tinted, not green)
    } else if (mode == 40) {
        result = sepia(color);
    } else if (mode == 41) {
        result = thermal();
    } else if (mode == 42) {
        result = nightVision(color);
    } else if (mode == 43) {
        result = halftone();
    } else if (mode == 44) {
        result = pencil();
    } else if (mode == 45) {
        result = oilPaint();
    } else if (mode == 46) {
        result = asciiText();
    } else if (mode == 47) {
        result = vhs();
    } else if (mode == 31) {
        result = magnifying(fract(onFace / 4.0) * 4.0);
    }
    // the frame round the pane's edges (not filtered): dark, a lighter line inside it, two sixteenths of a block
    vec2 f = fract(onFace / 4.0) * 4.0; // (where on the face, without the flags)
    float edge = 9.0;
    if (gl_FrontFacing) { // (from inside the pane: no frames)
        if ((frame & 1) != 0) edge = min(edge, f.x);
        if ((frame & 2) != 0) edge = min(edge, 1.0 - f.x);
        if ((frame & 4) != 0) edge = min(edge, f.y);
        if ((frame & 8) != 0) edge = min(edge, 1.0 - f.y);
    }
    if (edge < 1.0 / 16.0) {
        result = vec3(0.20, 0.22, 0.25);
    } else if (edge < 2.0 / 16.0) {
        result = vec3(0.38, 0.41, 0.46);
    }
    fragColor = vec4(result, 1.0);
}
