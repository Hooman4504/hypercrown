#version 150

// Gem auras: every shape an aura makes of light, picked quad by quad. u = style * 2 + the quad's own u (0..1) and
// v = seed * 2 + its own v (0..1), so each quad carries what it is; the vertex colour is its tint. For styles that add
// light the vertex alpha is its strength (0.5 is full, 1 twice as bright); from style 32 the quad is alpha blended (smoke,
// shadow, snow) and the alpha is how opaque it is. Shapes are drawn with smoothed edges a pixel wide, so they stay crisp
// up close and neither shimmer nor vanish far off.

uniform float GameTime;
uniform vec4 ColorModulator;

in vec2 uv;
in vec4 tint;
in float viewDistance;

out vec4 fragColor;

const float PI = 3.14159265;
const float TAU = 6.28318531;

float t;    // seconds
vec2 L;     // the quad's own coordinates, 0..1
float S;    // its seed
vec2 FW;    // how far L moves across a pixel

float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
vec2 hash2(vec2 p) { return fract(sin(vec2(dot(p, vec2(127.1, 311.7)), dot(p, vec2(269.5, 183.3)))) * 43758.5453); }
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
// Noise that repeats every `period` along x: for bands wrapped about the body, which then close without a seam.
float pnoise(vec2 p, float period) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float x0 = mod(i.x, period), x1 = mod(i.x + 1.0, period);
    return mix(mix(hash(vec2(x0, i.y)), hash(vec2(x1, i.y)), f.x), mix(hash(vec2(x0, i.y + 1.0)), hash(vec2(x1, i.y + 1.0)), f.x), f.y);
}
float pfbm(vec2 p, float period) {
    float sum = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 4; i++) { sum += pnoise(p, period) * amp; p = p * 2.0 + vec2(0.0, 5.3); period *= 2.0; amp *= 0.5; }
    return sum;
}
// A line `w` wide either side, at distance `d` from it, smoothed over `px` (a pixel, in the same units).
// (A line thinner than a pixel is drawn a pixel wide and dimmer, so it fades with distance rather than breaking up.)
float line(float d, float w, float px) {
    px = max(px, 1e-5);
    float cover = min(1.0, w / px);
    float halfWidth = max(w, px * 0.5);
    return cover * (1.0 - smoothstep(halfWidth - px * 0.5, halfWidth + px * 0.5, d));
}
// The size of a pixel on a face whose coordinates run -1..1 over the quad.
float facePx() { return max(FW.x, FW.y) * 2.0; }

// A rune in a cell of a ring: a stem and a few strokes picked by its hash. g is 0..1 across the cell, size the cell's
// size in face units, w the strokes' half width.
float rune(vec2 g, vec2 size, float id, float w, float px) {
    vec2 p = (g - 0.5) * size;
    vec2 hs = size * 0.5 * vec2(0.5, 0.72);
    float h = hash(vec2(id, S * 7.0 + 3.0));
    float h2 = hash(vec2(id * 1.7 + 11.0, S + 5.0));
    float inY = step(abs(p.y), hs.y), inX = step(abs(p.x), hs.x);
    // Ternaries stand alone in this file: Veil re-prints core shaders without the brackets around one.
    float offsetX = h2 > 0.8 ? hs.x * 0.6 : 0.0;
    float k = line(abs(p.x - offsetX), w, px) * inY;
    if (h > 0.45) k = max(k, line(abs(p.y - hs.y), w, px) * inX);
    if (fract(h * 7.0) > 0.55) k = max(k, line(abs(p.y + hs.y), w, px) * inX);
    if (h2 > 0.5) k = max(k, line(abs(p.x * hs.y - p.y * hs.x) / length(hs), w, px) * inY * inX);
    if (fract(h2 * 5.0) > 0.6) k = max(k, line(abs(p.x * hs.y + p.y * hs.x) / length(hs), w, px) * inY * inX);
    if (fract(h * 13.0) > 0.72) k = max(k, line(abs(length(p - vec2(0.0, hs.y * 0.25)) - hs.x * 0.55), w, px));
    return k;
}

