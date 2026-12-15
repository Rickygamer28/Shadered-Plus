#version 150

// Shadered+'s shader skies (chaos, synthwave): a cube around the camera; the direction to each corner goes to the fragment shader.

in vec3 Position;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 dir;

// where the eye really is, view bobbing included (Minecraft puts the bob in ProjMat): from the camera, the world's way
// round - rays through the surface start there, or what's seen behind it sways with each step
vec3 sbEye() {
    vec4 e = inverse(ProjMat * ModelViewMat) * vec4(0.0, 0.0, 1.0, 0.0);
    return abs(e.w) > 1e-6 ? e.xyz / e.w : (inverse(ModelViewMat) * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
}

void main() {
    dir = Position - sbEye();
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
