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
uniform float Tunnel;
uniform float RippleA;
uniform float RippleAX;
uniform float RippleAY;
uniform float RippleARadius;
uniform float RippleAWidth;
uniform float RippleAPinch;
uniform float RippleB;
uniform float RippleBX;
uniform float RippleBY;
uniform float RippleBRadius;
uniform float RippleBWidth;
uniform float RippleBPinch;
uniform float Impact;
uniform float ImpactInvert;
uniform float ImpactX;
uniform float ImpactY;
uniform float ImpactR;
uniform float ImpactG;
uniform float ImpactB;
uniform float ImpactStyle;
uniform float ImpactSeed;
uniform float Whiteout;
uniform float WhiteoutTime;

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

// Bends the image around a point where space was folded (a crown teleport) or struck (a blast): a ring of refraction
// at the given radius pushes the picture outward, and the middle is pinched in toward the point. Radius and width are
// in screen heights. Returns how far to move the sample, and adds the ring's brightness to glint.
vec2 rippled(vec2 coord, float strength, vec2 center, float radius, float width, float pinch, inout float glint) {
    float aspect = oneTexel.y / oneTexel.x;
    vec2 p = (coord - center) * vec2(aspect, 1.0);
    float r = length(p);
    vec2 dir = r > 0.0001 ? p / r : vec2(0.0);
    float d = (r - radius) / max(width, 0.002);
    float band = exp(-d * d);
    float inside = exp(-r * r / max(radius * radius * 0.6, 0.0004));
    glint += band * strength;
    float shift = (band * 0.035 - inside * pinch * 0.06) * strength;
    return -dir * shift / vec2(aspect, 1.0);
}

float step_(float edge, float x) {
    return x < edge ? 0.0 : 1.0;
}

float lumaAt(vec2 coord) {
    return dot(texture(DiffuseSampler, coord).rgb, vec3(0.299, 0.587, 0.114));
}

float snowHash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

// Whiteout's blizzard on the eyes of those caught in it: the picture washed out nearly to white, its colour gone, only the
// edges of things left (faint grey lines where the light changes), so they can still make out the blocks at their feet
// but can barely tell where they are; and snow driving across the view in three layers, near flakes big and fast.
vec3 whiteout(vec2 coord, vec3 color, float strength) {
    vec2 texel = oneTexel * 1.5;
    float edge = abs(lumaAt(coord + vec2(texel.x, 0.0)) - lumaAt(coord - vec2(texel.x, 0.0)))
            + abs(lumaAt(coord + vec2(0.0, texel.y)) - lumaAt(coord - vec2(0.0, texel.y)));
    float luma = dot(color, vec3(0.299, 0.587, 0.114));
    vec3 white = vec3(0.92, 0.95, 0.98);
    // What is left of the world: its light, faint, and its edges.
    vec3 washed = mix(white, vec3(luma) * vec3(0.93, 0.96, 1.0), 0.22) - vec3(0.55, 0.52, 0.48) * clamp(edge * 2.2, 0.0, 0.45);
    float aspect = oneTexel.y / oneTexel.x;
    float snow = 0.0;
    for (int i = 0; i < 3; i++) {
        float layer = float(i);
        float scale = 26.0 + layer * 34.0;
        vec2 drift = vec2(-0.55 - 0.25 * layer, -0.35) * WhiteoutTime * (1.6 - layer * 0.35);
        vec2 p = (coord * vec2(aspect, 1.0) + drift) * scale;
        p.x += sin(p.y * 0.21 + WhiteoutTime * 2.0 + layer) * 0.6;
        vec2 cell = floor(p), f = fract(p) - 0.5;
        float seed = snowHash(cell + layer * 17.0);
        float size = 0.07 + 0.09 * (2.0 - layer) * 0.5;
        // A flake streaked along the wind.
        vec2 q = vec2(f.x * 0.55 + f.y * 0.3, f.y - f.x * 0.2);
        float flake = step(0.82, seed) * (1.0 - smoothstep(size * 0.5, size, length(q - vec2(seed - 0.5, fract(seed * 7.0) - 0.5) * 0.5)));
        snow += flake * (0.55 + 0.25 * (2.0 - layer));
    }
    vec3 result = mix(color, washed, strength) + vec3(1.0) * min(snow, 1.0) * 0.6 * strength;
    return result;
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
    if (ImpactStyle > 0.5) {
        // Overdriven: heavier lines closing in, thrown anew each instant, and lightning cracked across the picture from the
        // blow to its edges: jagged spokes, each kinked in steps as it runs out, forking further off.
        float heavy = fract(sin((floor(angle * 26.0) + ImpactSeed * 7.0) * 91.7) * 43758.5453);
        paper = max(ink, step_(0.58, heavy) * smoothstep(0.16, 0.5, radius));
        float crack = 0.0;
        for (int i = 0; i < 9; i++) {
            float seed = float(i) * 13.7 + ImpactSeed * 3.1;
            float spokeAt = (float(i) + 0.7 * fract(sin(seed) * 4375.85)) / 9.0 * 6.2831853 - 3.1415927;
            float ring = radius * 11.0, step0 = floor(ring);
            float kink = mix(fract(sin(step0 * 41.3 + seed) * 9631.7), fract(sin((step0 + 1.0) * 41.3 + seed) * 9631.7), fract(ring)) - 0.5;
            float fork = i % 2 == 0 ? 0.0 : max(0.0, radius - 0.35) * 0.35;
            float turn = mod(angle - spokeAt + 3.1415927, 6.2831853) - 3.1415927;
            float away = min(abs(turn * radius + kink * 0.13), abs(turn * radius + kink * 0.13 - fork));
            crack = max(crack, step_(away, 0.004 + 0.011 * smoothstep(1.1, 0.1, radius)) * step_(abs(turn), 1.2));
        }
        paper = max(paper, crack);
        // The blow itself, a hard white star.
        paper = max(paper, step_(radius, 0.07 + 0.05 * fract(sin((floor(angle * 9.0) + ImpactSeed) * 57.3) * 4375.85)));
    }
    if (ImpactInvert > 0.5) paper = 1.0 - paper;
    if (ImpactStyle > 1.5) return mix(vec3(ImpactR, ImpactG, ImpactB) * vec3(0.05, 0.25, 0.9), vec3(0.93, 0.99, 1.0), paper);
    return mix(vec3(ImpactR, ImpactG, ImpactB) * 0.08, vec3(1.0), paper);
}

