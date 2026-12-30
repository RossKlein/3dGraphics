#version 460 core
layout(location = 0) in vec2 aPos;

out vec2 vPlace;        // on the map, -1 to 1, up and right

uniform vec2 uCentre;   // in clip space, as is uHalf
uniform vec2 uHalf;

void main() {
    vPlace      = aPos;
    gl_Position = vec4(uCentre + uHalf * aPos, 0.0, 1.0);
}