// 0: a soft mote of light, twinkling.
vec4 mote() {
    vec2 q = L * 2.0 - 1.0;
    float r2 = dot(q, q);
    float I = (exp(-r2 * 6.0) * 0.7 + exp(-r2 * 28.0) * 1.1) * (1.0 - smoothstep(0.55, 1.0, r2));
    I *= 0.75 + 0.25 * sin(t * 7.0 + S * 2.39);
    return vec4(mix(tint.rgb, vec3(1.0), exp(-r2 * 22.0) * 0.75), I);
}

// 1: a star: a white heart and four long spikes (eight for odd seeds), breathing.
vec4 star() {
    vec2 q = L * 2.0 - 1.0;
    float r = length(q);
    float breathe = 0.82 + 0.18 * sin(t * 5.0 + S * 1.7);
    vec2 a = abs(q);
    float spikes = exp(-a.x * 30.0) * pow(max(0.0, 1.0 - a.y / breathe), 3.0) + exp(-a.y * 30.0) * pow(max(0.0, 1.0 - a.x / breathe), 3.0);
    if (mod(S, 2.0) > 0.5) {
        vec2 d = abs(vec2(q.x + q.y, q.x - q.y)) * 0.7071;
        spikes += (exp(-d.x * 34.0) * pow(max(0.0, 1.0 - d.y * 1.7), 4.0) + exp(-d.y * 34.0) * pow(max(0.0, 1.0 - d.x * 1.7), 4.0)) * 0.5;
    }
    float core = exp(-r * r * 40.0);
    float halo = exp(-r * r * 7.0) * 0.3;
    float I = core * 1.5 + spikes * 0.9 + halo;
    return vec4(mix(tint.rgb, vec3(1.0), clamp(core * 1.2 + spikes * 0.4, 0.0, 1.0) * 0.85), I);
}

// 2: lightning: a hard white core fraying and flickering in its glow. u runs along the bolt, v across it.
vec4 arc() {
    float wob = (noise(vec2(L.x * 9.0 + S * 3.7, t * 14.0)) - 0.5) * 0.4;
    float a = abs(L.y * 2.0 - 1.0 + wob);
    float core = 1.0 - smoothstep(0.1, 0.24, a);
    float glow = exp(-a * a * 6.0);
    float flicker = 0.72 + 0.28 * noise(vec2(t * 30.0, S + L.x * 4.0));
    float ends = smoothstep(0.0, 0.03, L.x) * (1.0 - smoothstep(0.88, 1.0, L.x));
    return vec4(mix(tint.rgb, vec3(1.0), core * 0.85), (core * 1.7 + glow * 0.6) * flicker * ends);
}

// 3: a streak trailing from its head (u 0) to its tail (u 1), thinning and fading, its light running back along it.
vec4 trail() {
    float w = mix(1.0, 0.2, L.x);
    float m = abs(L.y * 2.0 - 1.0) / w;
    float body = exp(-m * m * 3.5) * (1.0 - smoothstep(0.8, 1.0, m));
    float run = 0.65 + 0.45 * noise(vec2(L.x * 9.0 - t * 5.0 + S * 4.1, L.y * 3.0));
    float I = body * pow(1.0 - L.x, 1.4) * run * smoothstep(0.0, 0.04, L.x);
    return vec4(mix(tint.rgb, vec3(1.0), exp(-m * m * 14.0) * (1.0 - L.x) * 0.8), I);
}

// 4: flames licking up a band about the body: u runs around it, v up it.
vec4 flame() {
    float P = 9.0;
    float n = pfbm(vec2(L.x * P, L.y * 2.4 - t * 1.7 + S), P);
    float n2 = pnoise(vec2(L.x * P * 3.0, L.y * 5.0 - t * 3.1), P * 3.0);
    // Tongues stand where these columns are high and the flames sink low between them, so it is no even wall.
    float tongues = pnoise(vec2(L.x * P * 2.0, t * 0.7 + S), P * 2.0);
    float shape = (1.0 - L.y) * (0.75 + 0.8 * tongues) - n * 0.9 - n2 * 0.3 + 0.05;
    float I = smoothstep(0.0, 0.3, shape) * smoothstep(0.0, 0.18, L.y);
    vec3 hot = mix(tint.rgb, vec3(1.0, 0.92, 0.7), 0.75);
    vec3 color = mix(tint.rgb * 0.9, hot, smoothstep(0.25, 0.8, shape));
    return vec4(color, I * (0.55 + 0.5 * smoothstep(0.2, 0.7, shape)));
}

