#version 150

// Shadered+'s hologram: an item's own model (any of its render types), in one see-through colour.

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 uv;
out vec4 vColor;
out vec3 vNormal;
out vec3 wray;
out float wy;

// where the eye really is, view bobbing included (Minecraft puts the bob in ProjMat): from the camera, the world's way
// round - rays through the surface start there, or what's seen behind it sways with each step
vec3 sbEye() {
    vec4 e = inverse(ProjMat * ModelViewMat) * vec4(0.0, 0.0, 1.0, 0.0);
    return abs(e.w) > 1e-6 ? e.xyz / e.w : (inverse(ModelViewMat) * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
}

void main() {
    uv = UV0;
    vColor = Color;
    vNormal = Normal;
    wy = Position.y;
    mat4 iv = inverse(ModelViewMat);
    wray = Position - sbEye();
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
