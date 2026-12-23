#version 460 core
#include "common/frame.glsl"

// One mesh at a time, standing on no particular ground.

// Metres that the rock is taken to be higher than it is, for its colour: rocks on show stand at y = 0, where rock in
// a world is wet from the sea.
const float ABOVE_SEA = 40.0;

// ---- Inputs ----------------------------------------------------------

layout(location = 0) in vec3 aPosition;   // metres from the mesh's origin
layout(location = 1) in vec4 aNormal;     // xyz; w is unused
layout(location = 2) in vec4 aSurface;    // tone, crack, open, spare

// ---- Uniforms --------------------------------------------------------

layout(location = 0) uniform vec3  rockOffset;   // camera-relative position of the mesh's origin
layout(location = 1) uniform float rockScale;
layout(location = 2) uniform mat3  rockTurn;
layout(location = 3) uniform float flatTint;     // 0 = rock, 1 = plain sand, 2 = plain teal

// ---- Outputs ---------------------------------------------------------

out vec3  vRelPos;      // camera-relative, world axes
out vec3  vNormal;
out vec3  vLocal;       // metres in the mesh's own space, so that detail stays on the rock however it is turned
out vec3  vSurface;     // tone, crack, open
out vec3  vWorld;       // metres from the anchor, which is the origin here; y above sea level
out float vDepth;

out float vAbove;       // metres over the ground, very many where there is none to be had
out float vMoved;       // 0 to 1: how far the surface has left the shape that its normals are of

flat out mat3 vTurn;
flat out float vSize;       // metres across, 0 for no ground
flat out float vBand;       // metres above the ground in which rock and ground run into each other
flat out vec4 vSoil;        // colour, amount
flat out vec2 vFadeTint;
flat out float vDamp;

// ---- Main ------------------------------------------------------------

void main() {
    vec3 local = aPosition * rockScale;
    vec3 rel   = rockOffset + rockTurn * local;

    vec4 viewPos = uView * vec4(rel, 1.0);
    gl_Position  = uProjection * viewPos;

    vRelPos  = rel;
    vNormal  = rockTurn * aNormal.xyz;
    vLocal   = local;
    vSurface = aSurface.xyz;
    vWorld   = uCameraPos + rel + vec3(0.0, ABOVE_SEA, 0.0);
    vDepth   = length(viewPos.xyz);

    vAbove    = 1e9;
    vMoved    = 0.0;
    vTurn     = rockTurn;
    vSize     = 0.0;
    vBand     = 0.0;
    vSoil     = vec4(0.0);
    vFadeTint = vec2(1.0, flatTint);
    // Rocks on show left of the middle are of the dry stone, the others of the humid one.
    vDamp     = step(0.0, uCameraPos.x + rockOffset.x);
}
