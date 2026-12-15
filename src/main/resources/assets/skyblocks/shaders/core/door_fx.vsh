#version 150

// Shadered+'s doors (client/ShaderDoorRenderer, client/BigDoorRenderer). Position: from the camera; UV0: where on the
// face (in blocks); Color: r how lit, g and b two numbers of its own, a how see-through; UV1: x which look (mode), y a
// seed; UV2: x how far open (0 .. 1000), y ticks since it last opened (0 .. 10000); Normal: which way the face looks
// (shaded as blocks are: lit from above, darker on its sides and under).

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 uv;
out vec4 info;
out vec3 fromEye;
out vec3 nrm;
flat out int mode;
flat out float seed;
flat out float open;
flat out float since;
flat out vec2 size;
flat out float filled;

// where the eye really is, view bobbing included (Minecraft puts the bob in ProjMat): from the camera, the world's way
// round
vec3 sbEye() {
    vec4 e = inverse(ProjMat * ModelViewMat) * vec4(0.0, 0.0, 1.0, 0.0);
    return abs(e.w) > 1e-6 ? e.xyz / e.w : (inverse(ModelViewMat) * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
}

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    uv = UV0;
    info = Color;
    fromEye = Position - sbEye();
    nrm = Normal; // (the world's way round: block entities' poses have no turn of the camera's in them)
    mode = UV1.x;
    seed = float(UV1.y);
    open = float(UV2.x) / 1000.0;
    // (UV2.y: ticks since it opened, 0 .. 250, and the hole it fills: 251 times (its width - 1, its height - 1 times 8, and 64 if it
    // fills one - in a wall - rather than standing by itself))
    int packed = UV2.y;
    since = float(packed % 251);
    int s = packed / 251;
    size = vec2(float(s % 8 + 1), float(s / 8 % 8 + 1));
    filled = s >= 64 ? 1.0 : 0.0;
}
