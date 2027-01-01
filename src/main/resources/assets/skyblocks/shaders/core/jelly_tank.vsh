#version 150

// Shadered+'s jellyfish tank: the water's box. UV0.x = which corner (the fragment shader works out where it is),
// UV0.y = how lit the tank is (UV0.x / 8: which jellyfish); Color = the jellyfish's colour. Right in any view (world, mirror, item).

in vec3 Position;
in vec4 Color;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float ItemMode;
uniform mat4 LampInv;

out vec3 wray;
out vec3 lpos;
out float lit;
out vec4 vColor;
flat out float slot; // (a tap lately: client/TankEvents's slot, carried in the alpha - 255 nothing)
flat out float kind; // (which jellyfish: 0 moon jellies, 1 lion's manes, 2 comb jellies, 3 crystal jellies - carried with the corner, 8 apiece)

// where the eye really is, view bobbing included (Minecraft puts the bob in ProjMat): from the camera, the world's way
// round - rays through the surface start there, or what's seen behind it sways with each step
vec3 sbEye() {
    vec4 e = inverse(ProjMat * ModelViewMat) * vec4(0.0, 0.0, 1.0, 0.0);
    return abs(e.w) > 1e-6 ? e.xyz / e.w : (inverse(ModelViewMat) * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
}

void main() {
    vColor = Color;
    slot = 255.0 - floor(Color.a * 255.0 + 0.5);
    lit = UV0.y;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    mat4 iv = inverse(ModelViewMat);
    vec3 dir = ProjMat[2][3] < -0.5 ? Position - sbEye() : (iv * vec4(0.0, 0.0, -1.0, 0.0)).xyz;
    wray = ItemMode < 0.5 ? dir : (LampInv * vec4(dir, 0.0)).xyz;
    int corner = int(UV0.x + 0.5) & 7;
    kind = float(int(UV0.x + 0.5) >> 3);
    lpos = mix(vec3(2.0, 3.3, 2.0), vec3(14.0, 29.0, 14.0), vec3(float(corner & 1), float((corner >> 1) & 1), float((corner >> 2) & 1)));
}
