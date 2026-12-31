#version 150

// Shadered+'s solar collector panel (client/SolarCollectorRenderer). Position: camera-relative, world-aligned. UV0: where on it. Color: rgb how lit, a how strongly the sun shines on it.
// Normal: its face's real normal (world).

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 uv;
out vec4 col;
out vec3 nrm;
out vec3 pos;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    uv = UV0;
    col = Color;
    nrm = Normal;
    pos = Position;
}
