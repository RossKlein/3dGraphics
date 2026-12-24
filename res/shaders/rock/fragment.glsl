#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
#include "common/light.glsl"
#include "common/shadow.glsl"
#include "common/rock.glsl"
#include "common/landscape.glsl"
#ifdef GROUND
#include "common/ground.glsl"
#include "common/soil.glsl"
#endif

// Defines supplied by RockShader:
//   ROCK_LIGHT, ROCK_DARK, DRY_LIGHT, DRY_DARK, SAND, TEAL  (vec3)
//   and for rocks in the ground GROUND, LOD_COUNT, RING_VERTS
//   and for those of them that are dissolving FADING

// ---- Strength --------------------------------------------------------

const float MATERIAL = 1.0;   // of the band above the ground: how high the ground's own material comes up a rock
const float TOP_SOIL = 1.0;   // how much of the soil a rock was laid with lies on its ledges and top

// ---- Inputs from vertex shader ---------------------------------------

in vec3  vRelPos;       // camera-relative, world axes
in vec3  vNormal;
in vec3  vBedPos;       // metres in the rock's own space, as it was before any bending, y across its beds
in vec3  vBedNormal;    // the mesh's normal there
in float vBroken;       // 0 on a big flat face to 1 where the rock is broken
in float vCalm;         // share of its relief that a plate keeps here, 1 for any other rock
in vec3  vWorld;        // metres from the anchor
in float vDepth;

in float vAbove;        // metres over the ground, very many where there is none to be had
in float vMoved;        // 0 to 1: how far the surface has left the shape that its normals are of

flat in mat3 vTurn;
flat in float vSize;        // metres across, 0 for no ground
flat in float vBand;        // metres above the ground in which rock and ground run into each other
flat in vec4 vSoil;         // gamma-encoded colour, amount
flat in vec2 vFadeTint;     // how much of the rock is there; 0 = rock, 1 = plain sand, 2 = plain teal
flat in float vDamp;        // of the climate, 0 to 1
flat in int  vSeed;         // tells one rock from another, the same wherever the camera is

// Metres.  A whole multiple of 4096, so that the cells of the noise below stay the same when it moves.
layout(location = 4) uniform ivec3 anchor;

out vec4 outColor;

// ---- Noise ------------------------------------------------------------

// Noise fixed to the world, with cells of 1 / perMetre metres; perMetre times 4096 must be whole.
float worldNoise(float perMetre) {
    return rockNoiseAt(vWorld * perMetre, ivec3(vec3(anchor) * perMetre));
}

// ---- The blocks of a rock ---------------------------------------------

// A slope in the space of the pattern, as the world's: the gradient along the surface of what has that gradient there.
// Followed from pixel to pixel, so that it holds however the surface was turned, bent or drawn out on its way.
vec3 worldSlope(vec3 slope, vec3 dpdx, vec3 dpdy, vec3 dqdx, vec3 dqdy) {
    vec3 face = cross(dpdx, dpdy);
    return (dot(slope, dqdx) * cross(dpdy, face) + dot(slope, dqdy) * cross(face, dpdx))
           / max(dot(face, face), 1e-30);
}

// How a value changes over the space of the pattern, along the surface, from how it changes from pixel to pixel.
vec3 patternChange(float ddx, float ddy, vec3 dqdx, vec3 dqdy) {
    vec3 face = cross(dqdx, dqdy);
    return (ddx * cross(dqdy, face) + ddy * cross(face, dqdx)) / max(dot(face, face), 1e-30);
}

// ---- Main -----------------------------------------------------------

