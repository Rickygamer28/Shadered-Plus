#version 150

// Shadered+'s clouds kept on the graphics card (CloudGpu): the same vertices cloud_fx.vsh gets, counted from an anchor
// (PoseMat: from it to where the game would have put them), and how lit each is worked out here as the CPU does
// (CloudRenderer.lit): Color r its block light, g its sky light (0 .. 15), b how far from an outside edge; sunset and rain
// (SkyTint) and daylight (Day) for the whole frame.

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 PoseMat;
uniform mat3 NormalMat;
uniform float Day;
uniform vec2 SkyTint;

out vec3 world;
out vec4 info;
out vec3 nrm;
flat out int kind;
flat out float flash;
flat out int shell;

void main() {
    gl_Position = ProjMat * ModelViewMat * (PoseMat * vec4(Position, 1.0));
    world = vec3(UV0.x, float(UV2.x) / 64.0, UV0.y);
    float blockLight = floor(Color.r * 255.0 + 0.5), skyLight = floor(Color.g * 255.0 + 0.5);
    float lit = clamp(max(blockLight, skyLight * max(0.1, Day)) / 15.0, 0.07, 1.0);
    info = vec4(floor(lit * 255.0) / 255.0, SkyTint, Color.b);
    nrm = NormalMat * Normal;
    kind = UV1.x & 3;
    flash = UV1.x >= 4 ? 1.0 : 0.0;
    shell = UV1.y;
}
