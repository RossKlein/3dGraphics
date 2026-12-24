#version 460 core
#include "common/frame.glsl"
#include "common/hash.glsl"
#include "common/unpack.glsl"

// One mesh at a time, standing on no particular ground.

// Metres that the rock is taken to be higher than it is, for its colour: rocks on show stand at y = 0, where rock in
// a world is wet from the sea.
const float ABOVE_SEA = 40.0;

// ---- Inputs ----------------------------------------------------------

layout(location = 0) in vec3 aPosition;   // metres from the mesh's origin
layout(location = 1) in vec4 aPacked;     // normal and how broken, see common/unpack.glsl

// ---- Uniforms --------------------------------------------------------

layout(location = 0) uniform vec3  rockOffset;   // camera-relative position of the mesh's origin
layout(location = 1) uniform float rockScale;
layout(location = 2) uniform mat3  rockTurn;
layout(location = 3) uniform float flatTint;     // 0 = rock, 1 = plain sand, 2 = plain teal

// ---- Outputs ---------------------------------------------------------

out vec3  vRelPos;      // camera-relative, world axes
out vec3  vNormal;
out vec3  vBedPos;      // metres in the mesh's own space, so that detail stays on the rock; beds taken as level here
out vec3  vBedNormal;
out float vBroken;      // 0 on a big flat face to 1 where the rock is broken
out float vCalm;        // share of its relief that a plate keeps here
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
flat out int  vSeed;        // tells one rock from another

// ---- Main ------------------------------------------------------------

void main() {
    vec3 local  = aPosition * rockScale;
    vec3 rel    = rockOffset + rockTurn * local;
    vec3 normal = unpackNormal(aPacked);

    vec4 viewPos = uView * vec4(rel, 1.0);
    gl_Position  = uProjection * viewPos;

    vRelPos  = rel;
    vNormal    = rockTurn * normal;
    vBedPos    = local;
    vBedNormal = normal;
    vBroken    = unpackBroken(aPacked);
    vCalm      = 1.0;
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
    // From where it stands, off the round numbers that rows are laid out on.
    ivec2 stands = ivec2(floor((uCameraPos.xz + rockOffset.xz) * 0.5 + 0.317));
    vSeed     = int(rockHash(ivec3(stands, 0)) * 16777216.0);
}
