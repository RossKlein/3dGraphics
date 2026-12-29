#version 460 core
#include "common/frame.glsl"

// Smooths the finished picture of the world: first jagged edges, by the method known as FXAA, then what is far away, by
// a slight blur.  Both work on the picture alone, so they cost the same whatever is in it.

in  vec2 uv;
out vec4 fragColor;

layout(binding = 0) uniform sampler2D uScene;
layout(binding = 1) uniform sampler2D uSceneDepth;
layout(location = 0) uniform bool uBlurs;           // what is far away
layout(location = 1) uniform bool uEdges;           // whether edges are smoothed

// ---- Edges ----
const float CONTRAST_LEAST = 0.03;   // brightness across an edge below which it is left alone
const float CONTRAST_SHARE = 0.10;   // and the same as a share of the brightest pixel around
const float SPECKS         = 0.60;   // how far single odd pixels are evened out: 0 not at all, 1 fully
const int   STEPS          = 10;     // to each side along an edge in search of its ends
const float STRIDE[STEPS]  = float[](1.0, 1.0, 1.0, 1.0, 1.5, 2.0, 2.0, 2.0, 4.0, 8.0);   // pixels

// ---- Distance blur ----
// By how much of the world one pixel covers, so that zooming in on something far makes it sharp.
const float BLUR_FROM = 0.3;         // metres to a pixel at which it starts
const float BLUR_FULL = 2.5;         // and at which it is full
const float BLUR_MOST = 0.75;        // pixels, the standard deviation of the full blur
float luma(vec3 colour) { return dot(colour, vec3(0.299, 0.587, 0.114)); }
float lumaAt(vec2 at)   { return luma(textureLod(uScene, at, 0.0).rgb); }

// The colour at this pixel, taken from a little across the edge if it lies on one.
vec3 withoutJags(vec2 texel) {
    vec3  middle = textureLod(uScene, uv, 0.0).rgb;
    float m = luma(middle);
    float n = luma(textureLodOffset(uScene, uv, 0.0, ivec2( 0,  1)).rgb);
    float s = luma(textureLodOffset(uScene, uv, 0.0, ivec2( 0, -1)).rgb);
    float e = luma(textureLodOffset(uScene, uv, 0.0, ivec2( 1,  0)).rgb);
    float w = luma(textureLodOffset(uScene, uv, 0.0, ivec2(-1,  0)).rgb);
    float brightest = max(m, max(max(n, s), max(e, w)));
    float contrast  = brightest - min(m, min(min(n, s), min(e, w)));
    if (contrast < max(CONTRAST_LEAST, brightest * CONTRAST_SHARE)) return middle;

    float ne = luma(textureLodOffset(uScene, uv, 0.0, ivec2( 1,  1)).rgb);
    float nw = luma(textureLodOffset(uScene, uv, 0.0, ivec2(-1,  1)).rgb);
    float se = luma(textureLodOffset(uScene, uv, 0.0, ivec2( 1, -1)).rgb);
    float sw = luma(textureLodOffset(uScene, uv, 0.0, ivec2(-1, -1)).rgb);

    // How odd this pixel is among its neighbours.
    float around = (2.0 * (n + s + e + w) + ne + nw + se + sw) / 12.0;
    float odd    = smoothstep(0.0, 1.0, clamp(abs(around - m) / contrast, 0.0, 1.0));
    float shift  = odd * odd * SPECKS;

    float acrossY = abs(nw + sw - 2.0 * w) + 2.0 * abs(n + s - 2.0 * m) + abs(ne + se - 2.0 * e);
    float acrossX = abs(nw + ne - 2.0 * n) + 2.0 * abs(w + e - 2.0 * m) + abs(sw + se - 2.0 * s);
    bool  level   = acrossY >= acrossX;                    // the edge runs from left to right
    float before  = level ? s : w;
    float after   = level ? n : e;
    float side    = abs(after - m) >= abs(before - m) ? 1.0 : -1.0;
    float other   = side > 0.0 ? after : before;
    vec2  across  = (level ? vec2(0.0, texel.y) : vec2(texel.x, 0.0)) * side;
    vec2  along   = level ? vec2(texel.x, 0.0) : vec2(0.0, texel.y);

    // Along the line between the two rows of pixels, until their mean brightness is no longer that of the edge.
    float mean  = 0.5 * (m + other);
    float ended = 0.25 * abs(other - m);
    vec2  line  = uv + 0.5 * across;
    float back = 0.0, forth = 0.0, atBack = 0.0, atForth = 0.0;
    bool  backDone = false, forthDone = false;
    for (int i = 0; i < STEPS && !(backDone && forthDone); i++) {
        if (!backDone) {
            back    += STRIDE[i];
            atBack   = lumaAt(line - along * back) - mean;
            backDone = abs(atBack) >= ended;
        }
        if (!forthDone) {
            forth    += STRIDE[i];
            atForth   = lumaAt(line + along * forth) - mean;
            forthDone = abs(atForth) >= ended;
        }
    }
    // The nearer end says which of the two rows the edge steps into there.
    float atEnd = back < forth ? atBack : atForth;
    if ((atEnd < 0.0) != (m - mean < 0.0)) shift = max(shift, 0.5 - min(back, forth) / (back + forth));

    return textureLod(uScene, uv + across * shift, 0.0).rgb;
}

// Pixels, how wide the blur is for what lies at a depth; full for the sky.
float blurAt(ivec2 pixel, float height) {
    // The projection has no far plane, so depth = 1 - near / distance along the view's axis.
    float far    = max(1.0 - texelFetch(uSceneDepth, pixel, 0).r, 1e-7);
    float covers = -uProjection[3][2] / (far * uProjection[1][1] * height);
    return BLUR_MOST * smoothstep(0.0, 1.0, log(covers / BLUR_FROM) / log(BLUR_FULL / BLUR_FROM));
}

void main() {
    ivec2 pixel  = ivec2(gl_FragCoord.xy);
    ivec2 last   = textureSize(uScene, 0) - 1;
    float height = float(last.y + 1);
    vec3  sum    = uEdges ? withoutJags(1.0 / vec2(last + 1)) : texelFetch(uScene, pixel, 0).rgb;
    fragColor    = vec4(sum, texelFetch(uScene, pixel, 0).a);    // the alpha is for TemporalBlend, see common/speed.glsl
    if (!uBlurs) return;

    float wide = blurAt(pixel, height);
    if (wide < 0.15) return;

    float total = 1.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            if (x == 0 && y == 0) continue;
            ivec2 at   = clamp(pixel + ivec2(x, y), ivec2(0), last);
            // As the nearer of the two, so that nothing near smears into what is behind it.
            float both = max(min(wide, blurAt(at, height)), 0.05);
            float share = exp(-0.5 * float(x * x + y * y) / (both * both));
            sum   += share * texelFetch(uScene, at, 0).rgb;
            total += share;
        }
    }
    fragColor.rgb = sum / total;
}