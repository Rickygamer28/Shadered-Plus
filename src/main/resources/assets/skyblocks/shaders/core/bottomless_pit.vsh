#version 150

// Shadered+'s bottomless pit: the top of a pit block, a window down a shaft that isn't there. Position: from the
// camera, the world's way round (so the way you look through it); UV0: where on the top (x, z, in the block); Color:
// the hole's extent round it (x0, z0, x1, z1 in blocks from this block, + 128); UV1: where the walls' texture is in the
// block atlas (its corner, in texels); UV2: that texture's size (texels), and how lit the top is (0 .. 255) - with,
// above that, whether eyes look up out of it now and then (bit 8) and the hole's own number for them (bits 9 - 14).

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 eyeDir;
out vec2 local;
flat out vec4 rect;
flat out ivec2 spriteAt;
flat out int spriteSize;
flat out float bright;
flat out vec3 eyes;
flat out vec3 origin;

// where the eye really is, view bobbing included (Minecraft puts the bob in ProjMat): from the camera, the world's way
// round - rays through the surface start there, or what's seen behind it sways with each step
vec3 sbEye() {
    vec4 e = inverse(ProjMat * ModelViewMat) * vec4(0.0, 0.0, 1.0, 0.0);
    return abs(e.w) > 1e-6 ? e.xyz / e.w : (inverse(ModelViewMat) * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
}

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    eyeDir = Position - sbEye();
    local = UV0;
    origin = Position - vec3(UV0.x, 1.0, UV0.y); // (this block's corner, from the camera)
    rect = floor(Color * 255.0 + 0.5) - 128.0;
    spriteAt = UV1;
    spriteSize = max(UV2.x, 1);
    bright = float(UV2.y & 255) / 255.0;
    float seed = float((UV2.y >> 9) & 63) / 63.0;
    eyes = vec3(float((UV2.y >> 8) & 1), seed, fract(seed * 7.31 + 0.13));
}
