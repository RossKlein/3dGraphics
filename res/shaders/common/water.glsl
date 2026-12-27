// What the sea and the water of streams and ponds share.  Needs common/frame.glsl, and before it uSceneDepth, the depth
// of the solid world.

const float NOTHING = 1e9;        // distance to what is not there

#include "common/cellnoise.glsl"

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
