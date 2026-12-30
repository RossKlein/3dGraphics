#version 460 core
#include "common/frame.glsl"
#include "common/unpack.glsl"

// A mesh of rock under the textures of a stone, which lie in the rock's own space, along its beds.

layout(location = 0) in vec3 aPosition;   // metres from the mesh's origin
layout(location = 1) in vec4 aPacked;     // normal, see common/unpack.glsl

layout(location = 0) uniform vec3  rockOffset;   // camera-relative position of the mesh's origin
layout(location = 1) uniform float rockScale;
layout(location = 2) uniform mat3  rockTurn;
layout(location = 3) uniform mat3  bedFrame;     // in the mesh's space; its second column is the beds' normal

out vec3 vRelPos;         // camera-relative, world axes
out vec3 vStonePos;       // metres in the frame of the beds, y across them
out vec3 vStoneNormal;

flat out mat3 vToWorld;   // from the frame of the beds to world axes

void main() {
    vec3 local = aPosition * rockScale;
    vec3 rel   = rockOffset + rockTurn * local;

    gl_Position  = uProjection * (uView * vec4(rel, 1.0));
    vRelPos      = rel;
    // the frame is a rotation, so its transpose takes into it
    vStonePos    = local * bedFrame;
    vStoneNormal = unpackNormal(aPacked) * bedFrame;
    vToWorld     = rockTurn * bedFrame;
}
