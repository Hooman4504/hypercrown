#version 150

// Additive glowing band: rings, shock fronts, columns, beams and rims. v runs across the band (0..1, brightest at
// 0.5); u runs along it and scrolls. Vertex alpha is the band's intensity.

uniform float GameTime;
uniform vec4 ColorModulator;

in vec2 uv;
in vec4 tint;
in float viewDistance;

out vec4 fragColor;

float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}
float fbm(vec2 p) {
    float sum = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 4; i++) { sum += noise(p) * amp; p = p * 2.03 + vec2(17.0, 9.0); amp *= 0.5; }
    return sum;
}
// Fade far effects gently instead of letting them turn into flat sheets of colour.
float distanceFade(float d) { return 1.0 - smoothstep(180.0, 260.0, d); }

void main() {
    float t = GameTime * 1200.0;
    float across = abs(uv.y * 2.0 - 1.0);
    float core = exp(-across * across * 22.0);
    float halo = exp(-across * across * 3.5);
    float flow = noise(vec2(uv.x * 3.0 - t * 1.4, uv.y * 3.0)) * 0.55 + noise(vec2(uv.x * 11.0 + t * 2.2, uv.y * 7.0)) * 0.45;
    float edge = 1.0 - smoothstep(0.92, 1.0, across);
    float intensity = (core * 1.25 + halo * (0.35 + 0.75 * flow)) * edge * tint.a * distanceFade(viewDistance);
    vec3 color = mix(tint.rgb, vec3(1.0), core * 0.6);
    fragColor = vec4(min(color * intensity, vec3(4.0)), 1.0) * ColorModulator;
}
