#version 150

// Something sinking down a bottomless pit's shaft. Above the pit's top it's drawn as it is; below it, where it can only
// be seen through the top (the shaft isn't really there): only where the line from the eye to it passes through the
// hole, as near as the top itself (so the top doesn't cover it, but what's in front of the pit still does), darker and
// darker as it goes down into the dark.

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float TopY;
uniform vec4 Rect;

in vec3 worldPos;
in vec3 eye;
in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
    if (color.a < 0.1) {
        discard;
    }
    if (worldPos.y >= TopY) {
        gl_FragDepth = gl_FragCoord.z;
        fragColor = color;
        return;
    }
    if (eye.y <= TopY) {
        discard;
    }
    float t = (TopY - eye.y) / (worldPos.y - eye.y);
    vec3 h = eye + (worldPos - eye) * t;
    if (h.x < Rect.x || h.x > Rect.z || h.z < Rect.y || h.z > Rect.w) {
        discard;
    }
    vec4 clip = ProjMat * ModelViewMat * vec4(h + normalize(eye - h) * 0.004, 1.0);
    gl_FragDepth = clamp(clip.z / clip.w * 0.5 + 0.5, 0.0, 1.0);
    float depth = TopY - worldPos.y;
    fragColor = vec4(color.rgb * exp(-depth * 0.9), color.a);
}
