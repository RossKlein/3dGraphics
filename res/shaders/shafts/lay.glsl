#version 460 core
#include "common/frame.glsl"
#include "shafts/way.glsl"

// Lays the shafts of gather.glsl over the picture.  Of the nine that are nearest those count most that lead about as far, and each pixel
// goes by the air on its own way, so that none runs over the edge of a trunk or a vine.

in vec2 uv;
layout(location = 0, index = 0) out vec4 light;
layout(location = 0, index = 1) out vec4 through;    // how much of what is behind still shows

layout(binding = 5) uniform sampler2D uSceneDepth;
layout(binding = 17) uniform sampler2D uShafts;

const float MOST = 0.75;    // of the light, the most that they take

void main() {
    vec2  ndc      = uv * 2.0 - 1.0 + uProjection[2].xy;
    float nearness = (1.0 - texelFetch(uSceneDepth, ivec2(gl_FragCoord.xy), 0).r) * -2.0 / uProjection[3][2];
    float air      = airTo(min(length(vec3(ndc / vec2(uProjection[0][0], uProjection[1][1]), 1.0)) / max(nearness, 1e-6), ENDS.y));
    ivec2 last     = textureSize(uShafts, 0) - 1;
    vec2  at       = 0.5 * (gl_FragCoord.xy - 0.5);
    ivec2 middle   = ivec2(round(at));
    float sum = 0.0, all = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            ivec2 cell  = clamp(middle + ivec2(x, y), ivec2(0), last);
            vec2  found = texelFetch(uShafts, cell, 0).xy, off = vec2(middle + ivec2(x, y)) - at;
            float w     = exp(-dot(off, off)) * tellsOf(air, found.y);
            sum += w * found.x;
            all += w;
        }
    }
    float amount = MOST * (1.0 - exp(-air * sum / all / MOST));
    if (amount < 0.001) discard;
    light   = vec4(uSunColor * amount, 0.0);
    through = vec4(vec3(1.0 - amount), 1.0);
}