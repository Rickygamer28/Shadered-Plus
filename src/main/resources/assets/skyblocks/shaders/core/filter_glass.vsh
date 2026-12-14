#version 150

// Shadered+'s filter blocks (from The Valley Mod by D0nkey100, used with permission): a filter block's faces, each pixel
// showing the world behind it through the filter. Position: from the camera, the world's way round; UV0: where on its face (0 .. 1 each way), plus 4 x which
// of its edges get a frame (1, 2: the u edges; on v the same for the v edges); Color: red, green,
// blue the dye's colour (the dyed filters), alpha which filter (the effect's number, as TVM numbers them).

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
// 1.20.1: the camera's turn already in the positions (block entities' poses hold it): taken back out (client/ViewState)
uniform mat4 ViewRot;
vec3 Pos121;
mat4 MV121;

out vec3 point;
out vec2 onFace;
flat out int frame;
flat out int mode;
flat out vec3 dye;

void main() {
    Pos121 = (inverse(ViewRot) * vec4(Position, 1.0)).xyz;
    MV121 = ModelViewMat * ViewRot;
    gl_Position = ProjMat * MV121 * vec4(Pos121, 1.0);
    point = Pos121;
    onFace = UV0;
    // (which edges get a frame: 4 x the u edges' flags on u, the v edges' on v - the same at every corner)
    frame = int(floor(UV0.x / 4.0)) | int(floor(UV0.y / 4.0)) << 2;
    mode = int(Color.a * 255.0 + 0.5);
    dye = Color.rgb;
}
