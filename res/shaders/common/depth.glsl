#version 460 core
// Depth alone, for drawing into a shadow map.  With FADING, of rocks that are only partly there: the shadow is a weave
// too, which the filter of the shadows blurs to a paler one.
#ifdef FADING
#include "common/dither.glsl"
flat in vec2 vShare;
#endif

void main() {
#ifdef FADING
    if (!ditheredIn(vShare, gl_FragCoord.xy)) discard;
#endif
}