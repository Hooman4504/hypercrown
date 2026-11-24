#version 150

// Afterimages: a player's model drawn again as light added over the world, their own skin glowing in the vertex colour,
// with soft bands drifting slantwise across it like the swirl a charged creeper wears and its pixels flickering. The
// vertex alpha is how strong it is: at 0 it is gone, adding nothing (never a dark shape).

uniform sampler2D Sampler0;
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

void main() {
    vec4 skin = texture(Sampler0, uv);
    if (skin.a < 0.1) discard;
    float t = GameTime * 1200.0;
    // The skin's own pixels (skins are 64 wide).
    vec2 px = uv * 64.0;
    float lum = dot(skin.rgb, vec3(0.299, 0.587, 0.114));
    float swirl = 0.5 + 0.5 * sin((px.x + px.y) * 0.5 - t * 4.0 + 2.5 * noise(px * 0.12 + vec2(t * 0.5, 0.0)));
    swirl = swirl * swirl * swirl;
    float flicker = 0.75 + 0.5 * hash(floor(px) + vec2(floor(t * 12.0), 0.0));
    vec3 color = tint.rgb * (0.35 + 0.8 * lum) * flicker + tint.rgb * swirl * 0.6 + vec3(0.6, 0.9, 1.0) * pow(swirl, 6.0) * 0.45;
    float fade = 1.0 - smoothstep(120.0, 200.0, viewDistance);
    fragColor = vec4(color * tint.a * fade, 1.0) * ColorModulator;
}
