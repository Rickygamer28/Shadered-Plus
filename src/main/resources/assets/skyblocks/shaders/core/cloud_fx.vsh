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

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    world = vec3(UV0.x, float(UV2.x) / 64.0, UV0.y);
    info = Color;
    nrm = Normal;
    kind = UV1.x & 3;
    flash = UV1.x >= 4 ? 1.0 : 0.0;
    shell = UV1.y;
}
