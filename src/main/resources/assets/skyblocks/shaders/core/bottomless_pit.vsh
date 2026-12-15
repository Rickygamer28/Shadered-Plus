#version 150

// Shadered+'s bottomless pit: the top of a pit block, a window down a shaft that isn't there. Position: from the
// camera, the world's way round (so the way you look through it); UV0: where on the top (x, z, in the block); Color:
// the hole's extent round it (x0, z0, x1, z1 in blocks from this block, + 128); UV1: where the walls' texture is in the
// block atlas (its corner, in texels); UV2: that texture's size (texels), and how lit the top is (0 .. 255).

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
// 1.20.1: the camera's turn already in the positions (block entities' poses hold it): taken back out (client/ViewState)
uniform mat4 ViewRot;
vec3 Pos121;
mat4 MV121;

out vec3 eyeDir;
out vec2 local;
flat out vec4 rect;
flat out ivec2 spriteAt;
flat out int spriteSize;
flat out float bright;

// where the eye really is, view bobbing included (Minecraft puts the bob in ProjMat): from the camera, the world's way
// round - rays through the surface start there, or what's seen behind it sways with each step
vec3 sbEye() {
    vec4 e = inverse(ProjMat * MV121) * vec4(0.0, 0.0, 1.0, 0.0);
    return abs(e.w) > 1e-6 ? e.xyz / e.w : (inverse(MV121) * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
}

void main() {
    Pos121 = (inverse(ViewRot) * vec4(Position, 1.0)).xyz;
    MV121 = ModelViewMat * ViewRot;
    gl_Position = ProjMat * MV121 * vec4(Pos121, 1.0);
    eyeDir = Pos121 - sbEye();
    local = UV0;
    rect = floor(Color * 255.0 + 0.5) - 128.0;
    spriteAt = UV1;
    spriteSize = max(UV2.x, 1);
    bright = float(UV2.y) / 255.0;
}
