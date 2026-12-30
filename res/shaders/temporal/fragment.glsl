#version 460 core
#include "common/frame.glsl"
#include "common/curve.glsl"
#include "common/speed.glsl"

// Blends the picture of this frame into those before it, known as TAA.  Every frame is drawn shifted by another part of
// a pixel, so that together they show what is thinner than one, such as leaves and vines, instead of now and then.  What
// a pixel shows is looked up where it was in the picture before, for a world that stands still while the camera moves.
// What is there in some frames only, such as a vine that dissolves in a weave of pixels, would keep flickering by the share that every new
// frame has.  So what stays in its place gets a much smaller one, and while the camera stands each pixel keeps in mind how far apart the
// colours around it have been.
// What moves by itself, such as waves and leaves, is not found where it was, and would smear over as many pixels as it moves by in a frame, divided
// by that share.  So the share is no smaller than those pixels, up to that of a moving camera, and then nothing is kept in mind either.

in  vec2 uv;
out vec4 fragColor;      // a: how far old ones may be in brightness, as reach.x below

layout(binding = 0) uniform sampler2D uScene;      // a: how fast it moves by itself, see common/speed.glsl
layout(binding = 1) uniform sampler2D uSceneDepth;
layout(binding = 2) uniform sampler2D uBefore;     // all frames so far, blended
layout(location = 0) uniform vec2 uShift;          // pixels that this frame is shifted by
layout(location = 1) uniform mat4 uViewBefore;
layout(location = 2) uniform vec2 uZoomBefore;     // of the projection: its scale across and up
layout(location = 3) uniform vec3 uMoved;          // metres that the camera has moved since
layout(location = 4) uniform bool uAnyBefore;
layout(location = 5) uniform float uSeconds;       // since the picture before
layout(location = 6) uniform vec2 uSkyZoom;        // how many times larger than it is the sky is drawn, now and before

// These two go from the first number near by to the second far away.
const vec2  NEW      = vec2(0.15, 0.08);    // share of the new frame: less is steadier, but shows its trails longer
const vec2  SOFTNESS = vec2(0.33, 0.60);    // pixels, the standard deviation of the blur of a new frame: more is softer and steadier
const vec2  SHARPEN  = vec2(0.45, 0.0);     // how much of its difference to what is around is added to a pixel
const float STILL    = 0.03;    // NEW for what is in the same place of the picture as before; all of NEW from a pixel to a frame on
// By how much of the world one pixel covers, so that zooming in on something far makes it sharp.
const vec2  FAR      = vec2(0.03, 0.25);    // metres to a pixel, some 20 m and 180 m away in a picture 1000 pixels high
const float SPREAD   = 1.5;     // how far, in standard deviations of the colours around a pixel, old ones may be from them
const float KEPT     = 0.90;    // how much of that is left a frame later, as long as the camera stands: moving it would leave trails
const float TINTS    = 0.4;     // and how much of it counts for colour, apart from brightness

// Brightness apart from colour, in which the bounds of a few colours fit them closer.
vec3 split(vec3 c) { return vec3(dot(c, vec3(0.25, 0.5, 0.25)), 0.5 * (c.r - c.b), dot(c, vec3(-0.25, 0.5, -0.25))); }
vec3 join(vec3 c)  { return vec3(c.x + c.y - c.z, c.x + c.z, c.x - c.y - c.z); }

// A pixel of this frame.  One that is no number would stay in the blend for good and spread.
vec3 fresh(ivec2 at) {
    vec3 colour = texelFetch(uScene, at, 0).rgb;
    return any(isnan(colour)) ? vec3(0.0) : clamp(colour, 0.0, 16.0);
}

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy), last = textureSize(uScene, 0) - 1;
    vec2  size  = vec2(last + 1);

    float nearest = 2.0;
    ivec2 nearestAt = pixel;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            ivec2 at    = clamp(pixel + ivec2(x, y), ivec2(0), last);
            float depth = texelFetch(uSceneDepth, at, 0).r;
            if (depth < nearest) { nearest = depth; nearestAt = at; }
        }
    }
    // The projection has no far plane, so depth = 1 - near / distance.
    float covers   = -uProjection[3][2] / (max(1.0 - nearest, 1e-7) * uProjection[1][1] * size.y);
    float far      = clamp(log(covers / FAR.x) / log(FAR.y / FAR.x), 0.0, 1.0);
    float softness = mix(SOFTNESS.x, SOFTNESS.y, far);

    vec3  sum = vec3(0.0), mean = vec3(0.0), squares = vec3(0.0);
    float total = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            ivec2 at     = clamp(pixel + ivec2(x, y), ivec2(0), last);
            vec3  colour = split(fresh(at));
            vec2  off    = vec2(x, y) - uShift;
            float share  = exp(-0.5 * dot(off, off) / (softness * softness));
            sum     += share * colour;
            total   += share;
            mean    += colour;
            squares += colour * colour;
        }
    }
    mean /= 9.0;
    vec3 now = sum / total;
    now += mix(SHARPEN.x, SHARPEN.y, far) * (now - mean);
    vec3 reach = SPREAD * sqrt(max(squares / 9.0 - mean * mean, 0.0)) + 1e-4;
    fragColor  = vec4(max(join(now), 0.0), reach.x);
    if (!uAnyBefore) return;

    float speed  = speedOfAlpha(max(texelFetch(uScene, pixel, 0).a, texelFetch(uScene, nearestAt, 0).a));
    // By the nearest thing around, so that its edge moves along with it.
    vec2 ndc     = (vec2(nearestAt) + 0.5 - uShift) / size * 2.0 - 1.0;
    vec2 zoom    = nearest >= 1.0 ? uSkyZoom : vec2(1.0);
    vec3 ray     = transpose(mat3(uView)) * vec3(ndc.x / (uProjection[0][0] * zoom.x), ndc.y / (uProjection[1][1] * zoom.x), -1.0);
    // All is divided by the distance, that of the sky being endless.
    vec3 then    = mat3(uViewBefore) * (ray + uMoved * ((1.0 - nearest) * -2.0 / uProjection[3][2]));
    if (then.z >= -1e-4) return;
    vec2 at      = uv + 0.5 * (then.xy * uZoomBefore * zoom.y / -then.z - ndc);
    if (any(lessThan(at, vec2(0.0))) || any(greaterThan(at, vec2(1.0)))) return;

    // Any move at all counts here, or what is uncovered behind something near would remember it.
    mat3  turned = mat3(uView) - mat3(uViewBefore);
    float stands = 1.0 - min(1000.0 * (length(uMoved) + length(turned[0]) + length(turned[1]) + length(turned[2])), 1.0);
    // Pixels that it has moved by itself, and how much of the new frame that asks for.
    float most   = mix(NEW.x, NEW.y, far), own = min(speed * uSeconds / covers, most);
    stands      *= 1.0 - own / most;
    reach        = max(reach, stands * KEPT * textureLod(uBefore, at, 0.0).a * vec3(1.0, TINTS, TINTS));
    fragColor.a  = reach.x;
    // Along a curve, as plain mixing would blur the old picture more with every frame that the camera moves.
    // What is far from every colour around here is something that no longer is, and is drawn in to them.
    vec3  away  = split(alongCurve(uBefore, at)) - mean;
    vec3  parts = abs(away / reach);
    vec3  old   = mean + away / max(1.0, max(parts.x, max(parts.y, parts.z)));
    float moves = min(length((at - uv) * size), 1.0);
    fragColor.rgb = max(join(mix(old, now, max(mix(STILL, most, moves), own))), 0.0);
}
