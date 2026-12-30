#version 460 core

// Where the sun gets to on the map of the far land: from each point towards the sun, whether anything stands in the way.
// Defines supplied by FarShadeShader: GROUP, SPACING.

layout(local_size_x = GROUP, local_size_y = GROUP) in;

layout(binding = 25) uniform sampler2D farHeight;
layout(binding = 0, r8) uniform writeonly image2D farSun;

uniform vec3 sunDir;    // to the sun, a unit vector

const int   STEPS = 44;
const float FIRST = 1.4;       // points to the first place that is looked at
const float GROWS = 1.11;      // times as far each is as the one before: some 4 km to the last
const float SOFT  = 0.012;     // half the width of the edge of a shadow, as a slope: a little more than the sun is wide

void main() {
    ivec2 at    = ivec2(gl_GlobalInvocationID.xy), size = textureSize(farHeight, 0);
    float here  = max(texelFetch(farHeight, at, 0).r, 0.0), flat_ = length(sunDir.xz);
    float sun   = 1.0;
    if (flat_ > 1e-3 && sunDir.y > 0.0) {
        vec2  way   = sunDir.xz / flat_;
        float rises = sunDir.y / flat_, far = FIRST, highest = -1e6;
        for (int i = 0; i < STEPS; i++) {
            float up = textureLod(farHeight, (vec2(at) + 0.5 + way * far) / vec2(size), 0.0).r;
            highest = max(highest, (up - here) / (far * SPACING));
            far *= GROWS;
        }
        sun = smoothstep(-SOFT, SOFT, rises - highest);
    }
    imageStore(farSun, at, vec4(sun));
}
