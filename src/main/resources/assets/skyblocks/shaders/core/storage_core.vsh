#version 150

// Shadered+'s storage skins (client/StorageSkins): a box round the singularity or whirlpool, traced through in the fragment shader
// in 3D. UV0.x: which corner of the box (0 .. 7); UV0.y: the box's half-size (blocks). Color: red the skin (0 Dyson,
// 1 tesseract, 2 item galaxy, 3 water planet, 4 bubbles, 5 fluid helix), green how full it is, blue 1 in a chamber.
// Position (from the block entity renderer): from the camera, the world's way round.

in vec3 Position;
in vec4 Color;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
// 1.20.1: the camera's turn already in the positions (block entities' poses hold it): taken back out (client/ViewState)
uniform mat4 ViewRot;
vec3 Pos121;
mat4 MV121;

out vec3 lp;          // this point of the box, from its middle (blocks)
flat out vec3 eye;    // the eye, from the box's middle (blocks)
flat out float half_;
flat out int skin;
flat out float full;
flat out float big;
flat out float strength;

void main() {
    Pos121 = (inverse(ViewRot) * vec4(Position, 1.0)).xyz;
    MV121 = ModelViewMat * ViewRot;
    gl_Position = ProjMat * MV121 * vec4(Pos121, 1.0);
    int corner = int(UV0.x + 0.5);
    half_ = UV0.y;
    lp = (vec3(float(corner & 1), float((corner >> 1) & 1), float((corner >> 2) & 1)) * 2.0 - 1.0) * half_;
    // the true eye: the point the whole projection sees from (view bobbing is in the projection - taking the eye as the
    // origin, what's traced slid about against the box as you walked); the box's middle is at Pos121 - lp
    vec4 e = inverse(ProjMat * MV121) * vec4(0.0, 0.0, 1.0, 0.0);
    vec3 eyeCam = abs(e.w) > 1e-6 ? e.xyz / e.w : vec3(0.0);
    eye = lp - Pos121 + eyeCam;
    skin = int(Color.r * 255.0 + 0.5);
    full = Color.g;
    big = Color.b;
    strength = Color.a;
}
