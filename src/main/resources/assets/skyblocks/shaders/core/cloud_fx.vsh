#version 150

// Shadered+'s clouds (Color: r how lit, g sunset, b rain, a how far from an outside edge - 0 at it; UV1.x: kind, + 4 while a
// storm cloud flashes): the faces of a cloud that aren't against another cloud, each drawn a few times, a little further out
// each time (shell: 0 on the face .. 2 furthest out) - wisps of fluff cut out of each by noise over the world, so a heap of
// cloud blocks is one soft cloud. Color: r how lit, g how much sunset, b how much rain, a a storm cloud's flash; UV0: where
// it is (x, z, world blocks); UV1: kind (0 cloud, 1 rain, 2 snow, 3 storm), shell; UV2: x its height (y * 64); Normal: the
// way the face looks.

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 world;
out vec4 info;
out vec3 nrm;
flat out int kind;
flat out float flash;
flat out int shell;
flat out vec3 tint; // a plain cloud's dye: a soft pastel of it (white: none)

const vec3 DYES[16] = vec3[16](vec3(0.976, 1.0, 0.996), vec3(0.976, 0.502, 0.114), vec3(0.78, 0.306, 0.741), vec3(0.227, 0.702, 0.855),
        vec3(0.996, 0.847, 0.239), vec3(0.502, 0.78, 0.122), vec3(0.953, 0.545, 0.667), vec3(0.278, 0.31, 0.322), vec3(0.616, 0.616, 0.592),
        vec3(0.086, 0.612, 0.612), vec3(0.537, 0.196, 0.722), vec3(0.235, 0.267, 0.667), vec3(0.514, 0.329, 0.196), vec3(0.369, 0.486, 0.086),
        vec3(0.69, 0.18, 0.149), vec3(0.114, 0.114, 0.129)); // (the dyes' own colours, as on dyed wool)


void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    world = vec3(UV0.x, float(UV2.x) / 64.0, UV0.y);
    info = Color;
    nrm = Normal;
    kind = UV1.x & 3;
    flash = (UV1.x & 4) != 0 ? 1.0 : 0.0;
    int dye = UV1.x >> 3; // (UV1.x: kind, + 4 while flashing, + 8 * (dye + 1) dyed)
    tint = dye > 0 ? mix(vec3(1.0), DYES[min(dye - 1, 15)], 0.5) : vec3(1.0);
    shell = UV1.y;
}
