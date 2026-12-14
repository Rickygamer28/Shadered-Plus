#version 150

// Shadered+'s weather globe: a box round the glass ball, the ball and what's inside it traced in the fragment stage.
// PoseInv takes the drawn positions back to the block's own space (the camera is at their origin).

in vec3 Position;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
// 1.20.1: the camera's turn already in the positions (block entities' poses hold it): taken back out (client/ViewState)
uniform mat4 ViewRot;
vec3 Pos121;
mat4 MV121;
uniform mat4 PoseInv;

out vec3 lp;
out vec3 eye;

void main() {
    Pos121 = (inverse(ViewRot) * vec4(Position, 1.0)).xyz;
    MV121 = ModelViewMat * ViewRot;
    gl_Position = ProjMat * MV121 * vec4(Pos121, 1.0);
    lp = (PoseInv * vec4(Pos121, 1.0)).xyz;
    // the camera: in a perspective view where the drawn positions' origin is (as for blocks), else (an item in a
    // menu: straight on) far back along the view, from each point
    mat4 iv = inverse(MV121);
    if (ProjMat[2][3] < -0.5) {
        eye = (PoseInv * vec4((iv * vec4(0.0, 0.0, 0.0, 1.0)).xyz, 1.0)).xyz;
    } else {
        vec3 back = (PoseInv * vec4((iv * vec4(0.0, 0.0, 1.0, 0.0)).xyz, 0.0)).xyz;
        eye = lp + normalize(back) * 8.0;
    }
}