// 5: a circle of runes on the ground: three rings, runes between the outer two, fine ticks within, a light running round.
vec4 runeCircle() {
    vec2 q = L * 2.0 - 1.0;
    float r = length(q);
    if (r > 1.0) return vec4(0.0);
    float px = facePx();
    float ang = atan(q.y, q.x);
    float k = line(abs(r - 0.95), 0.012, px) + line(abs(r - 0.79), 0.008, px) + 0.6 * line(abs(r - 0.6), 0.006, px);
    float N = 20.0;
    float ca = (ang / TAU + 0.5) * N;
    vec2 g = vec2(fract(ca), (r - 0.81) / 0.12);
    if (g.y > 0.0 && g.y < 1.0) k += rune(g, vec2(TAU * r / N, 0.12), floor(ca), 0.007, px);
    k += 0.55 * line(abs(fract(ca * 3.0) - 0.5) * TAU * r / (N * 3.0), 0.004, px) * step(0.63, r) * step(r, 0.76);
    float run = 0.5 + 0.5 * pow(0.5 + 0.5 * sin(ang - t * 1.8 + S), 3.0);
    float halo = exp(-pow((r - 0.87) / 0.1, 2.0)) * 0.12;
    return vec4(mix(tint.rgb, vec3(1.0), clamp(k, 0.0, 1.0) * 0.35), (k + halo) * run);
}

// 6: frost spreading over the ground: crystal veins thickest in a ring, spikes of ice standing out of it, glints.
vec4 frost() {
    vec2 q = L * 2.0 - 1.0;
    float r = length(q);
    if (r > 1.0) return vec4(0.0);
    float px = facePx();
    float veins = 0.0;
    float amp = 1.0;
    vec2 p = q * 4.0 + vec2(S * 3.1, S * 1.7);
    for (int i = 0; i < 3; i++) {
        veins += pow(1.0 - abs(noise(p) * 2.0 - 1.0), 14.0) * amp;
        p = p * 2.1 + 3.3;
        amp *= 0.6;
    }
    float band = smoothstep(0.2, 0.62, r) * (1.0 - smoothstep(0.82, 1.0, r));
    float ang = atan(q.y, q.x);
    float N = 18.0;
    float ca = (ang / TAU + 0.5) * N;
    float id = floor(ca);
    float len = 0.2 + 0.22 * hash(vec2(id, S));
    float along = (r - 0.55) / len;
    float spike = line(abs(fract(ca) - 0.5) * TAU * r / N, 0.016 * max(0.0, 1.0 - along), px) * step(0.0, along) * step(along, 1.0);
    vec2 cell = floor(q * 30.0);
    float g = hash(cell + S);
    float glint = step(0.975, g) * (0.5 + 0.5 * sin(t * 4.0 + g * 50.0)) * band;
    float I = veins * band * 0.7 + spike * 0.9 + glint * 1.2 + 0.07 * band;
    return vec4(mix(tint.rgb, vec3(1.0), clamp(spike + glint, 0.0, 1.0) * 0.6), I);
}

// 7: glowing cracks across the ground: the edges of cells, a pulse running out along them.
vec4 cracks() {
    vec2 q = L * 2.0 - 1.0;
    float r = length(q);
    if (r > 1.0) return vec4(0.0);
    float scale = 4.5;
    vec2 p = q * scale + S * 5.0;
    vec2 ip = floor(p), fp = fract(p);
    float d1 = 8.0, d2 = 8.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 o = vec2(float(x), float(y));
            float d = length(o + hash2(ip + o) * 0.9 + 0.05 - fp);
            if (d < d1) { d2 = d1; d1 = d; } else if (d < d2) { d2 = d; }
        }
    }
    float edge = (d2 - d1) * 0.5;
    float crack = line(edge, 0.035, facePx() * scale);
    float glow = exp(-edge * 14.0) * 0.3;
    float mask = (1.0 - smoothstep(0.55, 1.0, r)) * smoothstep(0.12, 0.3, r);
    float pulse = 0.45 + 0.55 * pow(0.5 + 0.5 * sin(r * 10.0 - t * 2.6), 2.0);
    return vec4(mix(tint.rgb, vec3(1.0), crack * 0.4), (crack + glow) * mask * pulse);
}

