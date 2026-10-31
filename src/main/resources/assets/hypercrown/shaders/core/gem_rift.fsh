#version 150

// A tear in space: a lens-shaped opening with a torn, burning rim and a churning starlit void inside. u runs along
// the rift (-1..1 tip to tip); v runs across it (-1..1 at the widest point, with margin beyond for the halo).
// Vertex alpha is the rift's opacity.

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

void main() {
    float t = GameTime * 1200.0;
    float along = abs(uv.x);
    // Tapers to sharp tips; matches RiftShape.inLens.
    float lens = pow(max(0.0, 1.0 - along * along), 1.2);
    // Tear the edge: each side of the opening is ragged differently, and the rags crawl.
    float side = uv.y > 0.0 ? 13.0 : 41.0;
    float torn = lens * (0.82 + 0.36 * fbm(vec2(uv.x * 7.0 + side, t * 1.6)));
    float d = abs(uv.y) / max(torn, 0.001);

    float inside = 1.0 - smoothstep(0.88, 1.0, d);
    float fromEdge = (d - 1.0) * 8.0;
    float rim = exp(-fromEdge * fromEdge) * step(along, 1.0);
    float halo = d > 1.0 ? exp(-(d - 1.0) * 1.6) * lens : 0.0;

    // The void: nearly black, with slow currents of the gem's colour and a few stars being dragged along.
    vec2 flow = vec2(uv.x * 5.0 + t * 0.9, uv.y * 2.5 / max(lens, 0.2));
    float current = fbm(flow + fbm(flow * 1.7 - t * 0.5) * 1.5);
    vec3 deep = mix(vec3(0.006, 0.002, 0.016), tint.rgb * 0.42, pow(current, 3.0) * 1.6);
    vec2 starCell = floor(vec2(uv.x * 46.0 + t * 2.4, uv.y * 20.0));
    deep += vec3(0.8, 0.75, 1.0) * step(0.975, hash(starCell)) * inside;

    vec3 hot = mix(tint.rgb, vec3(1.0), 0.72);
    vec3 color = mix(deep, hot, clamp(rim * 1.25, 0.0, 1.0));
    color = mix(color, tint.rgb, clamp(halo * (1.0 - inside), 0.0, 1.0) * (1.0 - rim));
    float alpha = max(max(inside * 0.98, rim), halo * 0.42) * tint.a;
    alpha *= 1.0 - smoothstep(180.0, 260.0, viewDistance);
    if (alpha < 0.004) discard;
    fragColor = vec4(color, alpha) * ColorModulator;
}
