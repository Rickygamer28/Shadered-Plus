#version 150

// Shadered+'s wave pool, its waves worked out here on the graphics card: the same as WavePool.Waves.height / crest /
// WavePool.calm and WaveMachineRenderer worked out on the CPU each frame - each grid point's height (sharp crests, long
// troughs, chop across, calm at the walls), its slope from its neighbours, its foam - then on to wave_pool.fsh as ever.
// The grid is uploaded once; only the wave's clock and settings change. (The parts of the clock that run on for ever
// come as angles already turned round: a float couldn't hold the ticks since the world began finely enough.)

in vec3 Position;   // (its corner, from the machine; y: just over the still water's top)
in vec2 UV0;        // (the world's x, z, as the CPU gave them)
in ivec2 Grid;      // (its point on the grid, three to a block)
in ivec2 Cell;      // (the pool cell its square is in)

uniform sampler2D Sampler0; // (each cell's distance from the edge, 1 .. 4, 0 not pool: x 255)
uniform sampler2D Sampler1; // (each cell's block and sky light, 0 .. 15: x 255)

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 PoseMat;

uniform ivec2 GridSize;     // (points across, along)
uniform ivec2 PoolSize;     // (cells)
uniform vec2 PoolMin;       // (the pool's corner, from the machine's)
uniform vec2 Way;           // (which way the waves go)
uniform vec4 Wave;          // (height, chop, 2 pi / length, foam)
uniform vec3 Phase;         // (the three clocks, as angles)
uniform float Big;          // (max(0.02, height))
uniform int Foamy;
uniform float Day;
uniform vec3 Tint;

out vec3 vpos;
out vec4 col;
out vec2 wxz;
out vec3 nrm;
out float foam;
out float lift;

float edgeAt(int x, int z) {
    if (x < 0 || z < 0 || x >= PoolSize.x || z >= PoolSize.y) return 0.0;
    return floor(texelFetch(Sampler0, ivec2(x, z), 0).r * 255.0 + 0.5);
}

// WavePool.calm at grid point (i, j): 0 at the wall .. 1 three blocks in, smoothly
float calmAt(int i, int j) {
    int qx = i / 3, qz = j / 3;
    float fx = float(i - qx * 3) / 3.0 - 0.5, fz = float(j - qz * 3) / 3.0 - 0.5;
    int ax = fx < 0.0 ? qx - 1 : qx, az = fz < 0.0 ? qz - 1 : qz;
    float tx = fx < 0.0 ? fx + 1.0 : fx, tz = fz < 0.0 ? fz + 1.0 : fz;
    float e = mix(mix(edgeAt(ax, az), edgeAt(ax + 1, az), tx), mix(edgeAt(ax, az + 1), edgeAt(ax + 1, az + 1), tx), tz);
    float k = clamp((e - 0.5) / 3.0, 0.0, 1.0);
    return k * k * (3.0 - 2.0 * k);
}

// its phase there: along its way (s), across (l)
vec2 frameAt(int i, int j) {
    float dx = PoolMin.x + float(i) / 3.0 - 0.5, dz = PoolMin.y + float(j) / 3.0 - 0.5;
    return vec2(dx * Way.x + dz * Way.y, -dx * Way.y + dz * Way.x);
}

float phaseAt(vec2 f) {
    return f.x * Wave.z - Phase.x + 0.25 * sin(f.y * 0.35);
}

// WavePool.Waves.height
float heightAt(int i, int j, float calm) {
    if (Wave.x <= 0.0) return 0.0;
    vec2 f = frameAt(i, j);
    float s = f.x, l = f.y;
    float main = (exp(sin(phaseAt(f)) - 1.0) - 0.1353) / 0.8647;
    float cross = 0.5 + 0.5 * sin(s * 1.9 + l * 0.8 - Phase.y);
    float fine = 0.5 + 0.5 * sin(s * 3.7 - l * 2.3 - Phase.z);
    return Wave.x * calm * (main * (1.0 - 0.3 * Wave.y) + Wave.y * (cross * 0.32 + fine * 0.14));
}

float heightAt(int i, int j) {
    return heightAt(i, j, calmAt(i, j));
}

void main() {
    int i = Grid.x, j = Grid.y;
    float calm = calmAt(i, j);
    float h = heightAt(i, j, calm);
    // its slope, from its neighbours on the grid (the edge's own point where there's none)
    float hx0 = heightAt(max(i - 1, 0), j), hx1 = heightAt(min(i + 1, GridSize.x - 1), j);
    float hz0 = heightAt(i, max(j - 1, 0)), hz1 = heightAt(i, min(j + 1, GridSize.y - 1));
    float step = 2.0 / 3.0;
    float nx = (hx0 - hx1) / step, nz = (hz0 - hz1) / step;
    float len = sqrt(nx * nx + 1.0 + nz * nz);
    nrm = vec3(nx / len, 1.0 / len, nz / len);

    float fo = 0.0;
    if (Foamy != 0) {
        float crest = clamp((sin(phaseAt(frameAt(i, j))) - 0.8) / 0.18, 0.0, 1.0);
        fo = crest * (0.25 + 0.75 * calm);
        if (calm < 0.6) fo = max(fo, (0.6 - calm) * 2.4 * h / Big); // (breaking at the walls)
        fo *= 0.35 + 0.9 * Wave.w;
    }
    // (as the CPU sent them: out of 255)
    foam = floor(min(1.0, fo) * 255.0 + 0.5) / 255.0;
    lift = floor(min(1.0, h / 0.34) * 255.0 + 0.5) / 255.0;

    // how lit its cell is: its block light, or the sky's by day
    vec2 light = floor(texelFetch(Sampler1, Cell, 0).rg * 255.0 + 0.5) / 15.0;
    float bright = max(0.08, max(light.x * 0.9, light.y * Day));
    col = vec4(Tint, floor(bright * 255.0) / 255.0);

    vec4 posed = PoseMat * vec4(Position.x, Position.y + h, Position.z, 1.0);
    gl_Position = ProjMat * ModelViewMat * posed;
    vpos = posed.xyz;
    wxz = UV0;
}
