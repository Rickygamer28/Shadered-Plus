#version 150

// Shadered+'s HD water (the Water Fountain): UV0 - on the surface, the world's x and z; on a stream, along it (blocks)
// and across it (-1 .. 1). Color: red 0 the surface / 1 a stream, green foam, blue daylight, alpha how see-through.

in vec3 Position;
in vec4 Color;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
// 1.20.1: the camera's turn already in the positions (block entities' poses hold it): taken back out (client/ViewState)
uniform mat4 ViewRot;
vec3 Pos121;
mat4 MV121;

out vec2 uv;
out vec3 viewPos;
out vec4 data;

// the eye in view space, view bobbing included (it's in ProjMat): for which way the surface is seen from
vec3 sbEyeView() {
    vec4 e = inverse(ProjMat) * vec4(0.0, 0.0, 1.0, 0.0);
    return abs(e.w) > 1e-6 ? e.xyz / e.w : vec3(0.0);
}

void main() {
    Pos121 = (inverse(ViewRot) * vec4(Position, 1.0)).xyz;
    MV121 = ModelViewMat * ViewRot;
    vec4 v = MV121 * vec4(Pos121, 1.0);
    gl_Position = ProjMat * v;
    viewPos = v.xyz - sbEyeView();
    uv = UV0;
    data = Color;
}
