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

// ---- Morphing to the next coarser ring --------------------------------
// Over its outer part a ring slides vertically onto the surface of the next coarser one, so that the two meshes are
// one surface where they meet.  Both distances are in cells of the finer ring, measured from the camera along the
// longer axis, so the morph moves smoothly as the camera does, not in jumps as rings recentre.
// END: the finer ring reaches at least 126.5 cells from the camera and the coarser ring's hole begins at least 125
// cells out, so wherever both are drawn the morph is complete.
const float MORPH_START = 98.0;
const float MORPH_END   = 123.0;

// ---- Inputs ----------------------------------------------------------
// No vertex attributes — all geometry derived from gl_VertexID.

// ---- Uniforms --------------------------------------------------------

uniform sampler2D heightTex;     // RG32F: metres above sea level, dampness of the climate (NV×NV)
uniform sampler2D colourTex;     // RGBA8: rgb = soil, a = rock (NV×NV)
uniform sampler2D coarseHeightTex;   // the same two of the next coarser ring
uniform sampler2D coarseColourTex;
uniform bool      morphs;            // false for the outermost ring, which has no coarser one

uniform int   texOriginX;        // toroidal column offset: ring ix=0 → texture col texOriginX
uniform int   texOriginY;        // toroidal row offset:    ring iz=0 → texture row texOriginY

uniform vec2  ringCenter;        // camera-relative XZ of ring center
uniform float ringStep;          // world units per cell

// World step-coordinates of ring cell (ix=0, iz=0) — used for the world position and the coarser ring's texels.
uniform int   ringOriginStepX;
uniform int   ringOriginStepY;

// ---- Outputs ---------------------------------------------------------

out vec3  vRelPos;      // camera-relative, world axes
out vec3  vNormal;      // smooth
out vec3  vSoil;
out float vRock;
out float vDamp;
out vec2  vWorldXZ;     // metres
out float vHeight;      // metres above sea level
out float vDepth;

// ---- Ground -----------------------------------------------------------

struct Ground {
    float height;   // metres above sea level
    vec3  normal;
    vec4  colour;   // rgb = soil, a = rock
    float damp;
};

// Normal from the heights one spacing to either side in x (left, right) and in z (back, front).
vec3 slopeNormal(float hL, float hR, float hB, float hF, float spacing) {
    vec3 tx = vec3(2.0 * spacing, hR - hL, 0.0);
    vec3 tz = vec3(0.0, hF - hB, 2.0 * spacing);
    return normalize(cross(tz, tx));
}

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

Ground ownGround(int ix, int iz) {
    Ground g;
    g.height = fetchHeight(ix, iz);
    g.normal = slopeNormal(fetchHeight(ix - 1, iz), fetchHeight(ix + 1, iz),
                           fetchHeight(ix, iz - 1), fetchHeight(ix, iz + 1), ringStep);
    g.colour = texelFetch(colourTex, texel(ix, iz), 0);
    g.damp   = texelFetch(heightTex, texel(ix, iz), 0).g;
    return g;
}

// Coarser textures are addressed by the coarser level's own world step.  No clamp is needed: the finer ring lies well
// inside the coarser ring's window.
float fetchCoarseHeight(ivec2 p) {
    return texelFetch(coarseHeightTex, p & (NV - 1), 0).r;
}

Ground coarsePoint(ivec2 p) {
    Ground g;
    g.height = fetchCoarseHeight(p);
    g.normal = slopeNormal(fetchCoarseHeight(p - ivec2(1, 0)), fetchCoarseHeight(p + ivec2(1, 0)),
                           fetchCoarseHeight(p - ivec2(0, 1)), fetchCoarseHeight(p + ivec2(0, 1)), 2.0 * ringStep);
    g.colour = texelFetch(coarseColourTex, p & (NV - 1), 0);
    g.damp   = texelFetch(coarseHeightTex, p & (NV - 1), 0).g;
    return g;
}

Ground mixGround(Ground a, Ground b, float t) {
    return Ground(mix(a.height, b.height, t),
                  normalize(mix(a.normal, b.normal, t)),
                  mix(a.colour, b.colour, t),
                  mix(a.damp, b.damp, t));
}

// The coarser mesh at this ring's world step.  A finer vertex is on a coarser vertex, halfway along a coarser edge,
// or at a coarser quad's centre.  Quads are split along the diagonal from (0,1) to (1,0), which passes through that
// centre, so in every case the surface there is the mean of two coarser points and nothing needs interpolating:
// (0, odd z) and (odd x, 0) from the coarser point at or below.  They coincide when both steps are even.
Ground coarseGround(ivec2 step) {
    ivec2 c   = step >> 1;      // arithmetic shift: rounds down for negative steps too
    ivec2 odd = step & 1;
    Ground a = coarsePoint(c + ivec2(0, odd.y));
    Ground b = coarsePoint(c + ivec2(odd.x, 0));
    return mixGround(a, b, 0.5);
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

    // ---- Camera-relative position on the ground plane ---------------------
    float wx = ringCenter.x + float(ix - NV / 2) * ringStep;
    float wz = ringCenter.y + float(iz - NV / 2) * ringStep;

    // ---- Ground, morphed towards the coarser ring -------------------------
    // Skirt vertices take the ground of their edge vertex, which is good enough: skirts are only visible at
    // near-zero angles.
    ivec2  step   = ivec2(ringOriginStepX + ix, ringOriginStepY + iz);   // world step
    Ground ground = ownGround(ix, iz);
    if (morphs) {
        float d = max(abs(wx), abs(wz)) / ringStep;
        float t = smoothstep(MORPH_START, MORPH_END, d);
        if (t > 0.0) ground = mixGround(ground, coarseGround(step), t);
    }
    float wy = ground.height - uCameraPos.y - skirtOffset;

    // ---- Output ----------------------------------------------------------
    vec4 viewPos = uView * vec4(wx, wy, wz, 1.0);
    gl_Position  = uProjection * viewPos;

    vRelPos  = vec3(wx, wy, wz);
    vNormal  = ground.normal;
    vSoil    = ground.colour.rgb;
    vRock    = ground.colour.a;
    vDamp    = ground.damp;
    // From whole steps, so that a point has the same value however the ring has scrolled.
    vWorldXZ = vec2(step) * ringStep;
    vHeight  = ground.height;
    vDepth   = length(viewPos.xyz);
}