// 8: the void turning in on itself: spiral arms wound tight toward a dark heart.
vec4 vortex() {
    vec2 q = L * 2.0 - 1.0;
    float r = length(q);
    if (r > 1.0) return vec4(0.0);
    float ang = atan(q.y, q.x);
    float arms = pow(0.5 + 0.5 * sin(ang * 3.0 + log(r + 0.03) * 5.0 + t * 2.2), 4.0);
    float n = fbm(q * 3.0 + vec2(t * 0.2, S));
    float I = arms * (0.5 + 0.7 * n) * (1.0 - smoothstep(0.45, 1.0, r)) * smoothstep(0.08, 0.3, r);
    float rim = line(abs(r - 0.93), 0.01, facePx()) * (0.4 + 0.6 * n);
    return vec4(mix(tint.rgb, vec3(1.0), arms * 0.2), I + rim * 0.6);
}

// 9: a sunburst: long rays and short about a ring of gold, flickering, their tips shifting through an opal's colours.
vec4 sunburst() {
    vec2 q = L * 2.0 - 1.0;
    float r = length(q);
    if (r > 1.0) return vec4(0.0);
    float px = facePx();
    float ang = atan(q.y, q.x);
    float N = 16.0;
    float ca = (ang / TAU + 0.5) * N;
    float id = floor(ca);
    float d = abs(fract(ca) - 0.5) * TAU * r / N;
    bool big = mod(id, 2.0) < 0.5;
    float reach = big ? 0.95 : 0.7;
    float halfWidth = big ? 0.034 : 0.024;
    float len = reach * (0.88 + 0.12 * noise(vec2(id * 3.0, t * 1.5)));
    float hw = halfWidth * (1.0 - smoothstep(0.3, len, r) * 0.75);
    float within = smoothstep(0.33, 0.38, r) * (1.0 - smoothstep(len - 0.1, len, r));
    float ray = line(d, hw, px) * within;
    float rayGlow = exp(-d * d / (hw * hw * 10.0)) * 0.3 * within;
    float ring = line(abs(r - 0.33), 0.022, px);
    float corona = exp(-pow((r - 0.33) / 0.12, 2.0)) * 0.3 + exp(-r * r * 9.0) * 0.2;
    vec3 opal = 0.68 + 0.32 * cos(TAU * (vec3(0.0, 0.33, 0.67) + ang / TAU * 2.0 + t * 0.08));
    vec3 color = mix(tint.rgb, vec3(1.0, 0.93, 0.7), ray * 0.35);
    color = mix(color, opal, smoothstep(len * 0.55, len, r) * 0.85);
    color = mix(color, vec3(0.96, 0.7, 0.2), ring * 0.7);
    return vec4(color, ray * 1.2 + rayGlow + ring * 0.9 + corona);
}

// 10: a patch of night sky: soft nebula, small stars twinkling in it.
vec4 nebula() {
    vec2 q = L * 2.0 - 1.0;
    float env = 1.0 - smoothstep(0.3, 1.0, length(q));
    float c1 = fbm(q * 2.0 + vec2(t * 0.04, S * 1.3));
    float c2 = fbm(q * 4.3 - vec2(t * 0.03, 0.0) + 7.0);
    float neb = pow(c1, 2.2) * 1.5 + pow(c2, 3.0) * 0.6;
    vec3 color = mix(tint.rgb * 0.6, mix(tint.rgb, vec3(0.7, 0.75, 1.0), 0.45), c2);
    vec2 cell = q * 8.0 + S;
    vec2 id = floor(cell);
    vec2 f = fract(cell) - 0.5;
    vec2 h = hash2(id);
    float star = 0.0;
    if (h.x > 0.7) {
        vec2 o = (hash2(id + 31.0) - 0.5) * 0.6;
        float dd = length(f - o);
        star = exp(-dd * dd * 140.0) * (0.55 + 0.45 * sin(t * (2.0 + h.y * 4.0) + h.x * 40.0));
    }
    return vec4(mix(color, vec3(1.0), clamp(star, 0.0, 1.0)), (neb * 0.5 + star * 1.6) * env);
}

