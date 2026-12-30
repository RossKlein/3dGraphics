#version 460 core
#include "common/frame.glsl"

// The dust between the rocks of the opening: a few round clouds, thinner and thinner outwards, so that how much of each lies before a pixel can
// be worked out at once.  Nothing is sampled, so it cannot be grainy.

in vec2 uv;

layout(location = 0, index = 0) out vec4 light;       // added; the alpha of the picture stays as it is
layout(location = 0, index = 1) out vec4 through;     // how much of what is behind still shows

layout(binding = 0) uniform sampler2D uSceneDepth;
layout(location = 0) uniform vec3 uSun;               // from the camera, metres
layout(location = 1) uniform vec4 uClouds_[CLOUDS];   // where from the camera; w: metres to where it is about a third as thick

#include "space/ray.glsl"

const vec3  COLOUR = vec3(0.52, 0.44, 0.36);    // gamma-encoded
const float THICK  = 0.110;     // to tune: what the middle of one cloud keeps back
const float BRIGHT = 0.10;      // to tune: of the light on it
const float AHEAD  = 0.62;      // how much of that goes on nearly the way it came, so that it glows around the sun
const float ASIDE  = 0.35;      // what is seen from every side

// Close to the error function, which has no name here.
float upTo(float x) { return tanh(clamp(1.2 * x, -5.0, 5.0)); }

void main() {
    vec3  ray   = rayAt(uv);
    // The projection has no far plane, so depth = 1 - near / distance along the middle of the picture.
    float depth = texelFetch(uSceneDepth, ivec2(gl_FragCoord.xy), 0).r;
    float until = depth >= 1.0 ? 1e9 : 0.5 * -uProjection[3][2] / max(1.0 - depth, 1e-7) / max(-(mat3(uView) * ray).z, 1e-3);

    float all = 0.0;
    vec3  sum = vec3(0.0);
    for (int i = 0; i < CLOUDS; i++) {
        vec3  middle = uClouds_[i].xyz;
        float wide   = uClouds_[i].w, along = dot(middle, ray);
        vec3  aside  = cross(middle, ray) / wide;    // the usual difference of squares is too coarse from far off
        float beside = dot(aside, aside);
        float dust   = THICK * exp(-beside) * 0.5 * (upTo((until - along) / wide) + upTo(along / wide));
        float turned = dot(ray, normalize(uSun - middle));
        float round_ = (1.0 - AHEAD * AHEAD) / pow(1.0 + AHEAD * AHEAD - 2.0 * AHEAD * turned, 1.5);
        all += dust;
        sum += dust * (ASIDE + round_);
    }
    if (all < 1e-7) discard;
    light   = vec4(encoded(pow(COLOUR, vec3(2.2)) * BRIGHT * sum), 0.0);
    through = vec4(vec3(exp(-all)), 1.0);
}