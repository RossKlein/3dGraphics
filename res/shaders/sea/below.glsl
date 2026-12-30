#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
#include "common/seawater.glsl"

// Water between the camera and the solid world, or a flat surface over it, for a camera under the sea.

in vec2 ndc;

// Added to what is behind, and how much of that still shows.
layout(location = 0, index = 0) out vec4 light;
layout(location = 0, index = 1) out vec4 through;

layout(binding = 5) uniform sampler2D uSceneDepth;
#include "common/water.glsl"

void main() {
    // As the sky builds its ray.
    vec3  viewRay = normalize(alongAxis(ndc));
    vec3  ray     = normalize(transpose(mat3(uView)) * viewRay);
    float ground  = groundDistance(viewRay.z);
    float path    = min(ray.y > 0.0 ? min(ground, -uCameraPos.y / ray.y) : ground, MAX_PATH);
    float under   = ground < NOTHING ? -(uCameraPos.y + ray.y * ground) : OPEN_UNDER;

    vec3 filtered = displayed(exp(-path * EXTINCTION));
    vec3 added    = displayed(seaColour(under)) * (1.0 - filtered) * (AMBIENT + DIFFUSE * max(uSunDir.y, 0.0));

    // Alphas that leave the target's alpha as it is.
    light   = vec4(added, 0.0);
    through = vec4(filtered, 1.0);
}
