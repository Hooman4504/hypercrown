#version 150

// Additive radial disc: flashes, glowing cores, sun discs, frost and clock faces. uv spans 0..1 over the quad;
// the shape is centred. u values above 1 (uv.x - 2.0 >= 0) select the "ring face" style used by clock/frost faces.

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
    // No ternary inside a larger expression here or below: Veil re-prints core shaders without the brackets around
    // one, which turns "x * (face ? a : b)" into "(x * face) ? a : b" and fails to compile.
    bool face = uv.x >= 2.0;
    float faceAmount = face ? 1.0 : 0.0;
    vec2 p = (uv - vec2(2.0 * faceAmount, 0.0)) * 2.0 - 1.0;
    float r = length(p);
    if (r > 1.0) discard;
    float a = atan(p.y, p.x);
    float intensity;
    if (face) {
        // Engraved face: concentric bands and radial ticks, drifting slowly.
        float bands = smoothstep(0.08, 0.0, abs(fract(r * 4.0 - t * 0.15) - 0.5) - 0.38);
        float ticks = smoothstep(0.9, 1.0, cos(a * 24.0)) * smoothstep(0.6, 0.95, r);
        float grain = fbm(p * 5.0 + vec2(t * 0.05, 0.0));
        intensity = (bands * 0.6 + ticks * 0.8 + grain * 0.25) * (1.0 - smoothstep(0.85, 1.0, r));
    } else {
        float core = exp(-r * r * 7.0);
        float rays = pow(noise(vec2(a * 5.0 + 11.0, t * 0.6)), 3.0) * (1.0 - r) * 0.9;
        intensity = (core * 1.4 + rays) * (1.0 - smoothstep(0.7, 1.0, r));
    }
    intensity *= tint.a * distanceFade(viewDistance);
    float whiten = mix(0.8, 0.2, faceAmount);
    vec3 color = mix(tint.rgb, vec3(1.0), clamp(1.0 - r * 2.2, 0.0, 1.0) * whiten);
    fragColor = vec4(min(color * intensity, vec3(4.0)), 1.0) * ColorModulator;
}
