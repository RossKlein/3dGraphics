#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
#include "common/light.glsl"
#include "common/rock.glsl"

// Defines supplied by RockShader:
//   ROCK_LIGHT, ROCK_DARK, DRY_LIGHT, DRY_DARK, SAND, TEAL  (vec3)

// ---- Inputs from vertex shader ---------------------------------------

in vec3  vRelPos;       // camera-relative, world axes
in vec3  vNormal;
in vec3  vLocal;        // metres in the mesh's own space
in vec3  vSurface;      // tone, crack, open
in vec3  vWorld;        // metres from the anchor
in float vDepth;

flat in mat3 vTurn;
flat in vec4 vFoot;         // camera-relative point of the ground under the origin; w: metres across, 0 for no ground
flat in vec3 vGround;       // normal of that ground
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

// The terrain's grain, so that soil on a rock is mottled like the soil around it.
float soilHash(ivec2 cell) {
    uint n = uint(cell.x) * 1597334677u ^ uint(cell.y) * 3812015801u;
    n = (n ^ (n >> 15u)) * 2246822519u;
    return float(n >> 8u) / 16777216.0;
}

float soilGrain() {
    vec2  p      = vWorld.xz / 4.0;
    vec2  corner = floor(p);
    ivec2 c      = ivec2(corner) + anchor.xz / 4;
    vec2  f      = p - corner;
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(soilHash(c),               soilHash(c + ivec2(1, 0)), f.x),
               mix(soilHash(c + ivec2(0, 1)), soilHash(c + ivec2(1, 1)), f.x), f.y);
}

// ---- Main -----------------------------------------------------------

void main() {
    float tint = vFadeTint.y;
    vec3  n    = normalize(vNormal);
    float open = vSurface.z;
    vec3  baseColor;

    // How much of this pixel is soil, and how much of that has crept up from the ground.
    float soil  = 0.0;
    float creep = 0.0;
    vec3  soilNormal = n;
    float bounce = 0.0;     // light thrown up from bright sand

    // Metres of surface that one pixel covers.  Taken here, where all pixels of a block still do the same.
    float pixel = max(length(dFdx(vRelPos)), length(dFdy(vRelPos)));
    float rise  = fwidth(dot(vRelPos - vFoot.xyz, vGround) / vGround.y);

    if (tint > 0.5) {
        baseColor = tint > 1.5 ? TEAL : SAND;
    } else {
        vec3 smoothN = n;
        // By where the pixel is in the world, so that bands and patches run on from rock to rock and into the ground.
        vec3 world = vWorld + vec3(anchor);
        baseColor = rockColour(vSurface.x, world, vDamp);

        // Soft dark beds weather round; hard ones break sharp.
        vec3  shade;
        n = rockDetail(vWorld, anchor, n, pixel, mix(0.6, 1.0, vSurface.x), shade);

        // Creases: what sees little of the sky is darker, and cracks darker still, though never black.
        baseColor *= shade * pow(1.0 - 0.7 * vSurface.y, 1.0 / 2.2) * mix(0.68, 1.0, smoothstep(0.25, 0.9, open));
        open *= mix(0.75, 1.0, open);

        float size = vFoot.w;
        if (size > 0.0) {
            // ---- Meeting the ground ------------------------------------
            float above  = dot(vRelPos - vFoot.xyz, vGround) / vGround.y;   // metres, straight up
            float amount = vSoil.a;
            // The ragged edges are only looked up where soil or a damp foot can be.
            bool  near   = above < 0.3 * size + 1.0 || smoothN.y > 0.6;
            float broad  = near ? worldNoise(0.25) : 0.5;
            float ragged = near ? (worldNoise(1.0) - 0.5) * 1.3 + (worldNoise(4.0) - 0.5) * 0.7 : 0.0;

            // A rock darkens where the ground keeps the sky from it.
            open *= mix(0.65, 1.0, smoothstep(0.0, 0.22 * size, above));

            if (amount > 0.0) {
                float height = size * mix(0.06, 0.15, broad) * (0.5 + 0.5 * amount);
                float border = above - height - ragged * min(0.08 * size, 0.9);
                float soft   = max(0.012 * size, rise);
                float has    = smoothstep(0.0, 0.15, amount);
                creep = (1.0 - smoothstep(-soft, soft, border)) * has;
                float top = smoothstep(0.76, 0.88, smoothN.y + ragged * 0.14 + (broad - 0.5) * 0.2) * amount;
                soil = max(creep, top);
                // Lit as the ground is where it comes up from it, and as the rock lies where it has settled on top.
                soilNormal = normalize(mix(smoothN, vGround, creep));
            } else {
                // Sand and shingle end against rock in a sharp line, below which it stays damp.
                bounce = (1.0 - smoothstep(0.0, 4.0, above)) * clamp(0.7 - 0.7 * n.y, 0.0, 1.0);
                float foot = 1.0 - smoothstep(0.0, max(rise, 0.02),
                                              above - min(0.04 * size, 0.5) - 0.08 * ragged);
                baseColor *= 1.0 - 0.22 * foot;
            }
        }
    }

    vec3 lit = (tint > 0.5 ? sunAndSky(n, open) : rockLight(n, open)) * baseColor;
    lit *= 1.0 + bounce * smoothstep(0.0, 0.4, uSunDir.y) * vSoil.rgb * 0.45;
    if (soil > 0.0) {
        // As the terrain colours and lights its soil, so that the two meet without a seam.
        vec3 ground = vSoil.rgb * (0.92 + 0.16 * soilGrain());
        lit = mix(lit, sunAndSky(soilNormal, 1.0) * ground, soil);
    }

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
