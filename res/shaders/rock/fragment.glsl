#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
#include "common/light.glsl"
#include "common/rock.glsl"
#include "common/landscape.glsl"
#ifdef GROUND
#include "common/ground.glsl"
#endif

// Defines supplied by RockShader:
//   ROCK_LIGHT, ROCK_DARK, DRY_LIGHT, DRY_DARK, SAND, TEAL  (vec3)
//   and for rocks in the ground GROUND, LOD_COUNT, RING_VERTS

// ---- Strength --------------------------------------------------------

const float MATERIAL = 1.0;   // of the band above the ground: how high the ground's own material comes up a rock
const float TOP_SOIL = 1.0;   // how much of the soil a rock was laid with lies on its ledges and top

// ---- Inputs from vertex shader ---------------------------------------

in vec3  vRelPos;       // camera-relative, world axes
in vec3  vNormal;
in vec3  vLocal;        // metres in the mesh's own space
in vec3  vSurface;      // tone, crack, open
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

// Metres.  A whole multiple of 4096, so that the cells of the noise below stay the same when it moves.
layout(location = 4) uniform ivec3 anchor;

out vec4 outColor;

// ---- Noise ------------------------------------------------------------

// Noise fixed to the world, with cells of 1 / perMetre metres; perMetre times 4096 must be whole.
float worldNoise(float perMetre) {
    return rockNoiseAt(vWorld * perMetre, ivec3(vec3(anchor) * perMetre));
}

// ---- Main -----------------------------------------------------------

void main() {
    float tint = vFadeTint.y;
    vec3  n    = normalize(vNormal);
    float open = vSurface.z;
    vec3  baseColor;

    // How much of this pixel is soil lying on the rock, and how much is the ground itself running up it.
    float top   = 0.0;
    float blend = 0.0;
    vec3  soilColour = vSoil.rgb;
    float bounce = 0.0;     // light thrown up from bright sand
    float yields = 0.0;     // how far rock and ground run into each other here

    // Metres of surface that one pixel covers.  Taken here, where all pixels of a block still do the same.
    float pixel = max(length(dFdx(vRelPos)), length(dFdy(vRelPos)));
    float rise  = fwidth(vAbove);
    float across = length(fwidth(vWorld.xz));      // metres of map that one pixel covers
    vec3  facet = normalize(cross(dFdx(vRelPos), dFdy(vRelPos)));
    // Where the foot has run out, the normals of the mesh no longer fit it.
    // Turned to the eye and not to the mesh's normal, which a face that has run out may have left far behind.
    n = normalize(mix(n, dot(facet, vRelPos) > 0.0 ? -facet : facet, vMoved));
    vec3  surface = n;
#ifdef GROUND
    Ground ground;
    vec3   groundFacet;
#endif

    if (tint > 0.5) {
        baseColor = tint > 1.5 ? TEAL : SAND;
    } else {
        vec3 smoothN = n;
        // By where the pixel is in the world, so that bands and patches run on from rock to rock and into the ground.
        vec3 world = vWorld + vec3(anchor);
        baseColor = rockColour(vSurface.x, world, vDamp);

        // Soft dark beds weather round; hard ones break sharp.
        vec3  shade;
        // Only the very largest rocks are of the size of mountains.
        n = rockDetail(vWorld, anchor, n, pixel, mix(0.6, 1.0, vSurface.x), step(60.0, vSize), shade);

        // Creases: what sees little of the sky is darker, and cracks darker still, though never black.
        baseColor *= shade * pow(1.0 - 0.7 * vSurface.y, 1.0 / 2.2) * mix(0.68, 1.0, smoothstep(0.25, 0.9, open));
        open *= mix(0.75, 1.0, open);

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

            float soft = yielding(ground.height, ground.colour, amount);
            yields = soft;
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
                // Sand and shingle end against rock in a sharp line, below which it stays damp.
                float hard = 1.0 - soft;
                bounce = hard * (1.0 - smoothstep(0.0, 4.0, above)) * clamp(0.7 - 0.7 * n.y, 0.0, 1.0);
                float foot = 1.0 - smoothstep(0.0, max(rise, 0.02),
                                              above - min(0.04 * vSize, 0.5) - 0.08 * ragged);
                baseColor *= 1.0 - 0.22 * hard * foot;
            }
            soilColour = ground.colour.rgb;
            // Bare rock has no soil to leave on a ledge.
            amount *= 1.0 - smoothstep(0.5, 0.9, ground.colour.a);
        }
        if (vSize > 0.0) {
            // A rock darkens where the ground keeps the sky from it.
            // Less so where the two run into each other, or the shadow would outline what should have no line.
            // No further up than the ground is looked up, or the shadow would jump where that ends.
            open *= mix(mix(0.65, 0.92, yields), 1.0, smoothstep(0.0, min(0.22 * vSize, 1.6 * vBand), above));
            if (lies) {
                float ragged = (worldNoise(1.0) - 0.5) * 1.3 + (worldNoise(4.0) - 0.5) * 0.7;
                top = smoothstep(0.76, 0.88, smoothN.y + ragged * 0.14 + (worldNoise(0.25) - 0.5) * 0.2)
                    * min(amount * TOP_SOIL, 1.0);
            }
        }
        if (top > 0.0) soilColour *= 0.92 + 0.16 * landGrain(world.xz);
#endif
    }

    vec3 lit = (tint > 0.5 ? sunAndSky(n, open) : rockLight(n, open)) * baseColor;
    lit *= 1.0 + bounce * smoothstep(0.0, 0.4, uSunDir.y) * soilColour * 0.45;
    if (top > 0.0) lit = mix(lit, sunAndSky(surface, 1.0) * soilColour, top);
#ifdef GROUND
    if (blend > 0.0) {
        // Coloured and lit as the terrain does it at the same place, so that the two meet without a seam.
        vec3 world = vec3(vWorld.x + float(anchor.x), vRelPos.y + uCameraPos.y, vWorld.z + float(anchor.z));
        lit = mix(lit, landscape(world, ground.normal, groundFacet, ground.colour.rgb, ground.colour.a, ground.damp,
                                 across, pixel), blend);
    }
#endif
    // ---- Atmospheric haze -----------------------------------------------
    float haze   = 1.0 - exp(-max(0.0, vDepth - uHazeStart) * uHazeDensity);
    vec3  result = mix(lit, horizonColor(uTimeOfDay), clamp(haze, 0.0, 1.0));

    // Screen door: each pixel has its own fixed threshold, so a rock dissolves without any of it flickering.
    if (vFadeTint.x < 1.0
            && vFadeTint.x <= fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))))) {
        discard;
    }
    outColor = vec4(result, 1.0);
}
