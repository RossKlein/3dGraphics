#version 460 core
#include "common/frame.glsl"

// Defines supplied by TerrainShader:
//   RING_VERTS, RING_SKIRT_STEPS

// ---- Clipmap constants -----------------------------------------------
const int NV = RING_VERTS;   // vertices per side (= texture dimension)
const int NQ = NV - 1;       // quads per side

// ---- Skirt vertex ID layout ------------------------------------------
//
// Regular grid: vid in [0, NV*NV)
//   ix = vid / NV,  iz = vid % NV
//
// Outer skirt: vid in [OUTER_BASE, OUTER_BASE + 4*NV)
//   4 edges × NV sunk copies, facing INWARD (toward ring center / player).
//   local = vid - OUTER_BASE,  edge = local / NV,  j = local % NV
//     edge 0 (top,    iz=0  ): ix=j,   iz=0
//     edge 1 (bottom, iz=NQ ): ix=j,   iz=NQ
//     edge 2 (left,   ix=0  ): ix=0,   iz=j
//     edge 3 (right,  ix=NQ ): ix=NQ,  iz=j
//
const int OUTER_BASE = NV * NV;

// ---- Inputs ----------------------------------------------------------
// No vertex attributes — all geometry derived from gl_VertexID.

// ---- Uniforms --------------------------------------------------------

uniform sampler2D heightTex;     // R32F: metres above sea level (NV×NV)
uniform sampler2D colourTex;     // RGBA8: rgb = soil, a = rock (NV×NV)

uniform int   texOriginX;        // toroidal column offset: ring ix=0 → texture col texOriginX
uniform int   texOriginY;        // toroidal row offset:    ring iz=0 → texture row texOriginY

uniform vec2  ringCenter;        // camera-relative XZ of ring center
uniform float ringStep;          // world units per cell

// World step-coordinates of ring cell (ix=0, iz=0) — used for the world position.
uniform int   ringOriginStepX;
uniform int   ringOriginStepY;

// ---- Outputs ---------------------------------------------------------

out vec3  vRelPos;      // camera-relative, world axes
out vec3  vNormal;      // smooth
out vec3  vSoil;
out float vRock;
out vec2  vWorldXZ;     // metres
out float vHeight;      // metres above sea level
out float vDepth;

// ---- Toroidal fetch --------------------------------------------------

// Texel of ring cell (sx, sz), clamped to the ring boundary.
// Clamp prevents incorrect toroidal wrapping when sampling neighbours at the edge.
ivec2 texel(int sx, int sz) {
    sx = clamp(sx, 0, NQ);
    sz = clamp(sz, 0, NQ);
    return ivec2((texOriginX + sx) & (NV - 1),
                 (texOriginY + sz) & (NV - 1));
}

float fetchHeight(int sx, int sz) {
    return texelFetch(heightTex, texel(sx, sz), 0).r;
}

// ---- Main ------------------------------------------------------------

void main() {
    int vid = gl_VertexID;
    int ix, iz;
    float skirtOffset = 0.0;  // positive = sink down; zero for regular grid

    // ---- Decode vertex ID ------------------------------------------------
    if (vid < OUTER_BASE) {
        // Regular grid vertex
        ix = vid / NV;
        iz = vid % NV;
    } else {
        // Outer-perimeter skirt vertex (faces inward, toward the player)
        int local = vid - OUTER_BASE;
        int edge  = local / NV;
        int j     = local % NV;
        if      (edge == 0) { ix = j;   iz = 0;  }   // top    (iz=0)
        else if (edge == 1) { ix = j;   iz = NQ; }   // bottom (iz=NQ)
        else if (edge == 2) { ix = 0;   iz = j;  }   // left   (ix=0)
        else                { ix = NQ;  iz = j;  }   // right  (ix=NQ)
        // Depth proportional to cell size so coarser rings cover bigger height gaps.
        skirtOffset = ringStep * RING_SKIRT_STEPS;
    }

    // ---- Sample height + colour ------------------------------------------
    float h     = fetchHeight(ix, iz);
    vec4 ground = texelFetch(colourTex, texel(ix, iz), 0);

    // ---- Camera-relative world position ----------------------------------
    float wx = ringCenter.x + float(ix - NV / 2) * ringStep;
    float wz = ringCenter.y + float(iz - NV / 2) * ringStep;
    float wy = h - uCameraPos.y - skirtOffset;

    // ---- Normal from central differences (shared by skirt and grid) ------
    // Skirt vertices inherit the normal of their corresponding edge vertex,
    // which is good enough — skirts are only visible at near-zero angles.
    float hL = fetchHeight(ix - 1, iz);
    float hR = fetchHeight(ix + 1, iz);
    float hB = fetchHeight(ix, iz - 1);
    float hF = fetchHeight(ix, iz + 1);

    vec3 tx = vec3(2.0 * ringStep, hR - hL, 0.0);
    vec3 tz = vec3(0.0, hF - hB, 2.0 * ringStep);
    vec3 n  = normalize(cross(tz, tx));

    // ---- Output ----------------------------------------------------------
    vec4 viewPos = uView * vec4(wx, wy, wz, 1.0);
    gl_Position  = uProjection * viewPos;

    vRelPos  = vec3(wx, wy, wz);
    vNormal  = n;
    vSoil    = ground.rgb;
    vRock    = ground.a;
    // From whole steps, so that a point has the same value however the ring has scrolled.
    vWorldXZ = vec2(ivec2(ringOriginStepX + ix, ringOriginStepY + iz)) * ringStep;
    vHeight  = h;
    vDepth   = length(viewPos.xyz);
}
