#version 460 core
#include "common/frame.glsl"
#include "common/curve.glsl"
#include "common/agx.glsl"
#include "exposure/tuning.glsl"
#include "exposure/grade.glsl"
#include "exposure/opened.glsl"
#include "exposure/round.glsl"

// The finished picture of the world as the eye sees it that is used to its light, and then made fit for a screen by AgX,
// as it holds light much brighter than white.  Without AgX what is brighter is cut off, and the rest is left as it is with
// the eye open no further than for an open landscape by day.

in vec2 uv;
flat in float vTimes;
flat in float vContrast;
flat in float vPivot;
flat in float vWhite;
flat in float vToneContrast;
flat in float vToneDarks;
flat in float vToneHighlights;
flat in float vBloom;

out vec4 fragColor;

layout(binding = 0) uniform sampler2D uPicture;
layout(binding = 2) uniform sampler2D uBloom;    // real light, see bloom/shrink.glsl
uniform bool uBlooms;
uniform bool uToneMapped;
uniform bool uColourCorrected;

// From the shoulder on in an even curve up to where white is.
vec3 pressed(vec3 light) {
    float steep = (vWhite - SHOULDER) / (1.0 - SHOULDER);
    vec3  part  = clamp((light - SHOULDER) / (vWhite - SHOULDER), 0.0, 1.0);
    vec3  bent  = SHOULDER + (1.0 - SHOULDER) * part * steep / (1.0 + (steep - 1.0) * part);
    return mix(light, bent, step(SHOULDER, light));
}

void main() {
    // The picture has fewer pixels than the screen if the settings menu says so.
    bool  larger = dFdx(uv.x) * float(textureSize(uPicture, 0).x) < 0.999;
    vec2  at     = uv;
    vec3  colour;
    if (uOver > 0.0) {
        at = placeInPicture(uv);
        vec2  size = vec2(textureSize(uPicture, 0)), right = dFdx(at), up = dFdy(at);
        float wide = length(right * size), high = length(up * size), most = max(wide, high);
        colour = most > 1.3 ? meanAlong(uPicture, at, wide > high ? right : up, most) : alongCurve(uPicture, at);
    } else {
        colour = larger ? alongCurve(uPicture, uv) : max(textureLod(uPicture, uv, 0.0).rgb, 0.0);
    }
    if (uBlooms) colour = pow(pow(colour, vec3(2.2)) + vBloom * textureLod(uBloom, at, 0.0).rgb, vec3(1.0 / 2.2));
    if (!uToneMapped) colour = min(colour, 1.0);
    colour = opened(colour, vTimes, vContrast, vPivot);

    if (uToneMapped) {
        colour = agx(colour * TONE_BRIGHTNESS, vToneContrast, vToneDarks, TONE_SATURATION, TONE_SATURATION_DARKS);
        colour = agxHighlights(colour, vToneHighlights);
    } else {
        // By its strongest channel a colour stays the same colour, by each of them it goes towards white.
        float most = max(colour.r, max(colour.g, colour.b));
        colour = mix(pressed(colour), colour * (pressed(vec3(most)).r / max(most, 1e-4)), KEEPS_HUE);
    }

    if (uColourCorrected) colour = graded(clamp(colour, 0.0, 1.0));

    // Less than one step of what a screen can show of noise, or dark skies would show as rings.
    float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    fragColor = vec4(colour + grain / 255.0, 1.0);
}