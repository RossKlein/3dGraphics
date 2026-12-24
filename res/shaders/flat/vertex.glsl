#version 460 core

layout (location = 0) in vec3 position;
layout (location = 1) in vec4 color;

out vec4 passedColor;

uniform mat4 uTransform;

void main() {
    gl_Position = uTransform * vec4(position, 1);
    passedColor = color;
}
