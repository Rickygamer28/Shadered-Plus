#version 150

// Shadered+'s room window: a window with a room behind it that isn't there. Position: from the camera, the world's way
// round; UV0: where on the window (0 .. 1, across from the left as you look at it, up); Color: red the room's own
// number (its colours, its things), green which room (1 .. 8), blue the way the window looks out (0 south, 1 west,
// 2 north, 3 east) + 4 if its lights are on, alpha how light it is outside.

in vec3 Position;
in vec4 Color;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
// 1.20.1: the camera's turn already in the positions (block entities' poses hold it): taken back out (client/ViewState)
uniform mat4 ViewRot;
vec3 Pos121;
mat4 MV121;

out vec3 viewDir;
out vec2 uv;
flat out float seed;
flat out int kind;
flat out int doorish;
flat out float lights;
flat out float day;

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
    int b = int(Color.b * 255.0 + 0.5);
    int facing = b & 3;
    // the window's out, its across (to the right as you look at it) and the way into the room, in the world
    vec3 n = facing == 0 ? vec3(0.0, 0.0, 1.0) : facing == 1 ? vec3(-1.0, 0.0, 0.0) : facing == 2 ? vec3(0.0, 0.0, -1.0) : vec3(1.0, 0.0, 0.0);
    vec3 across = cross(vec3(0.0, 1.0, 0.0), n);
    vec3 rel = Pos121 - sbEye();
    viewDir = vec3(dot(rel, across), rel.y, dot(rel, -n));
    uv = UV0;
    seed = Color.r * 255.0;
    int k = int(Color.g * 255.0 + 0.5);
    kind = k & 15;
    doorish = k >= 16 ? 1 : 0; // (+16: an elsewhere door's glass - no frame, no bars: client/ShaderDoorRenderer)
    lights = (b & 4) != 0 ? 1.0 : 0.0;
    day = Color.a;
}
