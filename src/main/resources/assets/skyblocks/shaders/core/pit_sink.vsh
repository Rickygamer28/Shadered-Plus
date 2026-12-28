#version 150

// Shadered+'s bottomless pit: something sinking away down a pit's shaft - drawn as the game draws a dropped thing
// (lit by the world's two lights and the light where it lay), its position from the camera, the world's way round.

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;

out vec3 worldPos;
out vec3 eye;
out vec4 vertexColor;
out vec2 texCoord0;

// where the eye really is, view bobbing included (as the pit's own top works it out, so the two agree)
vec3 sbEye() {
    vec4 e = inverse(ProjMat * ModelViewMat) * vec4(0.0, 0.0, 1.0, 0.0);
    return abs(e.w) > 1e-6 ? e.xyz / e.w : (inverse(ModelViewMat) * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
}

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    worldPos = Position;
    eye = sbEye();
    float light0 = max(0.0, dot(Light0_Direction, Normal));
    float light1 = max(0.0, dot(Light1_Direction, Normal));
    float lit = min(1.0, (light0 + light1) * 0.6 + 0.4);
    vec4 map = texture(Sampler2, clamp(vec2(UV2) / 256.0, vec2(0.5 / 16.0), vec2(15.5 / 16.0)));
    vertexColor = vec4(Color.rgb * lit, Color.a) * map;
    texCoord0 = UV0;
}
