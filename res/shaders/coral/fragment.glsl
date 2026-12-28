#version 460 core
#include "common/frame.glsl"
#include "common/hash.glsl"
#ifdef FADING
#include "common/dither.glsl"
#endif
#include "common/ground.glsl"
#include "common/soil.glsl"

// Corals.  Low down all of them turn into the same overgrown rock, and sand lies against their feet, so that many that
// stand in and on each other are one reef.  Skins are those of CoralKind.

#ifdef FADING
// The depth of these is there already, so only what is in front is lit.
layout(early_fragment_tests) in;
#endif

// ---- Strength --------------------------------------------------------

const int   POLYPS = 0, MAZE = 1, REEF = 3;
const float POLYP  = 0.16;                       // metres from one to the next
const float WIND   = 0.42;                       // metres from one groove to the next
const vec3  BUMPS  = vec3(0.35, 0.95, 0.22);     // how steep each skin is
const vec3  ROCK   = vec3(0.42, 0.36, 0.37), CRUST = vec3(0.60, 0.40, 0.47);   // what is under all corals, and what grows on that
// A rock is one coral all over: vBody and vTips are its colours, and vOwn, alike for all of its type, says how it is knobbed.
const float KNOBS[3]   = float[](0.50, 0.80, 1.3);    // metres from one knob to the next
const float KNOB_ROUND = 1.9;
const float DEAD       = 9.0;                    // metres over which a rock is bare in places
const float DEAD_FROM  = 0.60, DEAD_FULL = 0.72; // the noise at which it begins to be and is
const float ROCK_UP = 0.50;                      // up to what share of its unit a coral is that
const float SHUT   = 0.46;                       // the light that is left in the narrowest place
const float SAND_UP = 0.16;                      // units that sand comes up at the foot
const float GLOW   = 0.22;                       // of the light that thin tips let through

in vec3  vRelPos;
in vec3  vNormal;
in vec3  vLocal;
in vec3  vOwnNormal;
in float vOpen;
in float vTip;

flat in mat3  vTurn;
flat in vec3  vBody, vTips;
flat in int   vSkin;
flat in float vOwn;
flat in float vUnit;
flat in vec2  vShare;

#include "common/surface.glsl"

float lump(vec3 p) {
    vec3  corner = floor(p);
    ivec3 c      = ivec3(corner);
    vec3  f      = p - corner;
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(rockHash(c),                  rockHash(c + ivec3(1, 0, 0)), f.x),
                   mix(rockHash(c + ivec3(0, 1, 0)), rockHash(c + ivec3(1, 1, 0)), f.x), f.y),
               mix(mix(rockHash(c + ivec3(0, 0, 1)), rockHash(c + ivec3(1, 0, 1)), f.x),
                   mix(rockHash(c + ivec3(0, 1, 1)), rockHash(c + ivec3(1, 1, 1)), f.x), f.y), f.z);
}

// How high the skin is at a point, 0 to 1.
float skin(vec3 p) {
    if (vSkin == MAZE) {
        vec3 q = p / WIND;
        q += 0.9 * vec3(lump(q * 0.6 + 7.0), lump(q * 0.6 + 31.0), lump(q * 0.6 + 53.0));
        return smoothstep(0.02, 0.24, abs(lump(q) - 0.5));
    }
    return lump(p / (vSkin == POLYPS ? POLYP : 2.2 * POLYP));
}

// Three random numbers for a cell at once, after Jarzynski and Olano's pcg3d.
vec3 three(ivec3 cell) {
    uvec3 v = uvec3(cell) * 1664525u + 1013904223u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    v ^= v >> 16u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    return vec3(v >> 8u) / 16777216.0;
}

// As lump, three at once.
vec3 lumps(vec3 p) {
    vec3  corner = floor(p), f = p - corner;
    ivec3 c      = ivec3(corner);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(three(c),                  three(c + ivec3(1, 0, 0)), f.x),
                   mix(three(c + ivec3(0, 1, 0)), three(c + ivec3(1, 1, 0)), f.x), f.y),
               mix(mix(three(c + ivec3(0, 0, 1)), three(c + ivec3(1, 0, 1)), f.x),
                   mix(three(c + ivec3(0, 1, 1)), three(c + ivec3(1, 1, 1)), f.x), f.y), f.z);
}

