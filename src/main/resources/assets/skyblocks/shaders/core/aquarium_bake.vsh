#version 150

// Shadered+'s aquarium baking: a square over the whole picture.
in vec3 Position;
out vec3 fragPos;
out vec2 faceUV;
out vec4 edges;
flat out int faceIdx;

void main() {
    fragPos = vec3(0.0);
    faceUV = vec2(0.0);
    edges = vec4(0.0);
    faceIdx = 0;
    gl_Position = vec4(Position.xy, 0.0, 1.0);
}
