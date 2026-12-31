#version 150

// The prism's light (prism_light.vsh): the colours of the spectrum, red through orange, yellow, green, cyan and blue
// to violet, soft across a strip; or the white light going in; or (UV0.x 1.5 .. 3.5) a little round spot of light of
// its own colour (Color), twinkling to a star - a diamond's sparkles, the bright spot of a crystal ball. Added onto
// what's there (blended ONE, ONE).

in vec2 uv;
in vec4 tint;

out vec4 fragColor;

vec3 spectrum(float h) {
    h = clamp(h, 0.0, 1.0) * 0.83;
    vec3 c = clamp(vec3(abs(h * 6.0 - 3.0) - 1.0, 2.0 - abs(h * 6.0 - 2.0), 2.0 - abs(h * 6.0 - 4.0)), 0.0, 1.0);
    return c * (1.0 - 0.3 * smoothstep(0.7, 0.83, h)); // (violet the dimmest, as it is)
}

void main() {
    if (uv.x > 1.4) {
        // (a spot: round and soft, a faint cross of rays through it)
        vec2 q = vec2(uv.x - 2.5, uv.y);
        float r2 = dot(q, q);
        float spot = exp(-r2 * 7.0) + 0.35 * exp(-abs(q.x * q.y) * 60.0 - r2 * 2.5);
        float sa = clamp(spot * (1.0 - smoothstep(0.8, 1.0, sqrt(r2))) * tint.a, 0.0, 1.0);
        if (sa < 0.002) discard;
        fragColor = vec4(tint.rgb * sa, 1.0 / 255.0);
        return;
    }
    vec3 c = uv.x < -0.5 ? vec3(1.0) : spectrum(uv.x);
    // (a coloured light: its rainbow leans to its colour)
    c = mix(c, c * tint.rgb * 1.6, 1.0 - step(2.95, tint.r + tint.g + tint.b));
    float across = abs(uv.y);
    float shape = exp(-across * across * 2.5) * (1.0 - smoothstep(0.85, 1.0, across));
    float a = clamp(shape * tint.a, 0.0, 1.0);
    if (a < 0.002) discard;
    // (added as light, blended ONE, ONE, its alpha next to nothing - as spin_aura.fsh)
    fragColor = vec4(c * a, 1.0 / 255.0);
}