// How high knobs of many sizes are that have run into each other, 0 to 1, and the way out from their middles.
float knobs(vec3 p, out vec3 way) {
    vec3  q = p - 0.5, corner = floor(q), f = q - corner;
    ivec3 c = ivec3(corner);
    float sum = 0.0;
    way = vec3(0.0);
    for (int i = 0; i < 8; i++) {
        ivec3 o = ivec3(i & 1, i >> 1 & 1, i >> 2);
        vec3  r = three(c + o), d = f - vec3(o) - 0.55 * (r - 0.5);
        float size = 0.55 + 0.35 * fract(7.31 * r.x + 3.17 * r.y), w = exp(-6.0 * dot(d, d) / (size * size));
        sum += w;
        way += w * d / size;
    }
    way /= max(sum, 0.02);
    return clamp(1.0 + log(max(sum, 1e-3)) / 4.6, 0.0, 1.0);
}
// The colour of a rock at a point of the world, and its normal with the knobs there.
vec3 grown(vec3 world, float pixel, float up, inout vec3 n) {
    // Bare rock low down and in a few places, with a crust of its own.
    float broad = lump(world / 0.9);
    float bare  = max(1.0 - smoothstep(0.05, 0.35, up + 0.3 * (broad - 0.5)),
                      0.8 * smoothstep(DEAD_FROM, DEAD_FULL, lump(world / DEAD) + 0.12 * (broad - 0.5)));
    vec3  colour = mix(mix(vBody, vTips, 0.4 * vTip), mix(ROCK, CRUST, smoothstep(0.4, 0.7, broad)), bare);

    vec3  way;
    float relief = mix(0.55, 1.0, fract(vOwn * 11.0)) * (1.0 - 0.6 * bare);
    float size = KNOBS[int(vOwn * 2.999)], seen = 1.0 - smoothstep(0.2 * size, 0.7 * size, pixel);
    float high = 0.6, gap = 0.75;
    if (seen > 0.0) {
        // turned and bent, or the rows that the cells stand in show
        vec3  p   = mat3(0.36, 0.48, -0.80, -0.80, 0.60, 0.0, 0.48, 0.64, 0.60) * world / size;
        p        += 0.8 * lumps(p * 0.45);
        float h   = knobs(p, way);
        way       = way * mat3(0.36, 0.48, -0.80, -0.80, 0.60, 0.0, 0.48, 0.64, 0.60);
        way -= dot(way, n) * n;
        n    = normalize(n + KNOB_ROUND * relief * seen * way);
        high = mix(high, h, seen * relief);
        gap  = mix(gap, smoothstep(0.10, 0.70, h), seen * relief);
    }
    float grain = 1.0 - smoothstep(0.02, 0.07, pixel);
    if (grain > 0.0) {
        vec3 fine = lumps(world / 0.085) - 0.5;
        n       = normalize(n + 0.45 * grain * (fine - dot(fine, n) * n));
        colour *= 1.0 + 0.45 * grain * fine.x;
    }
    return colour * mix(0.58, 1.0, gap) * (0.82 + 0.42 * high) * (0.86 + 0.28 * broad);
}

