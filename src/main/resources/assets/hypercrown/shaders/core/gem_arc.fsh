#version 150

// Additive electric arc: a hard white core that flickers and frays, for lightning, railguns and the orbital column.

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
    float wobble = (noise(vec2(uv.x * 6.0, t * 9.0)) - 0.5) * 0.35;
    float across = abs(uv.y * 2.0 - 1.0 + wobble);
    float core = smoothstep(0.22, 0.0, across);
    float glow = exp(-across * across * 6.0);
    float flicker = 0.7 + 0.3 * noise(vec2(t * 23.0, uv.x * 2.0));
    float sparks = step(0.93, noise(vec2(uv.x * 40.0 - t * 30.0, uv.y * 12.0))) * glow;
    float intensity = (core * 1.6 + glow * 0.55 + sparks) * flicker * tint.a * distanceFade(viewDistance);
    vec3 color = mix(tint.rgb, vec3(1.0), core * 0.8);
    fragColor = vec4(min(color * intensity, vec3(4.0)), 1.0) * ColorModulator;
}
