#version 150

// Shadered+'s lava lamp: a box round the glass. Works out, for the fragment shader, the lamp-space position (block
// units from the lamp block's corner) and the view ray in lamp space - from the box corner each vertex is (UV0.x:
// corner + 10 if big; UV0.y: the lamp's seed) and the eye, so it is right in any view: the world, a mirror, an item.

in vec3 Position;
in vec4 Color;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float ItemMode;
uniform mat4 LampInv;

out vec3 lp;
out vec3 lray;
flat out float seedIn;
flat out float paceIn;
flat out vec4 vColor;
flat out float secondIn;
out vec2 uv;

// where the eye really is, view bobbing included (Minecraft puts the bob in ProjMat): from the camera, the world's way
// round - rays through the surface start there, or what's seen behind it sways with each step
vec3 sbEye() {
    vec4 e = inverse(ProjMat * ModelViewMat) * vec4(0.0, 0.0, 1.0, 0.0);
    return abs(e.w) > 1e-6 ? e.xyz / e.w : (inverse(ModelViewMat) * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
}

void main() {
    vColor = Color;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    int code = int(UV0.x + 0.5);
    int two = code / 40; // (+ 40 a time: two-colour wax, its second colour a dye's, 1 .. 16 - 0 none)
    code -= 40 * two;
    secondIn = float(two) - 1.0;
    float glitter = code >= 20 ? 1.0 : 0.0; // (+ 20: a glitter lamp)
    code -= 20 * int(glitter);
    float big = code >= 10 ? 1.0 : 0.0;
    int corner = code - 10 * int(big);
    uv = vec2(big, glitter);
    vec3 lo = vec3(0.325, 0.305, 0.325), hi = vec3(0.675, 0.805, 0.675);
    if (big > 0.5) { // (client/LavaLampRenderer's big box)
        lo = vec3(0.5 - 0.175 * 1.55, 0.305 * 2.2 - 0.143, 0.5 - 0.175 * 1.55);
        hi = vec3(0.5 + 0.175 * 1.55, 0.805 * 2.2 - 0.143, 0.5 + 0.175 * 1.55);
    }
    lp = mix(lo, hi, vec3(float(corner & 1), float((corner >> 1) & 1), float((corner >> 2) & 1)));
    // (UV0.y: the lamp's seed, plus 2 for each step of its pace)
    float pace = floor(UV0.y * 0.5);
    seedIn = UV0.y - pace * 2.0;
    paceIn = pace;
    mat4 iv = inverse(ModelViewMat);
    bool persp = ProjMat[2][3] < -0.5;
    vec3 dir = persp ? Position - sbEye() : (iv * vec4(0.0, 0.0, -1.0, 0.0)).xyz;
    // in the world the box is only moved, not turned: the ray is the same in the lamp's space; an item can be turned
    lray = ItemMode < 0.5 ? dir : (LampInv * vec4(dir, 0.0)).xyz;
}
