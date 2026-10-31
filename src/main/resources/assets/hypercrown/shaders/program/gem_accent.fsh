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

out vec4 fragColor;

void main() {
    vec2 coord = texCoord;
    if (Heat > 0.0) {
        float t = Time * 6.2831853;
        float wave = sin(coord.y * 90.0 + t * 8.0) * 0.5 + sin(coord.x * 70.0 - t * 6.0 + coord.y * 20.0) * 0.5;
        coord += vec2(wave, wave * 0.6) * Heat * 0.0035;
    }
    vec3 color = texture(DiffuseSampler, coord).rgb;
    float luma = dot(color, vec3(0.299, 0.587, 0.114));
    color = mix(color, vec3(luma) * vec3(0.92, 0.95, 1.08), Desaturate);
    color += vec3(FlashR, FlashG, FlashB) * Flash;
    fragColor = vec4(min(color, vec3(1.0)), 1.0);
}