void main() {
    float tint = vFadeTint.y;
    vec3  n    = normalize(vNormal);
    vec3  baseColor;

    // How much of this pixel is soil lying on the rock, and how much is the ground itself running up it.
    float top   = 0.0;
    float blend = 0.0;
    vec3  soilColour = vSoil.rgb;
    float bounce = 0.0;     // light thrown up from bright sand
    float sunShare = 1.0;   // of the direct sunlight that the blocks let through

    // Metres of surface that one pixel covers.  Taken here, where all pixels of a block still do the same.
    vec3  dpdx  = dFdx(vRelPos), dpdy = dFdy(vRelPos);
    vec3  dqdx  = dFdx(vBedPos), dqdy = dFdy(vBedPos);
    float pixel = max(length(dpdx), length(dpdy));
    // Plates keep less of their breaking where their relief is calmed.
    float broken = vBroken * vCalm;
    vec3  change = patternChange(dFdx(broken), dFdy(broken), dqdx, dqdy);
    float rise  = fwidth(vAbove);
    float across = length(fwidth(vWorld.xz));      // metres of map that one pixel covers
    // As the terrain measures it, or the soil would not be the same as its own where the two meet.
    float footprint = max(length(dFdx(vRelPos.xz)), length(dFdy(vRelPos.xz)));
    vec3  facet = normalize(cross(dpdx, dpdy));
    sunReach = sunShadow(vRelPos, dot(facet, vRelPos) > 0.0 ? -facet : facet);
    // Where the foot has run out, the normals of the mesh no longer fit it.
    // Turned to the eye and not to the mesh's normal, which a face that has run out may have left far behind.
    n = normalize(mix(n, dot(facet, vRelPos) > 0.0 ? -facet : facet, vMoved));
    vec3  surface = n;
#ifdef GROUND
    Ground ground;
    vec3   groundFacet;
    Soil   soil;
#endif

    if (tint > 0.5) {
        baseColor = tint > 1.5 ? TEAL : SAND;
    } else {
        vec3 smoothN = n;
        float own = float(vSeed) / 8388608.0 - 1.0;
        baseColor = rockColour(vDamp, own, vWorld.y);

        // Blocks along the rock's beds.
        float side     = 1.0 - smoothstep(0.6, 0.9, abs(normalize(vBedNormal).y));
        float strength = mix(QUIET, 1.0, vBroken) * vCalm * mix(0.6, 1.0, side);
        vec3  up       = worldSlope(vec3(0.0, 1.0, 0.0), dpdx, dpdy, dqdx, dqdy);
        vec3  slope    = rockSheets(vBedPos, vSeed, pixel, side, strength, broken, change, sunRise(up, n), sunShare);
        slope = worldSlope(slope, dpdx, dpdy, dqdx, dqdy);
        n     = normalize(n + slope - dot(slope, n) * n);

#ifdef GROUND
        // ---- Meeting the ground ----------------------------------------
        float amount = vSoil.a;
        float above  = vAbove;
        // The ground is only looked up where it can show: near it, and where soil may lie.
        float within = max(1.6 * MATERIAL * vBand + 1.0, amount > 0.0 ? 0.3 * vSize + 1.0 : 4.0);
        bool  lies   = amount > 0.0 && smoothN.y > 0.6;
        Patch under  = Patch(-1, ivec2(0), ivec2(0), ivec2(0), vec3(0.0));
        if (vSize > 0.0 && (above < within || lies)) under = patchAt(vRelPos.xz);
        if (under.ring >= 0) {
            ground = patchGround(under, groundFacet);
            above  = vRelPos.y + uCameraPos.y - ground.height;      // metres, straight up
            float broad  = worldNoise(0.25);
            float ragged = (worldNoise(0.5) - 0.5) * 1.5 + (worldNoise(2.0) - 0.5) * 0.5;

            float soft = yielding(ground.height, ground.colour.a, ground.loose, amount);
            if (soft > 0.0) {
                // All of it at the line of contact, then a ragged border that reaches higher where the rock lies flat.
                // Narrow, or it hangs before a wall like spray.
                float edge   = max(0.1 * vBand, rise);
                // Less far up a stone, which would else be more ground than stone.
                float reach  = MATERIAL * vBand * mix(0.25, 1.0, smoothstep(1.5, 8.0, vSize)) * mix(0.3, 1.1, broad) * mix(0.2, 0.75, smoothstep(0.1, 0.9, smoothN.y));
                float border = above - reach - ragged * min(0.35 * vBand, 1.0);
                // Never half there over a whole face, which would look like mist.
                float foot   = max(0.25 * vBand * smoothstep(0.5, 6.0, vSize), rise);
                blend = smoothstep(0.15, 0.7, soft) * max(1.0 - smoothstep(0.0, foot, above),
                                   1.0 - smoothstep(-edge, edge, border));
            }
            if (amount <= 0.0) {
                bounce = (1.0 - soft) * (1.0 - smoothstep(0.0, 4.0, above)) * clamp(0.7 - 0.7 * n.y, 0.0, 1.0);
            }
            SoilPlace place = soilPlace(under.ring,
                                        (vRelPos.xz - uRings[under.ring].xy) / uRings[under.ring].z + float(NV / 2));
            soil       = soilAt(place, ground.normal, ground.damp, footprint);
            soilColour = soil.colour;
            // Bare rock has no soil to leave on a ledge.
            amount *= 1.0 - smoothstep(0.5, 0.9, ground.colour.a);
        }
        if (vSize > 0.0 && lies) {
            float ragged = (worldNoise(1.0) - 0.5) * 1.3 + (worldNoise(4.0) - 0.5) * 0.7;
            top = smoothstep(0.76, 0.88, smoothN.y + ragged * 0.14 + (worldNoise(0.25) - 0.5) * 0.2)
                * min(amount * TOP_SOIL, 1.0);
        }
#endif
    }

    vec3 lit = sunAndSky(n, sunShare) * baseColor;
    lit *= 1.0 + bounce * smoothstep(0.0, 0.4, uSunDir.y) * soilColour * 0.45;
    if (top > 0.0) lit = mix(lit, sunAndSky(surface, 1.0) * soilColour, top);
#ifdef GROUND
    if (blend > 0.0) {
        // Coloured and lit as the terrain does it at the same place, so that the two meet without a seam.
        vec3 world = vec3(vWorld.x + float(anchor.x), vRelPos.y + uCameraPos.y, vWorld.z + float(anchor.z));
        lit = mix(lit, landscape(world, ground.normal, groundFacet, soil.colour, soil.normal, ground.colour.a,
                                 ground.damp, across, pixel), blend);
    }
#endif
    // ---- Atmospheric haze -----------------------------------------------
    float haze   = 1.0 - exp(-max(0.0, vDepth - uHazeStart) * uHazeDensity);
    vec3  result = mix(lit, horizonColor(uTimeOfDay), clamp(haze, 0.0, 1.0));

#ifdef FADING
    // Screen door: each pixel has its own fixed threshold, so a rock dissolves without any of it flickering.
    // Only in the program of the rocks that need it: a discard keeps the GPU from skipping hidden pixels early.
    if (vFadeTint.x <= fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))))) {
        discard;
    }
#endif
    outColor = vec4(result, 1.0);
}
