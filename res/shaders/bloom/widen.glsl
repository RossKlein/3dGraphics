#version 460 core
#include "bloom/tuning.glsl"

// Lays a smaller picture over one twice its size, blurred so that its pixels do not show.  Blending adds it, and the two together are as bright as one.

in  vec2 uv;
out vec4 light;    // a: how much of the larger one is left

layout(binding = 0) uniform sampler2D uPicture;

void main() {
    vec2 t   = 1.0 / vec2(textureSize(uPicture, 0));
    vec3 sum = vec3(0.0);
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) sum += textureLod(uPicture, uv + t * vec2(x, y), 0.0).rgb * float((2 - abs(x)) * (2 - abs(y)));
    }
    const float SHARE = BLOOM_WIDE / (1.0 + BLOOM_WIDE);
    light = vec4(sum / 16.0 * SHARE, 1.0 - SHARE);
}