void main() {
    vec3  dpdx  = dFdx(vRelPos), dpdy = dFdy(vRelPos);
    float pixel = max(length(dpdx), length(dpdy));
    float footprint = max(length(dpdx.xz), length(dpdy.xz));
    vec3  facet = normalize(cross(dpdx, dpdy));
    if (dot(facet, vRelPos) > 0.0) facet = -facet;

    // ---- Skin ------------------------------------------------------------
    vec3  own   = normalize(vOwnNormal);
    vec3  place = vLocal + 40.0 * vOwn;
    float size  = vSkin == MAZE ? WIND : POLYP;
    float seen  = 1.0 - smoothstep(0.25 * size, 0.9 * size, pixel);
    float high  = 0.6;
    if (seen > 0.0 && vSkin != REEF) {
        float step = 0.12 * size;
        high = skin(place);
        vec3 slope = vec3(skin(place + vec3(step, 0.0, 0.0)), skin(place + vec3(0.0, step, 0.0)), skin(place + vec3(0.0, 0.0, step))) - high;
        slope *= BUMPS[vSkin] * seen * 0.12 / step * size;
        own  = normalize(own - slope + dot(slope, own) * own);
        high = mix(0.6, high, seen);
    }
    vec3 n = normalize(vTurn * own);
    if (dot(n, vRelPos) > 0.0) n = normalize(n - 1.02 * dot(n, vRelPos) / dot(vRelPos, vRelPos) * vRelPos);

    // ---- Colour ----------------------------------------------------------
    float broad  = lump(place / 1.7);
    vec3  colour = mix(vBody, vTips, smoothstep(0.25, 1.0, vTip) * (0.75 + 0.25 * high));
    colour *= (vSkin == MAZE ? 0.76 + 0.32 * high : 0.80 + 0.34 * high) * (0.86 + 0.28 * broad);
    float up   = vLocal.y / vUnit;
    float rock = 1.0 - smoothstep(0.35 * ROCK_UP, ROCK_UP, up + 0.45 * (broad - 0.5));
    colour = mix(colour, mix(ROCK, CRUST, smoothstep(0.35, 0.65, lump(place / 0.8 + 11.0))) * (0.75 + 0.4 * high), 0.8 * rock);

    if (vSkin == REEF) {
        colour = grown(vRelPos + uCameraPos, pixel, up, n) * (0.70 + 0.42 * vTip);
        if (dot(n, vRelPos) > 0.0) n = normalize(n - 1.02 * dot(n, vRelPos) / dot(vRelPos, vRelPos) * vRelPos);
    }

    colour *= mix(SHUT, 1.0, vOpen);
    float glow = (vSkin == REEF ? 0.0 : GLOW) * vTip;

    // ---- Sand at its foot --------------------------------------------------
    float reach = (vSkin == REEF ? 0.045 : SAND_UP) * vUnit;
    Patch under = Patch(-1, ivec2(0), ivec2(0), ivec2(0), vec3(0.0));
    if (up < 1.2) under = patchAt(vRelPos.xz);
    if (under.ring >= 0) {
        float steep;
        float above = vRelPos.y + uCameraPos.y - patchHeight(under, steep);
        // near the bed there is less light, too
        colour *= mix(0.62, 1.0, smoothstep(0.0, 2.2 * reach, above));
        float share = 1.0 - smoothstep(0.35 * reach, 0.35 * reach + max(0.25 * reach, 2.0 * pixel), above - reach * 0.9 * (lump(place / 0.6) - 0.5) - 0.3 * reach * n.y);
        if (share > 0.0) {
            vec3   groundFacet;
            Ground ground = patchGround(under, groundFacet);
            lushHere = ground.lush;
            SoilPlace at = soilPlace(under.ring, (vRelPos.xz - uRings[under.ring].xy) / uRings[under.ring].z + float(NV / 2),
                                     vRelPos.y + uCameraPos.y, dpdx.xz, dpdy.xz);
            Soil soil = soilAt(at, ground.normal, ground.damp, footprint);
            // What is between coral and sand is something between the two, which is then lit as one.
            colour = mix(colour, soil.colour, share);
            n      = normalize(mix(n, soil.normal, share));
            glow  *= 1.0 - share;
        }
    }

#ifdef FADING
    // Of the two levels that a coral is drawn in, one is not to cover pixels of the other where both are as far off.
    if (!ditheredIn(vShare, gl_FragCoord.xy)) discard;
#endif
    writeSurface(Surface(colour, n, facet, AS_CORAL, glow, 1.0));
}
