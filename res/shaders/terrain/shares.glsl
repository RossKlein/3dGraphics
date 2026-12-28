#version 460 core
#include "common/frame.glsl"
#include "common/ground.glsl"

// How much of the ground is of each kind, with all that lets one kind run into the next: worked out once, where the ground is
// new, and then only read, see soilShares in common/soil.glsl.  Two texels to a cell, as the borders are round.
//
// Four layers a ring hold a share for each kind.  They are of what is not mud, and come to 1 without it.  How much of all is mud
// is in the last two places, which no kinds have: high above the sea, and close above it.
//
// Defines supplied by GroundShareShader: RING_VERTS, LOD_COUNT, FIRST, WIDER, GROUP.

layout(local_size_x = GROUP, local_size_y = GROUP) in;

layout(binding = 0, rgba8) writeonly uniform image2DArray shares;

layout(location = 0) uniform int   ring;
layout(location = 1) uniform ivec4 stretch;    // from and to, exclusive, in half steps of the ring

const vec2  MUD_BROAD = vec2(0.20, 0.45);      // share of the wider ground around that is mud, over which it thins out itself: narrow strips stay whole
const float A_LITTLE  = 0.05;                  // that the one counts for where there is nothing of the other

// What a ring has around a place: its sixteen nearest points, weighted by a cubic B-spline, which leaves neither corners nor lines
// where one cell ends.
void sharesAround(int ring, vec2 cell, out float share[GROUND_TYPES]) {
    for (int i = 0; i < GROUND_TYPES; i++) share[i] = 0.0;
    vec2 low = clamp(floor(cell), vec2(1.0), vec2(NQ - 2));
    vec2 f   = clamp(cell - low, 0.0, 1.0), g = 1.0 - f;
    vec2 w[4] = vec2[4](g * g * g / 6.0, (4.0 - 6.0 * f * f + 3.0 * f * f * f) / 6.0,
                        (4.0 - 6.0 * g * g + 3.0 * g * g * g) / 6.0, f * f * f / 6.0);
    for (int y = 0; y < 4; y++) {
        for (int x = 0; x < 4; x++) {
            ivec2 step = (uRingOrigins[ring].xy + ivec2(low) + ivec2(x, y) - 1) & (NV - 1);
            share[int(texelFetch(groundColour, ivec3(step, ring), 0).r * 255.0 + 0.5)] += w[x].x * w[y].y;
        }
    }
}

void main() {
    ivec2 at = stretch.xy + ivec2(gl_GlobalInvocationID.xy);
    if (any(greaterThanEqual(at, stretch.zw))) return;

    vec2  cell = vec2(at - 2 * uRingOrigins[ring].xy) * 0.5, wideCell = cell;
    int   wide = min(ring + WIDER, LOD_COUNT - 1);
    for (int finer = ring; finer < wide; finer++) {
        wideCell = (vec2(uRingOrigins[finer].xy - 2 * uRingOrigins[finer + 1].xy) + wideCell) * 0.5;
    }
    float here[GROUND_TYPES], around[GROUND_TYPES];
    sharesAround(ring, cell, here);
    sharesAround(wide, wideCell, around);

    // What grows is shared out among the kinds that do as it is over a wider stretch, so that they run into each other over a
    // longer way than into bare ground.  With a little of what is here, for where nothing around grows.
    float grown = 0.0, sum = 0.0;
    for (int i = 0; i < GROUND_TYPES; i++) {
        if (uLooks[i].y >= 0.5) continue;
        grown += here[i];
        sum   += around[i] + A_LITTLE * here[i];
    }
    if (grown > 0.0) {
        for (int i = 0; i < GROUND_TYPES; i++) {
            if (uLooks[i].y < 0.5) here[i] = grown * (around[i] + A_LITTLE * here[i]) / sum;
        }
    }

    // Mud runs out over a wider stretch as well, whatever lies beside it, but not high above the sea.
    int   mud  = int(uClimate.z);
    float own  = here[mud], broad = around[mud];
    float high = own < broad ? own : mix(own, broad, smoothstep(MUD_BROAD.x, MUD_BROAD.y, broad));
    float low  = own < broad ? broad : high;
    bool  runs = max(abs(high - own), abs(low - own)) >= 0.001;
    float rest = 0.0;
    for (int i = 0; i < GROUND_TYPES; i++) {
        // A little of what is around, for where there is nothing but mud here
        here[i] = i == mud ? 0.0 : here[i] + (runs ? A_LITTLE * around[i] : 0.0);
        rest   += here[i];
    }
    if (rest <= 0.0) high = low = own;
    for (int i = 0; i < GROUND_TYPES; i++) here[i] = rest > 0.0 ? here[i] / rest : 0.0;
    here[GROUND_TYPES - 2] = high;
    here[GROUND_TYPES - 1] = low;

    ivec2 texel = at & (2 * NV - 1);
    for (int k = 0; k < 4; k++) {
        imageStore(shares, ivec3(texel, 4 * (ring - FIRST) + k), vec4(here[4 * k], here[4 * k + 1], here[4 * k + 2], here[4 * k + 3]));
    }
}