// 11: a clock's face: a faint disc of glass engraved with fine waves, spokes from the hub like the works behind it.
vec4 clockFace() {
    vec2 q = L * 2.0 - 1.0;
    float r = length(q);
    if (r > 1.0) return vec4(0.0);
    float px = facePx();
    float ang = atan(q.y, q.x);
    float waves = line(abs(fract(r * 16.0 + 0.3 * sin(ang * 12.0)) - 0.5) / 16.0, 0.0022, px) * 0.32 * smoothstep(0.15, 0.3, r);
    float spokes = line(abs(fract((ang / TAU + 0.5) * 6.0) - 0.5) * TAU * r / 6.0, 0.006, px) * smoothstep(0.1, 0.16, r) * (1.0 - smoothstep(0.62, 0.68, r));
    float glass = 0.05 + 0.06 * smoothstep(0.4, 1.0, r);
    return vec4(tint.rgb, (glass + waves + spokes * 0.5) * (1.0 - smoothstep(0.9, 1.0, r)));
}

// 12: a clock's outer ring and its minute ticks (they turn with the quad).
vec4 clockRing() {
    vec2 q = L * 2.0 - 1.0;
    float r = length(q);
    if (r > 1.0) return vec4(0.0);
    float px = facePx();
    float ang = atan(q.y, q.x);
    float ring = line(abs(r - 0.965), 0.014, px) + 0.8 * line(abs(r - 0.905), 0.006, px);
    float m = ang / TAU * 60.0;
    float k = floor(m + 0.5);
    float d = abs(m - k) * TAU * r / 60.0;
    bool major = abs(mod(k, 5.0)) < 0.5;
    float tick = line(d, major ? 0.006 : 0.0035, px) * step(major ? 0.875 : 0.915, r) * step(r, 0.95);
    float halo = exp(-pow((r - 0.94) / 0.05, 2.0)) * 0.22;
    return vec4(mix(tint.rgb, vec3(1.0), 0.6), ring * 1.2 + tick + halo);
}

// 13: a ring of runes (it turns the other way).
vec4 clockRunes() {
    vec2 q = L * 2.0 - 1.0;
    float r = length(q);
    if (r > 1.0) return vec4(0.0);
    float px = facePx();
    float ang = atan(q.y, q.x);
    float N = 36.0;
    float ca = (ang / TAU + 0.5) * N;
    vec2 g = vec2(fract(ca), (r - 0.855) / 0.09);
    float k = 0.0;
    if (g.y > 0.0 && g.y < 1.0) k = rune(g, vec2(TAU * r / N, 0.09), floor(ca), 0.0055, px);
    k += 0.55 * line(abs(r - 0.835), 0.004, px) + 0.55 * line(abs(r - 0.965), 0.004, px);
    return vec4(tint.rgb, k);
}

// 14: a clock's hours: an inner ring, twelve marks standing out from it, the quarters long and gold with a diamond within.
vec4 clockHours() {
    vec2 q = L * 2.0 - 1.0;
    float r = length(q);
    if (r > 1.0) return vec4(0.0);
    float px = facePx();
    float ang = atan(q.y, q.x);
    float m = ang / TAU * 12.0;
    float k = floor(m + 0.5);
    float d = abs(m - k) * TAU * r / 12.0;
    bool quarter = abs(mod(k, 3.0)) < 0.5;
    float mark = line(d, quarter ? 0.02 : 0.011, px) * step(quarter ? 0.74 : 0.77, r) * step(r, 0.89);
    float diamond = 0.0;
    if (quarter) {
        vec2 radial = vec2(cos(k * TAU / 12.0), sin(k * TAU / 12.0));
        vec2 dp = q - radial * 0.655;
        float dist = abs(dot(dp, radial)) * 0.8 + abs(dot(dp, vec2(-radial.y, radial.x))) * 1.4 - 0.035;
        diamond = 1.0 - smoothstep(-px, px, dist);
    }
    float ring = line(abs(r - 0.72), 0.01, px);
    float gold = quarter ? max(mark, diamond) : 0.0;
    vec3 color = mix(mix(tint.rgb, vec3(1.0), 0.5), vec3(0.95, 0.77, 0.33), gold);
    return vec4(color, ring * 1.1 + mark * 1.15 + diamond * 1.1);
}

