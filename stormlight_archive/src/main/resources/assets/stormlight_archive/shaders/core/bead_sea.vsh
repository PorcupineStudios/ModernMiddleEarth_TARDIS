#version 150

#moj_import <minecraft:light.glsl>
#moj_import <minecraft:fog.glsl>
#moj_import <stormlight_archive:beads.glsl>

in vec3 Position;
in vec4 Color;
in ivec2 UV2;

uniform sampler2D Ripples;
uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;
uniform vec3 Corner;     // the mesh's corner from the eye
uniform vec2 Wrapped;    // the mesh's corner on the wrapped plane
uniform vec3 RippleBox;  // the ripple field's corner from the mesh's, and its size
uniform float Time;
uniform float Heave;
uniform float Reach;
uniform float Clearing;  // 1 when the eye is close over the beads: the swell keeps away from it

out vec3 fromEye;
out vec2 plane;
out vec2 field;
out float open;
out vec4 light;
out float vertexDistance;

void main() {
    plane = Wrapped + Position.xz;
    field = (Position.xz - RippleBox.xy) / RippleBox.z;
    vec3 p = Position + Corner;
    open = Color.r * mix(1.0, smoothstep(1.5, 9.0, length(p.xz)), Clearing)
            * (1.0 - smoothstep(Reach * 0.45, Reach * 0.95, length(p.xz))); // level with the far sea where the sheet ends
    float ripple = 0.0;
    if (all(greaterThan(field, vec2(0.01))) && all(lessThan(field, vec2(0.99)))) {
        ripple = textureLod(Ripples, field, 0.0).r - 0.502;
    }
    p.y += beadSwell(plane, Time).x * Heave * open + max(ripple, -0.12) * 1.2;
    fromEye = p;
    light = minecraft_sample_lightmap(Sampler2, UV2);
    vertexDistance = fog_distance(p, FogShape);
    gl_Position = ProjMat * ModelViewMat * vec4(p, 1.0);
}
