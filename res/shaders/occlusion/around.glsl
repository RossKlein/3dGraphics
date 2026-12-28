// How much of the light from around, of the sky and the ground, reaches a pixel past what stands close by: the last step of the ambient
// occlusion, after shrink.glsl and gather.glsl.  Needs common/frame.glsl and uSceneDepth, the depth of the picture.

layout(binding = 4) uniform sampler2D uOpen;          // of gather.glsl
layout(binding = 5) uniform sampler2D uNearness;      // of shrink.glsl

// ---- Tuning ---------------------------------------------------------------
const float STRENGTH = 1.0;     // 1 is as it is in life; more makes the gaps darker
const float DARKEST  = 0.30;    // of the light from around, what is left everywhere
const float SAME     = 0.03;    // share of the distance by which a point may lie off a surface and still belong to it
// ---------------------------------------------------------------------------

float nearnessAt(ivec2 pixel, ivec2 last) {
    return (1.0 - texelFetch(uSceneDepth, clamp(pixel, ivec2(0), last), 0).r) * -2.0 / uProjection[3][2];
}

float flatter(float a, float b) { return abs(a) < abs(b) ? a : b; }

// DARKEST to 1.  Of the coarse pixels around, those of the same surface count.
float lightFromAround(ivec2 pixel) {
    ivec2 last = textureSize(uSceneDepth, 0) - 1;
    float own  = nearnessAt(pixel, last);
    if (own <= 0.0) return 1.0;    // the sky

    vec2 tilt = vec2(flatter(nearnessAt(pixel + ivec2(1, 0), last) - own, own - nearnessAt(pixel - ivec2(1, 0), last)),
                     flatter(nearnessAt(pixel + ivec2(0, 1), last) - own, own - nearnessAt(pixel - ivec2(0, 1), last)));
    // Four by four coarse pixels, among which every turn of gather.glsl is once.
    ivec2 first = pixel / 2 - 1;
    vec2  size  = vec2(textureSize(uOpen, 0));
    float sum   = 0.0, total = 0.0;
    for (int j = 0; j < 4; j += 2) {
        for (int i = 0; i < 4; i += 2) {
            ivec2 low      = first + ivec2(i, j);
            vec2  at       = vec2(low + 1) / size;
            vec4  open     = textureGather(uOpen, at), nearness = textureGather(uNearness, at);
            vec2  off      = vec2(2 * low - pixel) + 0.5;    // of the middle of the lower left one, in pixels
            vec4  expected = own + tilt.x * (off.x + vec4(0.0, 2.0, 2.0, 0.0)) + tilt.y * (off.y + vec4(2.0, 2.0, 0.0, 0.0));
            // Hardly anything but never nothing, for what is too thin to be among them.
            vec4  counts   = max(1.0 - abs(nearness - expected) / (own * SAME), 0.0) + 1e-3;
            sum   += dot(open, counts);
            total += dot(counts, vec4(1.0));
        }
    }
    return mix(DARKEST, 1.0, pow(sum / total, STRENGTH));
}
