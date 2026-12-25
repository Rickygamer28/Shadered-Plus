#version 150

// Shadered+'s camera filter, seen through the viewfinder (client/CameraClient): the screen drawn over itself, corner to
// corner (Position: -1 .. 1 already).

in vec3 Position;
in vec2 UV0;

out vec2 texCoord;

void main() {
    gl_Position = vec4(Position.xy, 0.0, 1.0);
    texCoord = UV0;
}
