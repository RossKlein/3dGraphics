#version 460 core
#include "common/frame.glsl"

// The nest with its eggs, see NestMesh.  It moves as one with the limb that it is on, which is in uOrigin already.

layout(location = 0) in vec3 aPosition;   // metres from uOrigin, as the world's axes go
layout(location = 1) in vec4 aColour;     // and what it belongs to
layout(location = 2) in vec3 aNormal;
layout(location = 3) in vec2 aPlace;      // in its texture, in tiles

uniform vec3 uOrigin;    // from the camera

out vec3 vRelPos;
out vec3 vNormal;
out vec4 vColour;
out vec2 vPlace;
out vec2 vAcross;        // metres across the floor

void main() {
    vRelPos     = uOrigin + aPosition;
    vNormal     = aNormal;
    vColour     = aColour;
    vPlace      = aPlace;
    vAcross     = aPosition.xz;
    gl_Position = uProjection * (uView * vec4(vRelPos, 1.0));
}
