#version 150

// Alpha-blended billowing volume: the Ruby's plume and scorch, the Shadow rift, tornado walls and the Void tear.
// u scrolls the billows, v fades the edges. Vertex alpha is opacity; darker vertex colours read as smoke.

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
    // v from 4 selects a soft round puff of mist (cold air off ice): billows within a circle, fading to nothing at its
    // edge; the whole part of u picks each puff's own pattern.
    if (uv.y >= 4.0) {
        vec2 p = vec2(fract(uv.x), uv.y - 4.0) * 2.0 - 1.0;
        float r = length(p);
        float tm = GameTime * 1200.0;
        float seed = floor(uv.x);
        vec2 m = p * 1.4 + vec2(seed * 3.7 + tm * 0.03, seed * 1.9 - tm * 0.02);
        float puff = fbm(m + fbm(m * 1.5 + 2.0));
        float mistAlpha = smoothstep(0.2, 0.7, puff) * (1.0 - smoothstep(0.25, 1.0, r)) * tint.a * distanceFade(viewDistance);
        if (mistAlpha < 0.01) discard;
        fragColor = vec4(tint.rgb * (0.85 + 0.25 * puff), min(mistAlpha, 0.85)) * ColorModulator;
        return;
    }
    // v from 2 selects a flat, hard-edged disc: the black of a black hole, which billows would let the world through.
    // It has to be v: u scrolls with the world's age and reaches any value you could pick.
    if (uv.y >= 2.0) {
        float r = length(vec2(uv.x, uv.y - 2.0) * 2.0 - 1.0);
        float disc = (1.0 - smoothstep(0.97, 1.0, r)) * tint.a * distanceFade(viewDistance);
        if (disc < 0.01) discard;
        fragColor = vec4(tint.rgb, disc) * ColorModulator;
        return;
    }
    float t = GameTime * 1200.0;
    vec2 q = vec2(uv.x * 2.5 - t * 0.08, uv.y * 2.0 + t * 0.05);
    float billow = fbm(q + fbm(q * 1.7 + 3.0));
    float edge = smoothstep(0.0, 0.25, uv.y) * smoothstep(1.0, 0.75, uv.y);
    float alpha = smoothstep(0.25, 0.75, billow) * edge * tint.a * distanceFade(viewDistance);
    if (alpha < 0.01) discard;
    vec3 color = tint.rgb * (0.55 + 0.7 * billow);
    fragColor = vec4(color, min(alpha, 0.92)) * ColorModulator;
}
