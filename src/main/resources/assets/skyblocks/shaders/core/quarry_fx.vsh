#version 150

// Shadered+'s quarry looks (glow, added to what's behind): Color its colour and strength; UV0 where in the piece (a beam:
// x -1 .. 1 across, y along it in blocks; a plane: blocks; a box face: 0 .. 1); UV1.x what it is (0 beam, 1 the area's
// outline, 2 the scan plane, 3 an ore seen through the ground, 4 the sky hole's rim, 5 a glowing pixel).

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 col;
out vec2 uv;
flat out int mode;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    col = Color;
    uv = UV0;
    mode = UV1.x;
}
