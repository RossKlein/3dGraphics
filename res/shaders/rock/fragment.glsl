#version 460 core
#include "common/frame.glsl"
#include "common/rock.glsl"
#include "common/sandstone.glsl"
#ifdef FADING
#include "common/dither.glsl"
#endif
#ifdef GROUND
#include "common/stone.glsl"
#include "common/bare.glsl"
#include "common/ground.glsl"
#include "common/landscape.glsl"
#include "common/soil.glsl"
#include "grass/noise.glsl"
#include "grass/crest.glsl"
#include "grass/cover.glsl"
#endif

// Defines supplied by RockShader:
//   SAND, TEAL  (vec3)
//   and for rocks in the ground GROUND, LOD_COUNT, RING_VERTS
//   and for those of them that are dissolving FADING

#ifdef FADING
// The depth of these is there already, so only what is in front is lit.
layout(early_fragment_tests) in;
#endif

// ---- Strength --------------------------------------------------------

const float MATERIAL = 1.0;   // of the band above the ground: how high the ground's own material comes up a rock
const float TOP_SOIL = 1.0;   // how much of the soil a rock was laid with lies on its ledges and top
const vec2  TOP_FLAT = vec2(0.62, 1.02);  // height of the broad normal from which there is some, and all of it
const float TOP_BLADES = 0.32; // metres across of the flecks that the blades there belong to, as those of grass
const float TOP_SPECKS = 1.5; // how much small specks stand out where it thins out
const float TOP_LESS = 0.12;  // how much later that is where there is hardly any soil
// Metres across from which on a rock is no longer darkened by what is close, and from which on not at all.  Those of mountains gain and
// lose detail all the time as one flies, and their gaps with it: the darkness in them would come and go.  Smaller ones need it to lie on the ground.
const vec2  UNDARKENED = vec2(4.0, 8.0);

// ---- Inputs from vertex shader ---------------------------------------

in vec3  vRelPos;       // camera-relative, world axes
in vec3  vNormal;
in vec3  vBedPos;       // metres in the rock's own space, as it was before any bending, y across its beds
in vec3  vBedNormal;    // the mesh's normal there
in vec3  vWorld;        // metres from the anchor

in float vAbove;        // metres over the ground, very many where there is none to be had
in float vMoved;        // 0 to 1: how far the surface has left the shape that its normals are of

flat in mat3 vTurn;
flat in float vSize;        // metres across, 0 for no ground
flat in float vBand;        // metres above the ground in which rock and ground run into each other
flat in vec4 vSoil;         // gamma-encoded colour, amount
flat in float vTint;        // 0 = rock, 1 = plain sand, 2 = plain teal
flat in float vDamp;        // of the climate, 0 to 1
flat in int  vSeed;         // tells one rock from another, the same wherever the camera is
#ifdef GROUND
in vec3      vBroad;        // normal without a jump at sharp edges, for what lies over them
flat in int  vStone;        // which of the world's stones it is of
flat in float vWhite;       // how white that is, 0 for red to 1
flat in int  vPlate;        // 1 for a plate, whose stone is laid out as the ground's
#endif
#ifdef FADING
flat in vec2 vShare;        // from and to which threshold of the dither this copy has the pixels
#endif

// Metres.  A whole multiple of 4096, so that the cells of the noise below stay the same when it moves.
layout(location = 4) uniform ivec3 anchor;

#include "common/surface.glsl"

// ---- Noise ------------------------------------------------------------

// Noise fixed to the world, with cells of 1 / perMetre metres; perMetre times 4096 must be whole.
float worldNoise(float perMetre) {
    return rockNoiseAt(vWorld * perMetre, ivec3(vec3(anchor) * perMetre));
}

// ---- The stone of a rock ----------------------------------------------

// A slope in the space of the pattern, as the world's: the gradient along the surface of what has that gradient there.
// Followed from pixel to pixel, so that it holds however the surface was turned, bent or drawn out on its way.
vec3 worldSlope(vec3 slope, vec3 dpdx, vec3 dpdy, vec3 dqdx, vec3 dqdy) {
    vec3 face = cross(dpdx, dpdy);
    return (dot(slope, dqdx) * cross(dpdy, face) + dot(slope, dqdy) * cross(face, dpdx))
           / max(dot(face, face), 1e-30);
}

