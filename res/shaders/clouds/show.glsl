#version 460 core
#include "common/frame.glsl"
#include "common/cloudshade.glsl"

// Lays the picture of the clouds, which is smaller, over the world.

in  vec2 uv;
out vec4 fragColor;    // light, and how much of what is behind still shows
layout(binding = 0) uniform sampler2D clouds;
layout(binding = 1) uniform sampler2D sceneDepth;

void main() {
    if (uCameraPos.y < CLOUD_BASE) {
        vec2  ndc     = uv * 2.0 - 1.0;
        vec3  viewRay = normalize(vec3(ndc.x / uProjection[0][0], ndc.y / uProjection[1][1], -1.0));
        float upwards = (transpose(mat3(uView)) * viewRay).y;
        float solid   = -0.5 * uProjection[3][2] / max(1.0 - texelFetch(sceneDepth, ivec2(gl_FragCoord.xy), 0).r, 1e-9) / -viewRay.z;
        if (upwards <= 0.001 || solid < (CLOUD_BASE - uCameraPos.y) / upwards) discard;
    }
    fragColor = textureLod(clouds, uv, 0.0);
}
