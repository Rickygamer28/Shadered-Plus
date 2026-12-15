#version 150

// Shadered+'s HD water (the Water Fountain): UV0 - on the surface, the world's x and z; on a stream, along it (blocks)
// and across it (-1 .. 1). Color: red 0 the surface / 1 a stream, green foam, blue daylight, alpha how see-through.

in vec3 Position;
in vec4 Color;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 uv;
out vec3 viewPos;
out vec4 data;

// the eye in view space, view bobbing included (it's in ProjMat): for which way the surface is seen from
vec3 sbEyeView() {
    vec4 e = inverse(ProjMat) * vec4(0.0, 0.0, 1.0, 0.0);
    return abs(e.w) > 1e-6 ? e.xyz / e.w : vec3(0.0);
}

void main() {
    vec4 v = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * v;
    viewPos = v.xyz - sbEyeView();
    uv = UV0;
    data = Color;
}