// ---- Main -----------------------------------------------------------

void main() {
    float tint = vTint;
    vec3  n    = normalize(vNormal);
    vec3  baseColor;

    // How much of this pixel is soil lying on the rock, and how much is the ground itself running up it.
    float top   = 0.0;
    float blend = 0.0;
    vec3  soilColour = vSoil.rgb;
    float bounce = 0.0;     // light thrown up from bright sand

    // Metres of surface that one pixel covers.  Taken here, where all pixels of a block still do the same.
    vec3  dpdx  = dFdx(vRelPos), dpdy = dFdy(vRelPos);
    vec3  dqdx  = dFdx(vBedPos), dqdy = dFdy(vBedPos);
    float pixel = max(length(dpdx), length(dpdy));
    float rise  = fwidth(vAbove);
    float across = length(fwidth(vWorld.xz));      // metres of map that one pixel covers
    // As the terrain measures it, or the soil would not be the same as its own where the two meet.
    float footprint = max(length(dFdx(vRelPos.xz)), length(dFdy(vRelPos.xz)));
    vec3  facet = normalize(cross(dpdx, dpdy));
    if (dot(facet, vRelPos) > 0.0) facet = -facet;
    // Where the foot has run out, the normals of the mesh no longer fit it.
    // Turned to the eye and not to the mesh's normal, which a face that has run out may have left far behind.
    n = normalize(mix(n, facet, vMoved));
    vec3  surface = n;
#ifdef GROUND
    Ground ground;
    vec3   groundFacet;
    Soil   soil;
    int    ring = ringOver(vRelPos.xz);
#endif

    if (tint > 0.5) {
        baseColor = tint > 1.5 ? TEAL : SAND;
    } else {
        vec3 smoothN = n;
        float own = float(vSeed) / 8388608.0 - 1.0;
        float steep = smoothstep(0.75, 0.45, n.y);
#ifndef GROUND
        // On show, where rocks have no texture: white left of the middle, red right of it.
        baseColor = sandstoneColour(1.0 - vDamp, vWorld, steep, 0.0, own, 0.0, length(vRelPos));
#endif

#ifdef GROUND
        // The stone, in the rock's own space, or in the world for what is a skin of the ground.
        vec4  face;
        float white = vWhite;
        if (vPlate == 1) {
            GroundRock here = GroundRock(vStone, 0, 0.0, vWhite);
            if (ring >= 0) here = groundRock(ring, cellOf(ring, vRelPos.xz), vWorld.xz + vec2(anchor.xz));
            face  = groundRockFace(here, vRelPos, n, dpdx, dpdy);
            white = here.white;
        } else {
            face = stoneSurface(vStone, uint(vSeed), true, vBedPos, vBedPos, normalize(vBedNormal), dqdx, dqdy,
                                length(vRelPos));
            face.xyz = worldSlope(face.xyz, dpdx, dpdy, dqdx, dqdy);
        }
        baseColor = sandstoneColour(white, vWorld + vec3(anchor), steep, face.w, own, vDamp, length(vRelPos));
        baseColor *= rockWet(ring, ring < 0 ? vec2(0.0) : cellOf(ring, vRelPos.xz), vRelPos, vWorld + vec3(anchor));
        n = normalize(n - face.xyz + dot(face.xyz, n) * n);
        baseColor *= 1.0 + face.w;

        // ---- Meeting the ground ----------------------------------------
        float amount = vSoil.a;
        float above  = vAbove;
        // The ground is only looked up where it can show: near it, and where soil may lie.
        float within = max(1.6 * MATERIAL * vBand + 1.0, amount > 0.0 ? 0.3 * vSize + 1.0 : 4.0);
        bool  lies   = amount > 0.0 && vBroad.y > TOP_FLAT.x * length(vBroad);
        SoilPlace place;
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
            place = soilPlace(under.ring,
                                        (vRelPos.xz - uRings[under.ring].xy) / uRings[under.ring].z + float(NV / 2),
                                        vRelPos.y + uCameraPos.y, dpdx.xz, dpdy.xz);
            lushHere   = ground.lush;
            awayHere   = length(vRelPos.xz - uMiddle.xy);
            // Bare rock has no soil to leave on a ledge.
            amount *= 1.0 - smoothstep(0.5, 0.9, ground.colour.a);
        }
        float full  = min(amount * TOP_SOIL, 1.0), share = 0.0;
        // By the broad normal: the other jumps at a sharp edge, and the soil would end there in a line.
        if (lies) share = smoothstep(TOP_FLAT.x + TOP_LESS * (1.0 - full), TOP_FLAT.y, normalize(vBroad).y) * mix(0.55, 1.0, full);
        // The soil is most of the work, so it waits until it is known that any of it shows.
        if (under.ring >= 0 && (blend > 0.0 || bounce > 0.0 || (vSize > 0.0 && share > 0.0))) {
            soil       = soilAt(place, ground.normal, ground.damp, footprint);
            grassOver(soil, place, ground.normal, vRelPos, footprint);
            soilColour = soil.colour;
        }
        if (vSize > 0.0 && share > 0.0) {
            // Small specks in the fade, as in those of the ground
            // and as there none, but single blades in a shorter fade, for what grows
            bool  grown  = under.ring >= 0 && ground.loose < 0.5;
            if (grown) share = clamp(0.5 + (share - 0.5) * 1.5, 0.0, 1.0);
            float specks = grown ? 0.0
                    : 0.6 * (worldNoise(8.0) - 0.5) * (1.0 - smoothstep(0.06, 0.19, pixel))
                    + 0.4 * (worldNoise(2.0) - 0.5) * (1.0 - smoothstep(0.2, 0.6, pixel));
            share = clamp(share + 4.0 * TOP_SPECKS * share * (1.0 - share) * specks, 0.0, 1.0);
            top = share * smoothstep(0.0, 0.1, full);
            float seen = grown ? soilBladesSeen(TOP_BLADES, footprint) : 0.0;
            if (seen > 0.0) {
                // The soil itself ends sooner, and blades lie out over the stone.  In red is what they cover.
                float whole = smoothstep(0.6, 0.95, share);
                vec3  dust  = vec3(0.0), shade = soil.blade;
                soilDust(place, TOP_BLADES, vec3(1.0), share, 1.0 - whole, 130, footprint, dust);
                soilDust(place, TOP_BLADES, soil.blade, share, 1.0 - whole, 130, footprint, shade);
                float cover = min(dust.r, 1.0);
                soilColour = mix(soilColour, shade, seen * cover * (1.0 - whole));
                top = mix(top, max(whole, cover), seen);
            }
            // Where it is thin, the shape of the stone shows through it.
            surface = normalize(mix(n, surface, full));
        }
#endif
    }

    // The stone, what lies on it and the ground at its foot become one material, which is then lit as one.
    vec3  colour  = baseColor * (1.0 + bounce * smoothstep(0.0, 0.4, uSunDir.y) * soilColour * 0.45);
    float darkens = mix(1.0 - smoothstep(UNDARKENED.x, UNDARKENED.y, vSize), 1.0, top);
    if (top > 0.0) {
        colour = mix(colour, soilColour, top);
        n      = normalize(mix(n, surface, top));
    }
#ifdef GROUND
    if (blend > 0.0) {
        // As the terrain has it at the same place, so that the two meet without a seam.
        vec3 world = vec3(vWorld.x + float(anchor.x), vRelPos.y + uCameraPos.y, vWorld.z + float(anchor.z));
        Land land  = landscape(world, ground.normal, groundFacet, soil.colour, soil.normal, ground.colour.a,
                               ground.damp, across, ring, cellOf(ring, vRelPos.xz), vRelPos, dpdx, dpdy);
        colour  = mix(colour, land.colour, blend);
        n       = normalize(mix(n, land.normal, blend));
        darkens = mix(darkens, 1.0 - land.bare, blend);
    }
#endif
#ifdef FADING
    // Of the two levels that a rock is drawn in, one is not to cover pixels of the other where both are as far off.
    if (!ditheredIn(vShare, gl_FragCoord.xy)) discard;
#endif
    writeSurface(Surface(colour, n, facet, AS_PLAIN, 0.0, darkens));
}
