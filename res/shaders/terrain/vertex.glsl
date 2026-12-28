#version 460 core
#include "common/frame.glsl"
#include "common/ground.glsl"

// Defines supplied by TerrainShader:
//   RING_VERTS, LOD_COUNT

// ---- Inputs ----------------------------------------------------------
// No vertex attributes — all geometry derived from gl_VertexID, which is ix * RING_VERTS + iz.

// ---- Uniforms --------------------------------------------------------

uniform int ring;                // which level this is

// ---- Outputs ---------------------------------------------------------

out vec3  vRelPos;      // camera-relative, world axes
out vec3  vNormal;      // smooth
out vec2  vCell;        // in the ring's cells
flat out int vRing;
out float vRock;
out float vDamp;
out float vLush;
out vec2  vWorldXZ;     // metres
out float vHeight;      // metres above sea level

// The ground is drawn a second time where its depth is the very same.
invariant gl_Position;

// ---- Main ------------------------------------------------------------

void main() {
    // ---- Ground, morphed towards the coarser ring -------------------------
    ivec2  cell   = ivec2(gl_VertexID / NV, gl_VertexID % NV);
    vec2   at     = ringPosition(ring, cell);
    ivec2  step   = uRingOrigins[ring].xy + cell;   // world step
    Ground ground = ringGround(ring, cell);
    float  wy     = ground.height - uCameraPos.y;

    // ---- Output ----------------------------------------------------------
    vec4 viewPos = uView * vec4(at.x, wy, at.y, 1.0);
    gl_Position  = uProjection * viewPos;

    vRelPos  = vec3(at.x, wy, at.y);
    vNormal  = ground.normal;
    vCell    = vec2(cell);
    vRing    = ring;
    vRock    = ground.colour.a;
    vDamp    = ground.damp;
    vLush    = ground.lush;
    // From whole steps, so that a point has the same value however the ring has scrolled.
    vWorldXZ = vec2(step) * uRings[ring].z;
    vHeight  = ground.height;
}