// Falling into a black hole: the world shrinks to a circle of light ahead, squeezed and swirled toward its rim, with
// dark all around it. Radius in screen heights; returns how much of the light gets through.
float tunnelled(inout vec2 coord, float amount) {
    float aspect = oneTexel.y / oneTexel.x;
    vec2 p = (coord - vec2(0.5)) * vec2(aspect, 1.0);
    float r = length(p);
    float radius = mix(0.95, 0.24, amount);
    float rim = smoothstep(radius * 0.55, radius, r);
    // Toward the rim, the light from further out is crowded in and twisted round.
    float t = Time * 6.2831853;
    float squeeze = 1.0 + rim * rim * 1.6 * amount;
    float twist = rim * rim * amount * (0.9 + 0.15 * sin(t * 1.5 + r * 20.0));
    float c = cos(twist), s = sin(twist);
    p = vec2(c * p.x - s * p.y, s * p.x + c * p.y) * squeeze;
    coord = clamp(vec2(0.5) + p / vec2(aspect, 1.0), vec2(0.0), vec2(1.0));
    return 1.0 - smoothstep(radius * 0.85, radius * 1.08, r);
}

void main() {
    vec2 coord = texCoord;
    if (Warp > 0.0) coord = lensed(coord);
    float light = 1.0;
    if (Tunnel > 0.0) light = mix(1.0, tunnelled(coord, Tunnel), smoothstep(0.0, 0.35, Tunnel));
    float glint = 0.0;
    vec2 bend = vec2(0.0);
    if (RippleA > 0.0) bend += rippled(coord, RippleA, vec2(RippleAX, RippleAY), RippleARadius, RippleAWidth, RippleAPinch, glint);
    if (RippleB > 0.0) bend += rippled(coord, RippleB, vec2(RippleBX, RippleBY), RippleBRadius, RippleBWidth, RippleBPinch, glint);
    coord = clamp(coord + bend, vec2(0.0), vec2(1.0));
    if (Heat > 0.0) {
        float t = Time * 6.2831853;
        float wave = sin(coord.y * 90.0 + t * 8.0) * 0.5 + sin(coord.x * 70.0 - t * 6.0 + coord.y * 20.0) * 0.5;
        coord += vec2(wave, wave * 0.6) * Heat * 0.0035;
    }
    vec3 color = texture(DiffuseSampler, coord).rgb;
    if (glint > 0.0) {
        // The bent ring splits the light a little, like the edge of a lens.
        color.r = texture(DiffuseSampler, clamp(coord + bend * 0.15, vec2(0.0), vec2(1.0))).r;
        color.b = texture(DiffuseSampler, clamp(coord - bend * 0.15, vec2(0.0), vec2(1.0))).b;
        color += vec3(0.04, 0.036, 0.055) * min(glint, 1.0);
    }
    float luma = dot(color, vec3(0.299, 0.587, 0.114));
    color = mix(color, vec3(luma) * vec3(0.92, 0.95, 1.08), Desaturate);
    if (Whiteout > 0.0) color = whiteout(coord, color, Whiteout);
    color += vec3(FlashR, FlashG, FlashB) * Flash;
    if (Impact > 0.5) color = impactFrame(coord, luma);
    if (Tunnel > 0.0) {
        // A thin violet glow where the light gives out, and blue-shifted light falling in.
        float edge = light * (1.0 - light) * 4.0;
        color = color * vec3(1.0 - 0.12 * Tunnel, 1.0 - 0.06 * Tunnel, 1.0 + 0.1 * Tunnel) * light + vec3(0.5, 0.25, 0.85) * edge * 0.35 * Tunnel;
    }
    fragColor = vec4(min(color, vec3(1.0)), 1.0);
}
