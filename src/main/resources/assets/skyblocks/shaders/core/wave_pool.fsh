#version 150

// Shadered+'s wave pool: water seen into where it faces you, the sky in it at a slant (Fresnel), the sun's glint, a
// shimmer of small ripples, white foam on the crests and where they break at the walls.

uniform float WaveTime;
uniform float Daylight;
uniform vec4 FogColor;
uniform float FogStart;
uniform float FogEnd;

in vec3 vpos;
in vec4 col;
in vec2 wxz;
in vec3 nrm;
in float foam;
in float lift;

out vec4 fragColor;

float hash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

void main() {
    vec3 V = normalize(-vpos);
    // small ripples over the big waves (in the normal only)
    vec2 q = wxz * 3.0;
    vec3 N = normalize(nrm + vec3(noise(q + vec2(WaveTime * 0.6, 0.0)) - 0.5, 0.0, noise(q.yx - vec2(0.0, WaveTime * 0.5)) - 0.5) * 0.18);
    if (!gl_FrontFacing && dot(N, V) < 0.0) N = -N; // (from under the water)
    float cosT = max(dot(N, V), 0.0);
    float fresnel = 0.02 + 0.98 * pow(1.0 - cosT, 5.0);
    float day = Daylight;
    vec3 R = reflect(-V, N);
    vec3 zenith = mix(vec3(0.02, 0.03, 0.07), vec3(0.32, 0.52, 0.92), day);
    vec3 horizon = mix(vec3(0.05, 0.06, 0.1), vec3(0.72, 0.84, 1.0), day);
    vec3 sky = mix(horizon, zenith, clamp(R.y, 0.0, 1.0));
    vec3 tint = col.rgb;
    float lit = col.a;
    // into the water: its colour, deeper where seen straight down, lighter through a crest's thin top
    vec3 sun = normalize(vec3(0.35, 0.85, 0.4));
    vec3 deep = tint * vec3(0.45, 0.62, 0.72);
    vec3 shallow = mix(tint, vec3(0.25, 0.85, 0.8), 0.45) * 1.05;
    vec3 body = mix(deep, shallow, clamp(lift * 1.3 + (1.0 - cosT) * 0.15, 0.0, 1.0));
    body *= 0.62 + 0.55 * max(dot(N, sun), 0.0) * mix(0.4, 1.0, day);
    vec3 c = mix(body * lit, sky * max(lit, 0.25), clamp(fresnel * 1.1, 0.0, 1.0));
    // the sun's glint (by day)
    c += vec3(1.0, 0.95, 0.85) * pow(max(dot(R, sun), 0.0), 220.0) * 2.5 * day * lit;
    c += vec3(1.0) * pow(max(dot(R, sun), 0.0), 30.0) * 0.08 * day * lit;
    // foam: broken up, drifting
    float fp = noise(wxz * 4.0 + vec2(0.0, WaveTime * 0.7)) * 0.55 + noise(wxz * 11.0 - WaveTime * 0.4) * 0.3 + noise(wxz * 27.0) * 0.15;
    float f = smoothstep(0.62, 0.9, foam * 0.75 + fp * 0.5) * 0.85;
    f += smoothstep(0.75, 0.95, foam) * smoothstep(0.45, 0.7, fp) * 0.3; // (lace trailing the crest)
    c = mix(c, vec3(0.93, 0.96, 1.0) * max(lit, 0.15), clamp(f, 0.0, 0.9));
    float alpha = mix(0.78, 0.96, clamp(fresnel * 1.4, 0.0, 1.0));
    alpha = max(alpha, f);
    // the world's fog
    float d = length(vpos);
    float fog = FogEnd > FogStart ? clamp((d - FogStart) / (FogEnd - FogStart), 0.0, 1.0) : 0.0;
    c = mix(c, FogColor.rgb, fog * FogColor.a);
    fragColor = vec4(c, alpha);
}
