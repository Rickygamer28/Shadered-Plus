#version 150

// Shadered+'s view through a kaleidoscope (client/KaleidoscopeView): the world folded into eight mirrored wedges round
// the middle, the wedges slowly turning and what they show slowly wandering, seen through a round brass eyepiece.

uniform sampler2D DiffuseSampler;
uniform float Turn;   // seconds
uniform float Aspect; // width / height
uniform float Open;   // 0 .. 1: the eyepiece opening as it's put to the eye

in vec2 texCoord;

out vec4 fragColor;

const float TAU = 6.2831853;
const float N = 8.0;

// (mirrored at the picture's edges, so the folding never runs off it)
vec2 mirrored(vec2 uv) {
    return 1.0 - abs(1.0 - mod(uv, 2.0));
}

void main() {
    vec2 p = (texCoord - 0.5) * vec2(Aspect, 1.0);
    float r = length(p);
    float radius = 0.47 * (0.15 + 0.85 * smoothstep(0.0, 1.0, Open));
    // the eyepiece: outside it dark, its brass rim round it
    if (r > radius + 0.03) {
        fragColor = vec4(0.012, 0.01, 0.008, 1.0);
        return;
    }
    float a = atan(p.y, p.x) + Turn * 0.12;
    float seg = TAU / N;
    float f = mod(a, seg);
    float wedge = min(f, seg - f); // (mirrored each side of the wedge's middle)
    float b = wedge + 0.35 + Turn * 0.03;
    vec2 q = r * vec2(cos(b), sin(b));
    vec2 drift = vec2(sin(Turn * 0.11), cos(Turn * 0.083)) * 0.07;
    vec2 src = mirrored(vec2(0.5) + drift + q / vec2(Aspect, 1.0) * 1.35);
    vec3 col = texture(DiffuseSampler, src).rgb;
    // mirrors: a touch brighter and richer, faint bright seams where the wedges meet, a soft glow in the middle
    float lum = dot(col, vec3(0.299, 0.587, 0.114));
    col = mix(vec3(lum), col, 1.25) * 1.08;
    col += vec3(1.0, 0.97, 0.9) * smoothstep(0.005, 0.0, wedge * r) * 0.14;
    col += vec3(1.0, 0.95, 0.85) * smoothstep(0.12, 0.0, r) * 0.08;
    // darker towards the rim (the tube), then the brass rim
    col *= 0.7 + 0.3 * smoothstep(radius, radius * 0.55, r);
    float rim = smoothstep(radius - 0.004, radius + 0.002, r);
    vec3 brass = vec3(0.62, 0.45, 0.2) * (0.6 + 0.6 * smoothstep(radius + 0.03, radius, r)) * (0.8 + 0.2 * sin(atan(p.y, p.x) * 3.0 + 1.0));
    col = mix(col, brass, rim);
    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
