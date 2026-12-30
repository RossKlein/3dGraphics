#version 460 core
#include "common/frame.glsl"

// The lines of colliders, over the world as it is drawn.

// How much nearer they are drawn than they are, so that the ground they lie on does not hide them.
const float NEARER = 0.985;

layout(location = 0) in vec3 aPosition;     // metres from uOffset

layout(location = 0) uniform vec3 uOffset;  // relative to the camera

void main() {
    gl_Position = uProjection * uView * vec4((aPosition + uOffset) * NEARER, 1.0);
}
