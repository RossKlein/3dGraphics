#version 460 core
#include "common/frame.glsl"

// ---- Inputs ----------------------------------------------------------

layout(location = 0) in vec3 aPosition;   // metres from the mesh's origin
layout(location = 1) in vec4 aNormal;     // xyz; w is unused
layout(location = 2) in vec4 aSurface;    // tone, crack, open, spare

// ---- Uniforms --------------------------------------------------------

layout(location = 0) uniform vec3  rockOffset;   // camera-relative position of the mesh's origin
layout(location = 1) uniform float rockScale;
layout(location = 2) uniform mat3  rockTurn;

// ---- Outputs ---------------------------------------------------------

out vec3  vRelPos;      // camera-relative, world axes
out vec3  vNormal;
out vec3  vLocal;       // metres in the mesh's own space, so that detail stays on the rock however it is turned
out vec3  vSurface;     // tone, crack, open
out float vDepth;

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
    vDepth   = length(viewPos.xyz);
}
