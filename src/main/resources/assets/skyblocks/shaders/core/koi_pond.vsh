#version 150

// Shadered+'s koi pond: a box over the water. UV0 = the world position across it (x, z); Color alpha = how high (0 the
// water .. 1 the box's top); Color rgb = the pond's rectangle; UV2 = its shape's row in
// KoiPondData's texture and which blocks round this one are pond. Right in any view (world, mirror).

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in ivec2 UV2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 wray;
out vec2 uv;
out vec4 vColor;
out vec3 vpos;
flat out ivec2 vShape;

// where the eye really is, view bobbing included (Minecraft puts the bob in ProjMat): from the camera, the world's way
// round - rays through the surface start there, or what's seen behind it sways with each step
vec3 sbEye() {
    vec4 e = inverse(ProjMat * ModelViewMat) * vec4(0.0, 0.0, 1.0, 0.0);
    return abs(e.w) > 1e-6 ? e.xyz / e.w : (inverse(ModelViewMat) * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
}

void main() {
    uv = UV0;
    vColor = Color;
    vShape = UV2;
    vpos = Position;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    mat4 iv = inverse(ModelViewMat);
    wray = ProjMat[2][3] < -0.5 ? Position - sbEye() : (iv * vec4(0.0, 0.0, -1.0, 0.0)).xyz;
}
