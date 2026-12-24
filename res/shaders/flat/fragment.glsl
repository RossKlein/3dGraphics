#version 460 core

in vec4 passedColor;

out vec4 outColor;

void main() {
    outColor = passedColor;
}
