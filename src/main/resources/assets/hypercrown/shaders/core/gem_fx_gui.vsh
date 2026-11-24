#version 150

// The gem effects' vertex stage for screens (a player drawn in a menu): as gem_fx, but nothing there is far away.

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 uv;
out vec4 tint;
out float viewDistance;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    uv = UV0;
    tint = Color;
    viewDistance = 0.0;
}
