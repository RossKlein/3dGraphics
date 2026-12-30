#version 460 core
#include "common/frame.glsl"
#include "shadow/marks.glsl"

// Marks the shadows that a picture needs, that of the camera or a side of the panorama: of every pixel of the solid world, or with AIR of the
// air before it, by a line of sight for each APART by APART pixels, as far as any of them shows.  That also takes in the surface of water, which the depth does not have yet.
// Defines supplied by ShadowMarkShader: GROUP, APART; AIR.

layout(local_size_x = GROUP, local_size_y = GROUP) in;

layout(binding = 0) uniform sampler2D sceneDepth;

const float FAR_AIR    = 2200.0;    // metres, further than the widest layer reaches in its corners
const int   MOST_STEPS = 1024;

// Along the axes of the world, one metre deep, and the metres that the pixel is away in x of depth.
vec3 lookThrough(ivec2 pixel, vec2 size, out float metres) {
    vec2  ndc      = 2.0 * (vec2(pixel) + 0.5) / size - 1.0;
    // The projection has no far plane, so depth = 1 - near / distance.
    float nearness = (1.0 - texelFetch(sceneDepth, pixel, 0).r) * -2.0 / uProjection[3][2];
    metres = nearness <= 0.0 ? 1e9 : 1.0 / nearness;
    return transpose(mat3(uView)) * vec3((ndc + uProjection[2].xy) / vec2(uProjection[0][0], uProjection[1][1]), -1.0);
}

void main() {
    ivec2 size  = textureSize(sceneDepth, 0), pixel = ivec2(gl_GlobalInvocationID.xy);
    float metres;
#ifndef AIR
    if (any(greaterThanEqual(pixel, size))) return;
    vec3 look = lookThrough(pixel, vec2(size), metres);
    // The panorama is seen from somewhere else than the camera.
    if (metres < 1e8) needShadow(look * metres - transpose(mat3(uView)) * uView[3].xyz);
#else
    // Every other pixel both ways is one that shafts/gather.glsl looks through.
    ivec2 first = pixel * APART;
    float least = 1.0;
    for (int y = 0; y < APART; y += 2) for (int x = 0; x < APART; x += 2) least = min(least, 1.0 - texelFetch(sceneDepth, min(first + ivec2(x, y), size - 1), 0).r);
    vec3  look = lookThrough(min(first + APART / 2, size - 1), vec2(size), metres);
    metres     = least > 0.0 ? uProjection[3][2] / (-2.0 * least) : 1e9;
    float end  = min(metres * length(look), FAR_AIR), from = 0.0;
    look       = normalize(look);
    for (int layer = 0; layer < SHADOW_LAYERS; layer++) {
        if (uShadowTexel[layer] <= 0.0) return;
        // Straight on in the layer too: where it is at the camera, and how far it goes on a metre
        vec3  at  = inLayer(layer, vec3(0.0)), pace = inLayer(layer, look) - at;
        vec2  way = max(abs(pace.xy), 1e-9);
        vec2  side = (at.xy - 0.5) * sign(pace.xy), in_ = (-0.5 - side) / way, out_ = (0.5 - side) / way;
        float to   = min(end, min(out_.x, out_.y));
        // The camera may still be beside the box, and get into it further on
        from = max(from, max(in_.x, in_.y));
        if (to > from) {
            // a piece at a time, each as deep as its deeper end
            int   steps = clamp(int(ceil((to - from) * max(way.x, way.y) * uShadowPieces.x)), 1, MOST_STEPS);
            float each  = (to - from) / float(steps);
            for (int i = 0; i < steps; i++) {
                vec3 p = at + pace * (from + (float(i) + 0.5) * each);
                p.z   += 0.5 * each * abs(pace.z);
                markAt(layer, p);
            }
        }
        // from where on the next layer is looked up too
        vec2 soon = (0.5 * (1.0 - SHADOW_BLEND) - 1.0 / uShadowPieces.x - side) / way;
        from = min(soon.x, soon.y);
        // before it gets there too, so all along
        if (any(greaterThan(abs(at.xy - 0.5), vec2(0.5 * (1.0 - SHADOW_BLEND) - 1.0 / uShadowPieces.x)))) from = 0.0;
        if (pace.z > 0.0) from = min(from, (1.0 - deeper(layer) - at.z) / pace.z);
        from = max(from, 0.0);
        if (from >= end) return;
    }
#endif
}