// 15: a clock's hand along v (its tail at 0, its point at 1): a slim blade with a round counterweight, white down its middle.
vec4 hand() {
    float x = abs(L.x * 2.0 - 1.0);
    float y = L.y;
    float px = max(FW.x * 2.0, 1e-5);
    float w = 0.42 * pow(max(0.0, 1.0 - y), 0.55);
    w = max(w, 0.62 * (1.0 - smoothstep(0.035, 0.075, abs(y - 0.08))));
    float d = x - w;
    float body = 1.0 - smoothstep(-px, px, d);
    float core = 1.0 - smoothstep(0.0, 0.4, x / max(w, 0.001));
    float glow = exp(-max(d, 0.0) * max(d, 0.0) * 25.0) * 0.4 * (1.0 - body);
    float ends = smoothstep(0.0, 0.02, y) * (1.0 - smoothstep(0.98, 1.0, y));
    return vec4(mix(tint.rgb, vec3(1.0), core * body * 0.6), (body * (0.9 + 0.5 * core) + glow) * ends);
}

// 16: wind whirling about the body: u around it, v up it; streaks run slantwise, broken into gusts.
vec4 wind() {
    float P = 5.0;
    float s = (L.x * P + L.y * 1.4 - t * 2.2) * 2.0;
    float f = abs(fract(s) - 0.5);
    float gust = pnoise(vec2(L.x * P * 2.0 - t * 3.0, L.y * 3.0 + floor(s) * 1.7), P * 2.0);
    float px = length(FW * vec2(2.0 * P, 2.8));
    float streak = line(f, 0.075, px);
    float edges = sin(clamp(L.y, 0.0, 1.0) * PI);
    float I = (streak * smoothstep(0.35, 0.75, gust) * 1.1 + 0.08 * gust) * edges;
    return vec4(mix(tint.rgb, vec3(1.0), streak * 0.6), I);
}

// 17: an aura standing up behind the body from the viewer's side, its edge stirring after the gem's nature: seed 0 flames,
// 1 static, 2 mist, 3 radiance.
vec4 aura() {
    vec2 q = L * 2.0 - 1.0;
    float kind = floor(S + 0.5);
    float speed = kind < 0.5 ? 2.4 : kind < 1.5 ? 1.2 : kind < 2.5 ? 0.45 : 0.7;
    float n = fbm(vec2(q.x * 3.0 + S * 7.0, q.y * 2.0 - t * speed));
    float lift = kind < 0.5 ? 0.95 : 0.45;
    float e = q.x * q.x * 2.6 + q.y * q.y * 1.25 - n * lift * smoothstep(-0.6, 0.8, q.y);
    float I = exp(-e * 2.3) * (0.5 + 0.65 * n);
    if (kind > 0.5 && kind < 1.5) {
        I *= 0.65 + 0.55 * step(0.45, noise(vec2(t * 16.0, S)));
        float filament = line(abs(noise(q * vec2(5.0, 3.0) + vec2(0.0, t * 3.0)) - 0.5), 0.025, max(FW.x, FW.y) * 8.0);
        I += filament * exp(-e * 1.6) * 0.5 * step(0.6, noise(vec2(t * 9.0, q.y * 2.0)));
    }
    if (kind > 2.5) I *= 0.8 + 0.3 * pow(0.5 + 0.5 * sin(atan(q.y, q.x) * 9.0 + t * 0.8), 6.0);
    I *= (1.0 - smoothstep(0.82, 1.0, abs(q.x))) * (1.0 - smoothstep(0.82, 1.0, abs(q.y)));
    return vec4(mix(tint.rgb, vec3(1.0), exp(-e * 6.0) * 0.35), I * 0.85);
}

// 18: a thread of light, even along its length (the lines of a constellation): soft edges, a slow shimmer.
vec4 thread() {
    float a = abs(L.y * 2.0 - 1.0);
    float core = 1.0 - smoothstep(0.12, 0.35, a);
    float glow = exp(-a * a * 5.0) * 0.4;
    float shimmer = 0.75 + 0.25 * sin(L.x * 12.0 - t * 2.0 + S);
    return vec4(mix(tint.rgb, vec3(1.0), core * 0.5), (core * 0.9 + glow) * shimmer);
}

// 19: a ring of light running out across the ground (the quad grows): a bright front, a fading wake within.
vec4 pulse() {
    vec2 q = L * 2.0 - 1.0;
    float r = length(q);
    if (r > 1.0) return vec4(0.0);
    float front = exp(-pow((r - 0.92) / 0.035, 2.0));
    float wake = smoothstep(0.4, 0.92, r) * (1.0 - smoothstep(0.92, 0.97, r)) * 0.25;
    float n = noise(q * 7.0 + vec2(t * 2.0, S));
    return vec4(mix(tint.rgb, vec3(1.0), front * 0.5), (front * 1.3 + wake) * (0.65 + 0.55 * n));
}

