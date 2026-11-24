#version 150

// The Hypercrown's title sequence, over the whole screen. u = the time in 240ths of a second * 2 + x (0..1 across the
// screen), v = the screen's width / height in hundredths * 2 + y (0..1 down it): the quad covers the screen, so each
// pixel knows where it is and when. The colour's red is where the title stands (0..1 down the screen), its alpha how
// strong the whole is. A flash of white turns into a wash of turning rainbow, which clears from the middle out (where
// the title stands) to a rainbow rim with rays and sparks, a ring rolls out as the title finishes, and it all fades.

uniform vec4 ColorModulator;

in vec2 uv;
in vec4 tint;
in float viewDistance;

out vec4 fragColor;

const float TAU = 6.28318531;

float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}
vec3 hue(float h) { return clamp(abs(mod(h * 6.0 + vec3(0.0, 4.0, 2.0), 6.0) - 3.0) - 1.0, 0.0, 1.0); }

void main() {
    vec2 cell = floor(uv * 0.5);
    vec2 q = uv - cell * 2.0;
    float T = cell.x / 240.0;
    float aspect = cell.y / 100.0;
    float titleY = tint.r;
    vec2 p = vec2((q.x - 0.5) * aspect, q.y - titleY);
    float r = length(p);
    float ang = atan(p.y, p.x);

    // The flash: white, at once, gone within the first second.
    float flash = smoothstep(0.0, 0.06, T) * (1.0 - smoothstep(0.1, 0.85, T));
    // The wash: a turning wheel of colour over everything, clearing from the middle out after a second.
    // (It stops short of the screen's edges: a rim of colour stays there, fading slowly.)
    float clear = clamp((T - 0.9) * 0.85, 0.0, 0.72);
    float rim = smoothstep(clear - 0.25, clear + 0.35, r + 0.08 * noise(vec2(ang * 3.0, T * 2.0)));
    float wash = smoothstep(0.02, 0.25, T) * mix(1.0, rim * 0.75, smoothstep(0.85, 1.2, T)) * (1.0 - 0.6 * smoothstep(2.2, 3.9, T));
    float h = ang / TAU + r * 0.55 - T * 0.32;
    vec3 rainbow = hue(h);
    // Rays from the title, turning.
    float rays = pow(0.5 + 0.5 * cos(ang * 14.0 + T * 1.6 - r * 3.0), 8.0) * smoothstep(0.05, 0.4, r);
    rays *= smoothstep(0.3, 0.9, T) * (1.0 - smoothstep(3.2, 4.4, T));
    // Sparks: a field of tiny stars twinkling.
    vec2 g = (q * vec2(aspect, 1.0)) * 46.0;
    vec2 gc = floor(g);
    float sh = hash(gc);
    float spark = step(0.965, sh) * pow(0.5 + 0.5 * sin(T * 9.0 + sh * 60.0), 10.0) * (1.0 - smoothstep(0.08, 0.45, length(fract(g) - 0.5)));
    spark *= smoothstep(0.2, 0.6, T);
    // A ring rolling out as the title finishes.
    float ringR = (T - 1.55) * 0.95;
    float ring = T > 1.55 ? exp(-pow((r - ringR) * 38.0, 2.0)) * (1.0 - smoothstep(1.55, 2.8, T)) : 0.0;
    // A streak of light behind the title.
    float streak = exp(-abs(p.y) * 55.0) * exp(-abs(p.x) * 1.6) * smoothstep(0.5, 1.0, T) * (1.0 - smoothstep(3.0, 4.6, T));

    vec3 color = rainbow * (0.55 + 0.45 * rays);
    float alpha = wash * (0.62 + 0.3 * rays);
    color = mix(color, vec3(1.0), clamp(flash * 1.2, 0.0, 1.0));
    alpha = max(alpha, flash * 0.97);
    color += vec3(1.0) * spark * 1.5 + hue(T * 0.4 + ang / TAU) * ring * 1.2 + vec3(1.0, 0.95, 0.85) * streak;
    alpha = max(alpha, max(spark, max(ring * 0.9, streak * 0.85)));
    // Darker at the very edges, as a frame.
    float vignette = smoothstep(0.55, 1.15, length(vec2((q.x - 0.5) * aspect, q.y - 0.5)) / max(aspect * 0.5, 0.5));
    color *= 1.0 - 0.25 * vignette;

    alpha *= tint.a;
    if (alpha < 0.003) discard;
    fragColor = vec4(min(color, vec3(1.0)), clamp(alpha, 0.0, 1.0)) * ColorModulator;
}
