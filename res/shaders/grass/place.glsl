#version 460 core
#include "common/frame.glsl"
#include "common/shadow.glsl"
#include "common/ground.glsl"
#include "common/bare.glsl"
#include "grass/noise.glsl"
#include "grass/crest.glsl"
#include "grass/kinds.glsl"
#include "grass/placing.glsl"

// The clumps of a world, on the ground as it is drawn.  Defines supplied by GrassPlaceShader: RING_VERTS, LOD_COUNT,
// REEDS, TALL and COAST, which are kinds, and STRAYS.

layout(location = 70) uniform float grows[16 * KINDS];    // by the kind of ground and that of grass: times its density
layout(binding = 8)   uniform sampler2DArray groundWater;    // x: metres above the ground, yz: flow, metres a second

const float LOWEST = 0.32;  // of grass that heeds how well things grow, its height where they grow worst
const float BLOWN  = 0.25;  // how much worse things grow on a crest by the sea, and better in a hollow
// Metres a second up to which reeds stand as in still water, and at which there are none; metres of water that they stand in at most.
const float SLOW = 0.10, FAST = 0.34, WADES = 2.0;
const float FOOT = 0.03;    // metres that a clump is sunk, as the ground's triangles are not quite its normal's plane

int typeAt(int ring, ivec2 cell) {
    return int(texelFetch(groundColour, ringTexel(ring, cell), 0).r * 255.0 + 0.5);
}

// How dense a kind grows at a point, less so between points of different ground.
float grownAt(int kind, Patch p) {
    return dot(p.weight, vec3(grows[typeAt(p.ring, p.a) * KINDS + kind], grows[typeAt(p.ring, p.b) * KINDS + kind],
                              grows[typeAt(p.ring, p.c) * KINDS + kind]));
}

// Metres to the sea, and how well things grow.
vec2 seaAndLush(int ring, ivec2 cell) { return max(texelFetch(groundHeight, ringTexel(ring, cell), 0).ba, 0.0); }

vec3 waterAt(int ring, ivec2 cell) { return texelFetch(groundWater, ringTexel(ring, cell), 0).xyz; }
float springAt(int ring, ivec2 cell) { return texelFetch(groundWater, ringTexel(ring, cell), 0).w > 1.02 ? 1.0 : 0.0; }

void main() {
    ivec4 tile = tiles[gl_WorkGroupID.x];
    int   kind = tile.z;
    ivec2 cell = tile.xy + ivec2(gl_LocalInvocationID.xy);
    vec2  pos  = middleOf(cell, uintBitsToFloat(uint(tile.w)), 1.7);
    vec2  at   = pos - uCameraPos.xz;
    if (dot(at, at) >= RANGE * RANGE) return;

    // ---- What grows there -----------------------------------------------
    Patch p = patchAt(at);
    if (p.ring < 0) return;
    float grown = grownAt(kind, p);
    if (uLooks[typeAt(p.ring, p.a)].z < 0.5) {
        // What grows some metres to the side counts, so that it gets thinner over the border as the colours of the ground do.
        // Sand and shingle end sharply.
        Patch aside = patchAt(at + STRAYS * (vec2(rnd(cell, 10), rnd(cell, 11)) + vec2(rnd(cell, 12), rnd(cell, 13)) - 1.0));
        if (aside.ring >= 0) grown = grownAt(kind, aside);
    }
    if (grown <= 0.0) return;
    float lush = 1.0;
    if (HEEDS > 0.0) {
        vec2 found = p.weight.x * seaAndLush(p.ring, p.a) + p.weight.y * seaAndLush(p.ring, p.b) + p.weight.z * seaAndLush(p.ring, p.c);
        lush = clamp(found.y - BLOWN * broadAt(at).crest * (1.0 - smoothstep(80.0, 250.0, found.x)), 0.0, 1.0);
        lush = mix(1.0, lush, HEEDS);
    }
    float chance = rnd(cell, 4), some = DENSITY * grown, size = 0.6 + 0.4 * smoothstep(0.0, 0.8, grown);
    some *= sparseAt(lush);
    size *= mix(LOWEST, 1.0, lush);
    gather(kind, pos, kind == COAST ? CRESTS * broadAt(at).crest : 0.0, some, size);
    if (kind == TALL) {
        float in_ = standsAt(pos, STANDS_BY * (lush - STANDS_AT));
        some *= in_;
        size *= 0.45 + 0.55 * in_;
    }
    if (chance >= some) return;

    // ---- Water ----------------------------------------------------------
    vec3  water = p.weight.x * waterAt(p.ring, p.a) + p.weight.y * waterAt(p.ring, p.b) + p.weight.z * waterAt(p.ring, p.c);
    if (kind == REEDS) {
        // along stretches of the shore, on the bank and out into the water, further where it is slow: in lakes and at the inside of bends
        float slow = 1.0 - smoothstep(SLOW, FAST, length(water.yz));
        float deep = mix(0.45, WADES, slow * smoothstep(0.12, 0.50, noise(pos / 34.0, 911)));
        some *= slow * smoothstep(0.38 - 0.10 * slow, 0.56 - 0.10 * slow, 0.7 * noise(pos / 21.0, 909) + 0.3 * noise(pos / 6.0, 910));
        // the pool of a spring stays clear
        some *= step(p.weight.x * springAt(p.ring, p.a) + p.weight.y * springAt(p.ring, p.b) + p.weight.z * springAt(p.ring, p.c), 0.02);
        some *= smoothstep(-0.75, -0.35, water.x) * (1.0 - smoothstep(0.7 * deep, deep, water.x));
        size *= 1.0 - 0.4 * smoothstep(0.1, 0.6, -water.x);
    } else {
        some *= 1.0 - smoothstep(-0.35, -0.10, water.x);
    }
    if (chance >= some) return;

    // ---- The ground -----------------------------------------------------
    vec3   facet;
    Ground ground = patchGround(p, facet);
    vec3   foot   = vec3(at.x, ground.height - uCameraPos.y - FOOT, at.y);
    if (!inSight(foot + vec3(0.0, 0.5 * HIGH, 0.0), HIGH + 1.5)) return;
    if (kind != REEDS) some *= smoothstep(0.4, 1.0, ground.height);     // the sea
    float rock = bareRock(vec3(pos.x, ground.height, pos.y), normalize(ground.normal), ground.colour.a, 0.0);
    float soil = (1.0 - smoothstep(0.02, 0.35, rock)) * smoothstep(0.62, 0.78, facet.y);
    some *= soil;
    size *= 0.5 + 0.5 * soil;
    if (chance >= some) return;

    float lit = sunShadow(foot + vec3(0.0, 0.3 * HIGH * size, 0.0), facet);
    place(kind, cell, pos, foot, size, facet, ground.colour.rgb, lit, lush);
}