#version 460 core

// Black over the whole picture, see BlackRenderer.

out vec4 fragColor;

uniform float uShows;    // 0 to 1

void main() { fragColor = vec4(vec3(0.0), uShows); }