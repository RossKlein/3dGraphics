#version 460 core

// Last step of the sun's rays: lays them over the picture.  Four soft reads take in the four by four pixels of the rays that
// share the steps of fragment.glsl between them, so that no grain is left.

in  vec2 uv;
out vec4 fragColor;

layout(binding = 0) uniform sampler2D uScene;
layout(binding = 1) uniform sampler2D uRays;

void main() {
    vec2 one  = 1.0 / vec2(textureSize(uRays, 0));
    vec3 rays = texture(uRays, uv + vec2(-one.x, -one.y)).rgb + texture(uRays, uv + vec2(one.x, -one.y)).rgb
              + texture(uRays, uv + vec2(-one.x,  one.y)).rgb + texture(uRays, uv + vec2(one.x,  one.y)).rgb;
    fragColor = vec4(texture(uScene, uv).rgb + 0.25 * rays, 1.0);
}
