#version 150

// Shadered+'s geode lamp crystals: faceted prisms, coloured per crystal (Color), lit from inside.

in vec3 Position;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 vColor;
out vec3 vNormal;
out vec3 vView;
out vec3 vPos;

// the eye in view space, view bobbing included (it's in ProjMat): for which way the surface is seen from
vec3 sbEyeView() {
    vec4 e = inverse(ProjMat) * vec4(0.0, 0.0, 1.0, 0.0);
    return abs(e.w) > 1e-6 ? e.xyz / e.w : vec3(0.0);
}

void main() {
    vec4 view = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * view;
    vColor = Color;
    vNormal = normalize(mat3(ModelViewMat) * Normal);
    vView = view.xyz - sbEyeView();
    vPos = Position;
}
