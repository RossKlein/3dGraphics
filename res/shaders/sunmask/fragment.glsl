#version 460 core
#include "common/frame.glsl"
in  vec2 uv;
out vec4 fragColor;

// Disc radius in aspect-corrected UV space.
// Intentionally larger than the visual sun disc to give the blur some source area.
const float SUN_RADIUS = 0.06;

void main() {
    // Scaling x by the aspect ratio keeps the disc round.
    vec2  d    = (uv - uSunScreen) * vec2(uAspect, 1.0);
    float dist = length(d);
    float mask = 1.0 - smoothstep(SUN_RADIUS * 0.75, SUN_RADIUS, dist);
    fragColor  = vec4(vec3(mask * uSunIntensity), 1.0);
}
