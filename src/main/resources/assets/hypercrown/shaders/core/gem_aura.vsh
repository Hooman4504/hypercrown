#version 150

// Gem auras' vertex stage: as gem_fx's, except that the Hypercrown's blades (and the ring at their middle) are tested for
// depth as if they stood a little nearer the camera than they do (BLADE_PULL blocks), where they are drawn unchanged. They
// stand in a thin sheet just behind the wearer's back, and what is held at their side (a shield's back edge and the points
// on its rim) can reach a few pixels past them; the blades show over that, as decoration on the wearer should, while
// anything clearly in front of them (the wearer's body seen from the front) still hides them.
// u = style * 2 + the quad's own u, so the style is read back from it (style 20 is the ring's light, 21 a blade).

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 uv;
out vec4 tint;
out float viewDistance;

const float BLADE_PULL = 0.18;

void main() {
    vec4 viewPos = ModelViewMat * vec4(Position, 1.0);
    vec4 clip = ProjMat * viewPos;
    float style = floor(UV0.x * 0.5);
    float blade = step(19.5, style) * step(style, 21.5);
    float distance = length(viewPos.xyz);
    float pull = blade * min(BLADE_PULL, distance * 0.5);
    vec4 nearer = ProjMat * vec4(viewPos.xyz * ((distance - pull) / max(distance, 1e-4)), 1.0);
    // Where it is drawn stays the same; only its depth comes from the nearer point.
    clip.z = nearer.z / nearer.w * clip.w;
    gl_Position = clip;
    uv = UV0;
    tint = Color;
    viewDistance = distance;
}
