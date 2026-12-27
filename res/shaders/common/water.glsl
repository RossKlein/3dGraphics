// What the sea and the water of streams and ponds share.  Needs common/frame.glsl, and before it uSceneDepth, the depth
// of the solid world.

const float NOTHING = 1e9;        // distance to what is not there

#include "common/cellnoise.glsl"

// ---- What the sea mirrors ----
const float SEA_FRESNEL_STRENGTH = 0.80;
const float SEA_FRESNEL_BASE     = 0.02;
const float SEA_ROUGH_LEAST = 0.0011;    // square of the slope of waves too small for any tile, and more in wind
const float SEA_ROUGH_WIND  = 0.0022;

float seaRoughness() { return SEA_ROUGH_LEAST + SEA_ROUGH_WIND * uWind.z; }

// 0 to 1: how much of the sky it mirrors.  Of waves that are not seen one by one, those are that lean towards the camera: the rougher, the
// less it mirrors at the horizon.  facing: cosine between the view and its normal.
float seaFresnel(float facing, float rough) {
    float sigma = sqrt(rough);
    return SEA_FRESNEL_STRENGTH * (SEA_FRESNEL_BASE + (1.0 - SEA_FRESNEL_BASE) * pow(1.0 - facing, 5.0 * exp(-2.69 * sigma)) / (1.0 + 22.7 * pow(sigma, 1.5)));
}

// ---- Scene depth ----------------------------------------------------

// From the camera to a point of the picture, 1 along the view's axis, in view space.  The third column is by how much
// the frame is shifted, as the depth is too.
vec3 alongAxis(vec2 at) {
    return vec3((at + uProjection[2].xy) / vec2(uProjection[0][0], uProjection[1][1]), -1.0);
}

// Distance along the ray to the solid world.  viewZ is the ray's z in view space.
float groundDistance(float viewZ) {
    float depth = texelFetch(uSceneDepth, ivec2(gl_FragCoord.xy), 0).r;
    if (depth >= 1.0) return NOTHING;
    // The projection has no far plane, so depth = 1 - near / distance along -z.
    float near = -uProjection[3][2] / 2.0;
    return near / (1.0 - depth) / -viewZ;
}
