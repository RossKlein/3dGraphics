#version 460 core
#include "common/frame.glsl"

// One level square, wide enough to end in the distance.
const float HALF = 700.0;
const vec2 CORNERS[6] = vec2[](vec2(-1, -1), vec2(-1, 1), vec2(1, -1), vec2(1, -1), vec2(-1, 1), vec2(1, 1));

out vec3 vRelPos;
out vec2 vAt;      // metres, in the world

void main() {
    vAt     = CORNERS[gl_VertexID] * HALF;
    vRelPos = vec3(vAt.x - uCameraPos.x, -uCameraPos.y, vAt.y - uCameraPos.z);
    gl_Position = uProjection * (uView * vec4(vRelPos, 1.0));
}