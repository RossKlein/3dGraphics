#version 460 core

// What is left of the picture of the world before, see Fade.

in  vec2 uv;
out vec4 fragColor;

layout(binding = 0) uniform sampler2D uOld;

uniform float uShows;
uniform float uGrown;

void main() { fragColor = vec4(texture(uOld, (uv - 0.5) / uGrown + 0.5).rgb, uShows); }