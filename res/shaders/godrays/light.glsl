#version 460 core
#include "common/frame.glsl"

// First step of the sun's rays: how much light comes from each place in the picture.  Only from sky, and most near the sun;
// what stands before the sky gives none, and that is what makes the shafts.

in  vec2 uv;
out vec4 fragColor;

layout(binding = 0) uniform sampler2D uScene;

// Higher keeps the light closer to the sun.  3 to 5 is a wide soft glow, 10 to 20 only the sun's disc.
const float SUN_SPREAD = 6.0;

// Brightness up to which a pixel is land, and from which it is sky.  Raise the first if lit land passes for sky, lower it if
// dark parts of the sky give no light.
const float SKY_LO     = 0.45;
const float SKY_HI     = 0.72;

void main() {
    float bright = dot(texture(uScene, uv).rgb, vec3(0.299, 0.587, 0.114));
    float corona = exp(-length((uv - uSunScreen) * vec2(uAspect, 1.0)) * SUN_SPREAD);
    fragColor = vec4(smoothstep(SKY_LO, SKY_HI, bright) * corona);
}
