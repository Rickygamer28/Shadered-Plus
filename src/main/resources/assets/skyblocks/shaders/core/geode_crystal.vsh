#version 150

// Shadered+'s geode lamp crystals: faceted prisms, coloured per crystal (Color), lit from inside.

in vec3 Position;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
// 1.20.1: the camera's turn already in the positions (block entities' poses hold it): taken back out (client/ViewState)
uniform mat4 ViewRot;
vec3 Pos121;
mat4 MV121;

out vec4 vColor;
out vec3 vNormal;
out vec3 vView;
out vec3 vPos;

void main() {
    Pos121 = (inverse(ViewRot) * vec4(Position, 1.0)).xyz;
    MV121 = ModelViewMat * ViewRot;
    vec4 view = MV121 * vec4(Pos121, 1.0);
    gl_Position = ProjMat * view;
    vColor = Color;
    vNormal = normalize(mat3(MV121) * (mat3(inverse(ViewRot)) * Normal));
    vView = view.xyz;
    vPos = Pos121;
}
