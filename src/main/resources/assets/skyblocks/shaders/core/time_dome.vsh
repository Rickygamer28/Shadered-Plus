#version 150

// Shadered+'s time crystal's dome (client/TimeCrystalRenderer): a half ball over what it hurries. UV0: where on it this
// is (x round it, y up it: radians). Color: red its speed (0 .. 3), green which side is drawn (0 its inside - the sky -,
// 1 its outside - a glassy rim), alpha how strongly it shows (fading in and out).
// Position: from the camera, the world's way round.

in vec3 Position;
in vec4 Color;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
// 1.20.1: the camera's turn already in the positions (block entities' poses hold it): taken back out (client/ViewState)
uniform mat4 ViewRot;
vec3 Pos121;
mat4 MV121;

out vec2 at;
out vec3 fromEye;
flat out float speed;
flat out float side;
flat out float strength;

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
    at = UV0;
    fromEye = Pos121 - sbEye();
    speed = Color.r * 255.0;
    side = Color.g;
    strength = Color.a;
}
