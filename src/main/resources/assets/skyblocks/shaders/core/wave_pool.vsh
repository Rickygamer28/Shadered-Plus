#version 150

// Shadered+'s wave pool: its rolling surface. Position from the camera (the world's way round); Color rgb the water's
// colour here, alpha how lit; UV0 the world's x, z; UV1.x foam (0 .. 255); Normal the surface's (the world's way round).

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 vpos;
out vec4 col;
out vec2 wxz;
out vec3 nrm;
out float foam;
out float lift;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vpos = Position;
    col = Color;
    wxz = UV0;
    nrm = Normal;
    foam = float(UV1.x) / 255.0;
    lift = float(UV1.y) / 255.0;
}