// 20: a band of light, its glow running along it (rings, streaks), fading at its ends; odd seeds break it into pieces.
// A blade of light: a long crystal cut to a point at both ends, widest a third of the way out, with a brighter spot
// toward its tip. Each face is a quad: u from the ridge down the blade's middle (0) to its edge (1), v along the face.
// The seed says which half of the blade the face is (bit 0: the root to the widest point, or on to the tip) and how lit
// it is (bits 1 to 3, the facets catching the light differently, so it reads as cut), and the rest is the blade's own.
const float BLADE_WIDEST = 0.34;
vec4 blade() {
    float outer = mod(S, 2.0);
    float lit = floor(mod(S, 16.0) * 0.5) / 7.0;
    float own = floor(S / 16.0);
    float along = outer < 0.5 ? L.y * BLADE_WIDEST : BLADE_WIDEST + L.y * (1.0 - BLADE_WIDEST);
    float ridge = line(L.x, 0.035, FW.x);
    float edge = line(1.0 - L.x, 0.05, FW.x);
    float spot = exp(-pow((along - 0.76) / 0.07, 2.0));
    // A glint running out along it now and then.
    float at = fract(t * 0.21 + own * 0.29) * 1.8 - 0.4;
    float sweep = exp(-pow((along - at) / 0.05, 2.0));
    float tips = smoothstep(0.9, 1.0, along) + (1.0 - smoothstep(0.0, 0.06, along)) * 0.5;
    float body = 0.2 + 0.55 * lit;
    float I = body + ridge * 0.5 + edge * 0.85 + spot * (1.35 + 0.3 * sin(t * 3.1 + own * 1.7)) + sweep * 0.55 + tips * 0.5;
    vec3 col = mix(tint.rgb, vec3(1.0), clamp(edge * 0.4 + spot * 0.75 + sweep * 0.35 + tips * 0.3, 0.0, 0.9));
    return vec4(col, I * 0.7);
}
vec4 energy() {
    float a = abs(L.y * 2.0 - 1.0);
    float core = exp(-a * a * 18.0);
    float halo = exp(-a * a * 3.0);
    float flow = noise(vec2(L.x * 14.0 - t * 3.0 + S * 3.0, L.y * 2.0)) * 0.6 + noise(vec2(L.x * 40.0 + t * 4.0, S)) * 0.4;
    float ends = smoothstep(0.0, 0.08, L.x) * (1.0 - smoothstep(0.92, 1.0, L.x));
    if (mod(S, 2.0) > 0.5) ends *= smoothstep(0.25, 0.45, noise(vec2(L.x * 9.0 + S, t * 0.3)));
    return vec4(mix(tint.rgb, vec3(1.0), core * 0.6), (core * 1.1 + halo * (0.25 + 0.6 * flow)) * ends);
}

// 32: a puff of smoke, billowing (dark tints read as smoke, pale ones as mist).
vec4 puff() {
    vec2 q = L * 2.0 - 1.0;
    float r = length(q);
    float n = fbm(q * 2.2 + vec2(S * 3.1, t * 0.3 + S));
    float a = 1.0 - smoothstep(0.25, 1.0, r + (n - 0.5) * 0.7);
    return vec4(tint.rgb * (0.75 + 0.5 * n), a * 0.9);
}

// 33: smoke rising in a ribbon (u up along it, v across): billows climbing, ragged at the edges, thinning to its top.
vec4 smoke() {
    float across = abs(L.y * 2.0 - 1.0);
    float n = fbm(vec2(L.x * 3.0 - t * 0.9 + S * 2.0, L.y * 2.0 + S));
    float a = (1.0 - smoothstep(0.3, 1.0, across + (n - 0.5) * 0.9)) * (1.0 - smoothstep(0.55, 1.0, L.x)) * smoothstep(0.0, 0.08, L.x);
    return vec4(tint.rgb * (0.7 + 0.6 * n), a * smoothstep(0.25, 0.6, n + 0.2));
}

