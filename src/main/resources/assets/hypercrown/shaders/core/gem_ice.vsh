#version 150

// Hypercrown ice: real faceted geometry, built camera-relative in world space with a flat normal per facet.
// UV0 marks the facet's drawn edges (see gem_ice.fsh); Color carries (inner glow, facet shade, light, alpha).

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 worldPos;
out vec3 worldNormal;
out vec3 viewNormal;
out vec2 edgeUv;
out vec4 info;

void main() {
    vec4 viewPos = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * viewPos;
    worldPos = Position;
    worldNormal = Normal;
    viewNormal = mat3(ModelViewMat) * Normal;
    edgeUv = UV0;
    info = Color;
}
