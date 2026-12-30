#version 460 core

layout(location = 1) uniform vec3 uColour;

layout(location = 0, index = 0) out vec4 light;
layout(location = 0, index = 1) out vec4 through;    // how much of what is behind still shows

void main() {
    light   = vec4(uColour, 0.0);
    through = vec4(0.0, 0.0, 0.0, 1.0);
}