// 34: a pool of shadow on the ground: dark at its heart, its edge creeping.
vec4 pool() {
    vec2 q = L * 2.0 - 1.0;
    float r = length(q);
    float n = fbm(q * 2.5 + vec2(t * 0.15, -t * 0.1) + S);
    float edge = 0.78 + (n - 0.5) * 0.45;
    float a = 1.0 - smoothstep(edge - 0.25, edge, r);
    return vec4(tint.rgb * (0.8 + 0.5 * n), a * 0.88);
}

// 35: a dark aura behind the body from the viewer's side: smoke rising off its outline.
vec4 darkAura() {
    vec2 q = L * 2.0 - 1.0;
    float n = fbm(vec2(q.x * 3.0 + S * 5.0, q.y * 2.0 - t * 0.9));
    float e = q.x * q.x * 2.6 + q.y * q.y * 1.25 - n * 0.85 * smoothstep(-0.6, 0.9, q.y);
    float a = exp(-e * 2.3) * smoothstep(0.25, 0.65, n + 0.2);
    a *= (1.0 - smoothstep(0.82, 1.0, abs(q.x))) * (1.0 - smoothstep(0.82, 1.0, abs(q.y)));
    return vec4(tint.rgb * (0.7 + 0.6 * n), a * 0.8);
}

// 36: a snowflake: six crisp arms, each with two pairs of branches, about a small bright heart.
vec4 flake() {
    vec2 q = L * 2.0 - 1.0;
    float r = length(q);
    if (r > 1.0) return vec4(0.0);
    float px = facePx();
    float a = mod(atan(q.y, q.x), PI / 3.0) - PI / 6.0;
    vec2 p = r * vec2(cos(a), abs(sin(a)));
    float k = line(p.y, 0.045 * (1.0 - r * 0.5), px) * step(p.x, 0.92);
    vec2 dir = vec2(0.5, 0.866);
    for (int i = 0; i < 2; i++) {
        float x0 = i == 0 ? 0.42 : 0.66;
        float len = i == 0 ? 0.27 : 0.17;
        vec2 rel = p - vec2(x0, 0.0);
        float along = dot(rel, dir);
        float across = abs(rel.x * dir.y - rel.y * dir.x);
        k = max(k, line(across, 0.034, px) * step(0.0, along) * step(along, len));
    }
    k = max(k, line(abs(r - 0.16), 0.03, px));
    return vec4(mix(tint.rgb, vec3(1.0), 0.55), k * (1.0 - smoothstep(0.92, 1.0, r)));
}

void main() {
    t = GameTime * 1200.0;
    vec2 cell = floor(uv * 0.5);
    L = uv - cell * 2.0;
    S = cell.y;
    FW = fwidth(uv);
    float style = cell.x;
    vec4 shape;
    if (style < 0.5) shape = mote();
    else if (style < 1.5) shape = star();
    else if (style < 2.5) shape = arc();
    else if (style < 3.5) shape = trail();
    else if (style < 4.5) shape = flame();
    else if (style < 5.5) shape = runeCircle();
    else if (style < 6.5) shape = frost();
    else if (style < 7.5) shape = cracks();
    else if (style < 8.5) shape = vortex();
    else if (style < 9.5) shape = sunburst();
    else if (style < 10.5) shape = nebula();
    else if (style < 11.5) shape = clockFace();
    else if (style < 12.5) shape = clockRing();
    else if (style < 13.5) shape = clockRunes();
    else if (style < 14.5) shape = clockHours();
    else if (style < 15.5) shape = hand();
    else if (style < 16.5) shape = wind();
    else if (style < 17.5) shape = aura();
    else if (style < 18.5) shape = thread();
    else if (style < 19.5) shape = pulse();
    else if (style < 20.5) shape = energy();
    else if (style < 21.5) shape = blade();
    else if (style < 32.5) shape = puff();
    else if (style < 33.5) shape = smoke();
    else if (style < 34.5) shape = pool();
    else if (style < 35.5) shape = darkAura();
    else shape = flake();
    float fade = 1.0 - smoothstep(120.0, 200.0, viewDistance);
    if (style > 31.5) {
        float a = clamp(shape.a * tint.a * fade, 0.0, 0.95);
        if (a < 0.004) discard;
        fragColor = vec4(shape.rgb, a) * ColorModulator;
    } else {
        float intensity = shape.a * tint.a * 2.0 * fade;
        if (intensity < 0.003) discard;
        fragColor = vec4(min(shape.rgb * intensity, vec3(4.0)), 1.0) * ColorModulator;
    }
}
