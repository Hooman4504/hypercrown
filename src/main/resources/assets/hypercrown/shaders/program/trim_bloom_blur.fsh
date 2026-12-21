#version 150

// The glow around neon armor trims: one direction of a soft gaussian blur of the trims drawn alone. Run across, then
// down; the result is added onto the screen. A tight core and a wide halo are mixed, so a thin trim line reads as a lit
// tube rather than a smudge.

uniform sampler2D DiffuseSampler;
uniform float Gain;

in vec2 texCoord;
in vec2 sampleStep;

out vec4 fragColor;

vec3 blur(float sigma, float spacing) {
    vec3 sum = vec3(0.0);
    float weights = 0.0;
    for (int i = -12; i <= 12; i++) {
        float x = float(i);
        float w = exp(-0.5 * x * x / (sigma * sigma));
        sum += texture(DiffuseSampler, texCoord + sampleStep * x * spacing).rgb * w;
        weights += w;
    }
    return sum / weights;
}

void main() {
    vec3 core = blur(2.5, 1.0);
    vec3 halo = blur(5.0, 2.0);
    fragColor = vec4((core * 0.55 + halo * 0.75) * Gain, 1.0);
}
