#version 150

// Shared vertex stage for Hypercrown gem effects. Geometry is built camera-relative on the CPU; UV carries
// effect-local coordinates (u along the shape, v across it) that the fragment stages turn into procedural light.

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 uv;
out vec4 tint;
out float viewDistance;

void main() {
    vec4 viewPos = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * viewPos;
    uv = UV0;
    tint = Color;
    viewDistance = length(viewPos.xyz);
}
