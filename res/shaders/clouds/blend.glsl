#version 460 core
#include "common/frame.glsl"

// Blends the rough picture of the clouds into those before it, each point looked up where its cloud was then.

layout(local_size_x = 8, local_size_y = 8) in;
layout(binding = 0, rgba16f) writeonly uniform image2D outLight;
layout(binding = 0) uniform sampler2D light;      // of this frame
layout(binding = 1) uniform sampler2D away;
layout(binding = 2) uniform sampler2D before;     // all so far
layout(location = 0) uniform mat4 viewBefore;
layout(location = 1) uniform vec2 zoomBefore;     // of the projection: its scale across and up
layout(location = 2) uniform vec3 moved;          // metres that the camera has moved since, against the air
layout(location = 3) uniform bool anyBefore;

const float NEW    = 0.10;    // share of the new frame
const float SPREAD = 1.25;    // how far, in standard deviations of what is around a pixel, old light may be from it

void main() {
    ivec2 pixel = ivec2(gl_GlobalInvocationID.xy), last = textureSize(light, 0) - 1;
    if (any(greaterThan(pixel, last))) return;
    vec4  mean = vec4(0.0), squares = vec4(0.0);
    float dist = 0.0, some = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            ivec2 at = clamp(pixel + ivec2(x, y), ivec2(0), last);
            vec4  c  = texelFetch(light, at, 0);
            float d  = texelFetch(away, at, 0).r;
            mean += c; squares += c * c;
            if (d > 0.0) { dist += d; some += 1.0; }
        }
    }
    mean /= 9.0;
    vec4 now = texelFetch(light, pixel, 0);
    if (anyBefore) {
        vec2 ndc  = (vec2(pixel) + 0.5) / vec2(last + 1) * 2.0 - 1.0;
        vec3 ray  = transpose(mat3(uView)) * normalize(vec3(ndc.x / uProjection[0][0], ndc.y / uProjection[1][1], -1.0));
        vec3 then = mat3(viewBefore) * (some > 0.0 ? ray * (dist / some) + moved : ray);
        vec2 at   = 0.5 + 0.5 * then.xy * zoomBefore / -then.z;
        if (then.z < 0.0 && all(greaterThan(at, vec2(0.0))) && all(lessThan(at, vec2(1.0)))) {
            vec4 reach = SPREAD * sqrt(max(squares / 9.0 - mean * mean, 0.0)) + 0.004;
            vec4 old   = clamp(textureLod(before, at, 0.0), mean - reach, mean + reach);
            now = mix(old, now, NEW);
        } else now = mean;
    }
    imageStore(outLight, pixel, now);
}
