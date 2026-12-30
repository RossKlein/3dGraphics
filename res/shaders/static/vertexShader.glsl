#version 460 core
#include "common/frame.glsl"

layout (location = 0) in vec3 position;
layout (location = 2) in vec3 normal;

out vec3 outnormals;
out vec3 outposition;

uniform mat4 m;               // model matrix, relative to the camera


void main(void) {

    gl_Position = uProjection * uView * m * vec4(position, 1);

    mat3 normalMatrix = mat3(uView * m);
    normalMatrix = inverse(normalMatrix);
    normalMatrix = transpose(normalMatrix);

    outnormals = normalize(normalMatrix * normal);

    outposition = vec3(uView * m * vec4(position, 1));
}
