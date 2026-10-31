#version 150

// Restrained screen-space accents for gem impacts: a brief flash, a heat shimmer and Time Quartz desaturation.
// Each is driven by a uniform that the client keeps at zero unless an effect is active and enabled.

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

uniform float Time;
uniform float Flash;
uniform float FlashR;
uniform float FlashG;
uniform float FlashB;
uniform float Heat;
uniform float Desaturate;
uniform float Warp;
uniform float WarpX;
uniform float WarpY;
uniform float WarpWidth;
uniform float WarpHeight;
uniform float WarpRoll;
uniform float Impact;
uniform float ImpactInvert;
uniform float ImpactX;
uniform float ImpactY;
uniform float ImpactR;
uniform float ImpactG;
uniform float ImpactB;

out vec4 fragColor;

// Bends the image around a Void Emerald rift: the world is drawn toward the slit and ripples, strongest beside it.
vec2 lensed(vec2 coord) {
    float aspect = oneTexel.y / oneTexel.x;
    vec2 center = vec2(WarpX, WarpY);
    vec2 p = (coord - center) * vec2(aspect, 1.0);
    float c = cos(WarpRoll), s = sin(WarpRoll);
    p = vec2(c * p.x + s * p.y, -s * p.x + c * p.y);
    vec2 q = p / vec2(WarpWidth * 1.5, WarpHeight * 4.0 + 0.02);
    float fall = exp(-dot(q, q)) * Warp;
    float t = Time * 6.2831853;
    p.y *= 1.0 + 0.9 * fall;
    p.x *= 1.0 + 0.22 * fall;
    p += vec2(sin(q.y * 7.0 + t * 5.0), sin(q.x * 6.0 - t * 4.0)) * fall * WarpHeight * 0.14;
    p = vec2(c * p.x - s * p.y, s * p.x + c * p.y);
    return clamp(center + p / vec2(aspect, 1.0), vec2(0.0), vec2(1.0));
}

float step_(float edge, float x) {
    return x < edge ? 0.0 : 1.0;
}

float lumaAt(vec2 coord) {
    return dot(texture(DiffuseSampler, coord).rgb, vec3(0.299, 0.587, 0.114));
}

// An impact frame: the picture reduced to hard ink, outlines kept, speed lines radiating from the blow.
vec3 impactFrame(vec2 coord, float luma) {
    float aspect = oneTexel.y / oneTexel.x;
    vec2 d = (coord - vec2(ImpactX, ImpactY)) * vec2(aspect, 1.0);
    float radius = length(d), angle = atan(d.y, d.x);
    vec2 step = oneTexel * 1.5;
    float edge = abs(lumaAt(coord + vec2(step.x, 0.0)) - lumaAt(coord - vec2(step.x, 0.0)))
            + abs(lumaAt(coord + vec2(0.0, step.y)) - lumaAt(coord - vec2(0.0, step.y)));
    float ink = step_(0.42, luma);
    ink *= 1.0 - smoothstep(0.08, 0.2, edge);
    float spoke = fract(sin(floor(angle * 34.0) * 127.1) * 43758.5453);
    float lines = step_(0.7, spoke) * smoothstep(0.28, 0.75, radius);
    float paper = max(ink, lines);
    if (ImpactInvert > 0.5) paper = 1.0 - paper;
    return mix(vec3(ImpactR, ImpactG, ImpactB) * 0.08, vec3(1.0), paper);
}

void main() {
    vec2 coord = texCoord;
    if (Warp > 0.0) coord = lensed(coord);
    if (Heat > 0.0) {
        float t = Time * 6.2831853;
        float wave = sin(coord.y * 90.0 + t * 8.0) * 0.5 + sin(coord.x * 70.0 - t * 6.0 + coord.y * 20.0) * 0.5;
        coord += vec2(wave, wave * 0.6) * Heat * 0.0035;
    }
    vec3 color = texture(DiffuseSampler, coord).rgb;
    float luma = dot(color, vec3(0.299, 0.587, 0.114));
    color = mix(color, vec3(luma) * vec3(0.92, 0.95, 1.08), Desaturate);
    color += vec3(FlashR, FlashG, FlashB) * Flash;
    if (Impact > 0.5) color = impactFrame(coord, luma);
    fragColor = vec4(min(color, vec3(1.0)), 1.0);
}
