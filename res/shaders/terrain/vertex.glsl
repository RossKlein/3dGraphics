#version 460 core
#include "common/frame.glsl"
#include "common/ground.glsl"

// Defines supplied by TerrainShader:
//   RING_VERTS, RING_SKIRT_STEPS, LOD_COUNT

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

uniform int ring;                // which level this is

// ---- Outputs ---------------------------------------------------------

out vec3  vRelPos;      // camera-relative, world axes
out vec3  vNormal;      // smooth
out vec2  vCell;        // in the ring's cells
flat out int vRing;
out float vRock;
out float vDamp;
out vec2  vWorldXZ;     // metres
out float vHeight;      // metres above sea level
out float vDepth;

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
        skirtOffset = uRings[ring].z * RING_SKIRT_STEPS;
    }

    // ---- Ground, morphed towards the coarser ring -------------------------
    // Skirt vertices take the ground of their edge vertex, which is good enough: skirts are only visible at
    // near-zero angles.
    ivec2  cell   = ivec2(ix, iz);
    vec2   at     = ringPosition(ring, cell);
    ivec2  step   = uRingOrigins[ring].xy + cell;   // world step
    Ground ground = ringGround(ring, cell);
    float  wy     = ground.height - uCameraPos.y - skirtOffset;

    // ---- Output ----------------------------------------------------------
    vec4 viewPos = uView * vec4(at.x, wy, at.y, 1.0);
    gl_Position  = uProjection * viewPos;

    vRelPos  = vec3(at.x, wy, at.y);
    vNormal  = ground.normal;
    vCell    = vec2(cell);
    vRing    = ring;
    vRock    = ground.colour.a;
    vDamp    = ground.damp;
    // From whole steps, so that a point has the same value however the ring has scrolled.
    vWorldXZ = vec2(step) * uRings[ring].z;
    vHeight  = ground.height;
    vDepth   = length(viewPos.xyz);
}
