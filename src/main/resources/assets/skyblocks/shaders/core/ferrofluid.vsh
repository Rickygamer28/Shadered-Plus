#version 150

// Shadered+'s ferrofluid: its surface (Position: from the camera, the world's way round; Normal: the surface's, the
// world's way round; Color: how lit it is where it stands).

in vec3 Position;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
// 1.20.1: the camera's turn already in the positions (block entities' poses hold it): taken back out (client/ViewState)
uniform mat4 ViewRot;
vec3 Pos121;
mat4 MV121;

out vec3 worldPos;
out vec3 worldNormal;
out float lit;

void main() {
    Pos121 = (inverse(ViewRot) * vec4(Position, 1.0)).xyz;
    MV121 = ModelViewMat * ViewRot;
    gl_Position = ProjMat * MV121 * vec4(Pos121, 1.0);
    worldPos = Pos121;
    worldNormal = Normal;
    lit = Color.r;
}
