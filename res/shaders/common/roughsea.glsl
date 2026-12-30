// How rough the sea is at a place.  For the sea itself, and for the rock that it wets.
#include "common/cellnoise.glsl"

// Patches of rougher water, metres across, how rough they are at most, and what high land adds.
const vec2  ROUGH_PATCH_SIZE     = vec2(5200.0, 1900.0);
const float ROUGH_PATCH_MOST = 0.65;
const float ROUGH_BY_HIGH_LAND  = 0.60;

// 0 to 1.  land is so too, see RoughPass.  share is how near the shore it is, see Coast: there it is only rough by high land, and flat coasts are calm.
float roughness(vec2 rest, float land, float share) {
    float patch_ = 0.62 * noise(rest, ROUGH_PATCH_SIZE.x, 91u).x + 0.38 * noise(rest, ROUGH_PATCH_SIZE.y, 92u).x;
    patch_ = smoothstep(0.25, 0.75, patch_);
    return mix(min(ROUGH_PATCH_MOST * patch_ + ROUGH_BY_HIGH_LAND * land, 1.0), land * mix(ROUGH_BY_HIGH_LAND, 1.0, patch_), share);
}
