#include "common/frame.glsl"

// Screen door: every pixel has its own fixed threshold, from an ordered pattern of eight by eight, so that what is only
// partly there is a regular weave that fills in or thins out, without flickering.
// Only while frames are blended with those before them do the thresholds change, all alike, to make it even.

// 0 to 1, both left out.
float ditherThreshold(vec2 pixel) {
    uvec2 p = uvec2(pixel) & 7u;
    uint  x = p.x ^ p.y;
    uint  n = (x & 1u) << 5 | (p.y & 1u) << 4 | (x & 2u) << 2 | (p.y & 2u) << 1 | (x & 4u) >> 1 | (p.y & 4u) >> 2;
    return (float((n + uDitherTurn) & 63u) + 0.5) / 64.0;
}

// Whether a pixel is one of those with thresholds from share.x to share.y.  Two things that divide the thresholds
// between them cover every pixel once.
bool ditheredIn(vec2 share, vec2 pixel) {
    float t = ditherThreshold(pixel);
    return t >= share.x && t < share.y;
}