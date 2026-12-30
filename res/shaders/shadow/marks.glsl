// Marks where shadows are needed, so that only what casts there is drawn, see hiding/test.glsl.  For every piece of eight by eight texels of
// each layer: the depth of what is furthest from the sun of all that looks up its shadow there, as the bits of a number, or 0 for nothing.
// Whatever looks up the shadow map has to be marked before, or it finds shadows missing.  Needs common/frame.glsl.
#include "common/shadowbox.glsl"

layout(r32ui, binding = 3) uniform uimage2DArray shadowMarks;

const float LEAST_DEPTH = 1e-6;    // as 0 is nothing
const float DEEPER      = 4.0;     // texels that a point is taken to lie deeper, as it is looked up beside its face

// That, as a share of how deep a layer is.
float deeper(int layer) {
    float texel = uShadowTexel[layer];
    return DEEPER * texel / (8.0 * uShadowPieces.x * texel + 1000.0);    // as SHADOW_MARGIN in shadow.glsl
}

void markAt(int layer, vec3 p) {
    ivec3 piece = ivec3(clamp(p.xy, 0.0, 0.99999) * uShadowPieces.x, layer);
    uint  depth = floatBitsToUint(clamp(p.z + deeper(layer), LEAST_DEPTH, 1.0));
    // Most are marked already, and looking is cheaper.
    if (imageLoad(shadowMarks, piece).r < depth) imageAtomicMax(shadowMarks, piece, depth);
}

// For one point, in the same layers as mapShadow in shadow.glsl: in the next where it is too far to the side of one, or too deep for it.
void needShadow(vec3 rel) {
    float room = 1.0 / uShadowPieces.x;
    for (int layer = 0; layer < SHADOW_LAYERS; layer++) {
        vec3  p    = inLayer(layer, rel);
        float edge = 2.0 * max(abs(p.x - 0.5), abs(p.y - 0.5));
        if (edge >= 1.0 + room) continue;
        markAt(layer, p);
        if (edge < 1.0 - SHADOW_BLEND - room && p.z < 1.0 - deeper(layer)) return;
    }
}