#version 150

// The camera's filters (PhotoFilters.java does the same to the photo itself - keep the two alike). Crop: the photo's
// part of the screen (u0, v0, u1, v1; v up), for the dark edge and the grain (a grain to each of the photo's pixels).

uniform sampler2D DiffuseSampler;
uniform float Filter;
uniform vec4 Crop;

in vec2 texCoord;

out vec4 fragColor;

float contrast(float v, float by) {
    return clamp((v - 0.5) * by + 0.5, 0.0, 1.0);
}

float vignette(vec2 uv, float strength) {
    vec2 d2 = (uv - 0.5) * vec2(1.6, 1.2);
    float d = dot(d2, d2);
    return 1.0 - strength * d * sqrt(d);
}

float grain(ivec2 p) {
    uint n = uint(p.x) * 374761393u + uint(p.y) * 668265263u;
    n = (n ^ (n >> 13u)) * 1274126177u;
    n ^= n >> 16u;
    return float(n & 0xFFFFu) / 65535.0;
}

void main() {
    vec3 c = texture(DiffuseSampler, texCoord).rgb;
    vec2 p = (texCoord - Crop.xy) / (Crop.zw - Crop.xy);
    vec2 uv = vec2(p.x, 1.0 - p.y);
    ivec2 px = ivec2(floor(clamp(uv, 0.0, 0.9999) * vec2(384.0, 288.0)));
    int f = int(Filter + 0.5);
    float l = dot(c, vec3(0.299, 0.587, 0.114));
    if (f == 1) {
        c = vec3(contrast(l, 1.08));
    } else if (f == 2) {
        c = vec3(dot(c, vec3(0.393, 0.769, 0.189)), dot(c, vec3(0.349, 0.686, 0.168)), dot(c, vec3(0.272, 0.534, 0.131)));
        c *= vignette(uv, 0.25);
    } else if (f == 3) {
        c = mix(c, vec3(l), 0.25) * vec3(0.82, 0.80, 0.74) + vec3(0.10, 0.08, 0.06);
        c = c * vignette(uv, 0.45) + (grain(px) - 0.5) * 0.09;
    } else if (f == 4) {
        vec3 s = mix(vec3(l), c, 1.35);
        c = vec3(contrast(s.r, 1.1), contrast(s.g, 1.1), contrast(s.b, 1.1));
    } else if (f == 5) {
        c = vec3(contrast(l, 1.6) * vignette(uv, 0.55) + (grain(px) - 0.5) * 0.05);
    }
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
