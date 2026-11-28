#version 150

// Hypercrown ice: clear, faceted and reflective.
//  - Looking straight through a facet it is nearly clear (the world behind, bent a little and tinted, when Refract is
//    on; a pale wash otherwise); at a glancing angle it turns to mirror (Fresnel), showing the sky it faces.
//  - The sun (and at night the moon) glints off facets that catch it, so glints flash as the view moves.
//  - Each facet's edges are drawn as fine bright lines, so the sharp shape reads at any distance.
//  - A faint cold light lives in the base of each shard, so ice still shows on a dark night.
// UV0 is (a, c): two barycentric weights of the facet's triangle, zero along the two edges that are drawn.

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform vec2 IceScreen;
uniform vec3 SunDir;
uniform vec3 SunColor;
uniform vec3 SkyColor;
uniform vec3 HorizonColor;
uniform vec3 IceTint;
uniform float Daylight;
uniform float Refract;

in vec3 worldPos;
in vec3 worldNormal;
in vec3 viewNormal;
in vec2 edgeUv;
in vec4 info;

out vec4 fragColor;

vec3 skyIn(vec3 d) {
    vec3 above = mix(HorizonColor, SkyColor, smoothstep(-0.02, 0.6, d.y));
    vec3 below = HorizonColor * 0.22 + vec3(0.015, 0.02, 0.03);
    return mix(below, above, smoothstep(-0.2, 0.02, d.y));
}

void main() {
    float glow = info.r, shade = info.g, light = info.b, alpha = info.a;
    vec3 N = normalize(worldNormal);
    vec3 vn = normalize(viewNormal);
    vec3 V = normalize(-worldPos);
    float facing = dot(N, V);
    // The far side of the shard, seen through it. (No conditional operators here: Veil's shader processor mangles them.)
    float back = step(facing, 0.0);
    float flip = 1.0 - 2.0 * back;
    N *= flip; vn *= flip; facing *= flip;
    float c = clamp(facing, 0.0, 1.0);
    float fresnel = 0.04 + 0.96 * pow(1.0 - c, 4.0);

    // What it reflects: the sky, darker where no sky reaches it, each facet a touch different.
    vec3 R = reflect(-V, N);
    float lit = max(light, 0.12);
    vec3 env = skyIn(R) * lit * (0.8 + 0.4 * shade);
    float s = max(dot(R, SunDir), 0.0);
    vec3 spec = SunColor * (pow(s, 1200.0) * 14.0 + pow(s, 90.0) * 0.7) * light;
    float m = max(dot(R, -SunDir), 0.0);
    spec += vec3(0.62, 0.72, 0.95) * (pow(m, 900.0) * 3.0 + pow(m, 60.0) * 0.12) * (1.0 - Daylight) * light;

    // The drawn edges: a fine line and a soft halo about it, the same width on screen near or far.
    float e = min(edgeUv.x, edgeUv.y);
    float w = max(fwidth(e), 1e-4);
    float line = 1.0 - smoothstep(0.0, w * 1.4, e);
    float halo = 1.0 - smoothstep(0.0, w * 5.0, e);
    // Edges catch more light the more they face away (as a real edge's bevel would) and where the sun glints.
    vec3 edge = mix(IceTint, vec3(1.0), 0.65) * (0.25 + 0.55 * max(lit, 0.3)) * (0.55 + 0.9 * fresnel);

    // What is seen through it.
    vec3 body;
    float a;
    if (Refract > 0.0) {
        vec2 uv = gl_FragCoord.xy / IceScreen + vn.xy * Refract * (0.02 + 0.07 * (1.0 - c));
        vec3 behind = texture(Sampler0, clamp(uv, vec2(0.001), vec2(0.999))).rgb;
        // Ice takes the warmth out of what is behind it, and lends it its own cold blue.
        float grey = dot(behind, vec3(0.3, 0.5, 0.2));
        behind = mix(behind, vec3(grey), 0.35);
        body = behind * mix(vec3(1.0), IceTint, 0.55) * 0.88 + IceTint * 0.1 * lit;
        a = mix(0.9, 0.3, back);
    } else {
        body = IceTint * (0.12 + 0.3 * lit);
        a = mix(0.3, 0.16, back);
    }
    // Frosted toward the base: milky white-blue, lit from within a little, clearing toward the point.
    vec3 frost = mix(IceTint, vec3(1.0), 0.55);
    body = mix(body, frost * (0.25 + 0.6 * lit), clamp(glow * 1.6, 0.0, 0.8));
    a = mix(a, 0.95, clamp(glow * 1.4, 0.0, 0.7));
    vec3 inner = frost * glow * 0.35;

    vec3 color = mix(body, env, fresnel) + spec + inner + edge * (line * 0.75 + halo * 0.18) * mix(1.0, 0.45, back);
    float peak = max(spec.r, max(spec.g, spec.b));
    float outA = clamp(a + fresnel * 0.55 + line * 0.5 + halo * 0.1, 0.0, 1.0);
    outA = max(outA, clamp(peak, 0.0, 1.0));
    fragColor = vec4(color, outA * alpha) * ColorModulator;
}
