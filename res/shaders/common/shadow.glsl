// Whether the sun reaches a point, from the depth maps that ShadowMap draws and from the shade of clouds.  Needs
// common/frame.glsl.
#include "common/cloudshade.glsl"
#include "common/shadowbox.glsl"

// Layers of ever wider boxes round the camera, or round the place that it comes down on from afar.
layout(binding = 7) uniform sampler2DArrayShadow shadowMaps;
layout(binding = 6) uniform sampler2DArray       shadowDepths;    // the same, to read what depth is in them

// Metres that a layer's depth spans, as ShadowMap has it: its box's radius and as much again beyond, both ways.
const float SHADOW_MARGIN = 500.0;

const float SHADOW_OFFSET  = 1.5;    // texels that a point is moved out along its face before it is looked up
const float SHADOW_BIAS    = 0.7;    // and texels nearer to the sun, more the more the face is turned from it
const float SHADOW_BLUR[SHADOW_LAYERS] = float[](1.0, 1.3, 1.6, 1.0);    // texels between taps, by layer; the first has softShadow

// The sun is no point, so a shadow is the softer the further off what casts it is: that of a high leaf more than that of
// a trunk at its foot.  In the nearest layer alone, as the others blur by more than this anyway.
const float SUN_WIDTH = 0.0093;    // metres that an edge is blurred over, by metres to what casts it
const float SHARP     = 2.0;       // texels from a point that count for it where what casts is near
const float SOFT      = 4.0;       // and where it is far, which is as far as is read
const float APART     = 0.5;       // metres to what casts, below which it may be the face itself

// How much two texels count that are so far off.
vec2 near(vec2 texels, float reach) {
    vec2 w = max(1.0 - texels * texels / (reach * reach), 0.0);
    return w * w;
}

// As the end of shadowLayer, for the nearest layer.  Every texel within reach is read, and counts by a smooth curve:
// taps with gaps between them would show the weave of tree/leaf.glsl as ribs.
float softShadow(vec2 p, float ref, float texel, float slope, float deep) {
    vec2  size  = vec2(textureSize(shadowDepths, 0).xy);
    vec2  at    = p * size - 0.5, first = floor(at), f = at - first;
    // The further it reaches the further a texel on the face's own slope lies before it.
    float own   = texel * slope * (SOFT - SHARP);
    float sharp = 0.0, sharpAll = 0.0, soft = 0.0, softAll = 0.0, away = 0.0, casting = 0.0;
    for (int y = -3; y <= 3; y += 2) {
        vec2 dy = vec2(y, y + 1) - f.y, wy = near(dy, SOFT);
        for (int x = -3; x <= 3; x += 2) {
            vec2 dx = vec2(x, x + 1) - f.x;
            // metres that each of two by two texels lies nearer to the sun
            vec4 nearer = (ref - textureGather(shadowDepths, vec3((first + vec2(x, y) + 1.0) / size, 0.0))) * deep;
            vec4 w      = near(dx, SOFT).xyyx * wy.yyxx;
            soft    += dot(w, vec4(greaterThan(nearer, vec4(own))));
            softAll += dot(w, vec4(1.0));
            w       *= step(vec4(APART), nearer);
            away    += dot(w, nearer);
            casting += dot(w, vec4(1.0));
            if (abs(x) == 1 && abs(y) == 1) {
                w         = near(dx, SHARP).xyyx * near(dy, SHARP).yyxx;
                sharp    += dot(w, vec4(greaterThan(nearer, vec4(0.0))));
                sharpAll += dot(w, vec4(1.0));
            }
        }
    }
    float reach = casting <= 0.0 ? SHARP : SUN_WIDTH * away / casting / (1.08 * texel);
    return 1.0 - mix(sharp / sharpAll, soft / softAll, clamp((reach - SHARP) / (SOFT - SHARP), 0.0, 1.0));
}
// The share of the sun that one layer lets through to a point, and in edge how near the layer's side the point is,
// 0 in the middle to 1 at the side.
float shadowLayer(int layer, vec3 rel, vec3 n, float facing, out float edge) {
    float texel = uShadowTexel[layer];
    vec3  p     = inLayer(layer, rel + n * (SHADOW_OFFSET * texel));
    edge = 2.0 * max(abs(p.x - 0.5), abs(p.y - 0.5));
    if (edge >= 1.0 || p.z >= 1.0) {
        edge = 1.0;
        return 1.0;
    }
    float slope = min(sqrt(max(1.0 - facing * facing, 0.0)) / max(facing, 0.05), 4.0);
    float deep  = texel * float(textureSize(shadowMaps, 0).x) + 2.0 * SHADOW_MARGIN;
    float ref   = p.z - SHADOW_BIAS * texel * (1.0 + slope) / deep;
    if (layer == 0) return softShadow(p.xy, ref, texel, slope, deep);
    float step_ = SHADOW_BLUR[layer] / float(textureSize(shadowMaps, 0).x);
    float sum   = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            // The middle counts twice as much as the sides and they as the corners.
            sum += textureGrad(shadowMaps, vec4(p.xy + vec2(x, y) * step_, float(layer), ref), vec2(0.0), vec2(0.0))
                   * float((2 - abs(x)) * (2 - abs(y)));
        }
    }
    return layer == SHADOW_LAYERS - 1 ? mix(1.0, sum / 16.0, uShadowPieces.z) : sum / 16.0;
}

// Under a cloud, how much of the sun's light still comes through, from all over the cloud: nothing there casts a shadow.
const float CLOUDY = 0.20;

float mapShadow(vec3 rel, vec3 n);

// The share of the sun that reaches a point in the air, at one look, with hard edges between the layers.  shadow/marks.glsl has to know of it.
float airShadow(vec3 rel) {
    for (int layer = 0; layer < SHADOW_LAYERS; layer++) {
        vec3 p = inLayer(layer, rel);
        if (2.0 * max(abs(p.x - 0.5), abs(p.y - 0.5)) >= 1.0 - SHADOW_BLEND || p.z >= 1.0) continue;
        return mix(1.0, textureGrad(shadowMaps, vec4(p.xy, float(layer), p.z), vec2(0.0), vec2(0.0)),
                   layer == SHADOW_LAYERS - 1 ? uShadowPieces.y * uShadowPieces.z : uShadowPieces.y);
    }
    return 1.0;
}

// The share of the direct sunlight that reaches a point, camera-relative, on a face whose own normal is n, turned to
// the camera.
float sunShadow(vec3 rel, vec3 n) {
    float clear = 1.0 - shadeOfClouds(rel);
    // The maps are not looked at in the shade of clouds, and what stands there is not drawn into them, see SunShade.
    return clear <= 0.0 ? CLOUDY : mix(CLOUDY, mapShadow(rel, n), clear);
}

// The same without clouds.
float mapShadow(vec3 rel, vec3 n) {
    float strength = uShadowPieces.y;
    if (strength <= 0.0) return 1.0;
    float facing = dot(n, uSunDir);
    // Turned from the sun it has none anyway, and counts as in shadow without a look.
    if (facing <= -0.1) return 1.0 - strength;

    for (int layer = 0; layer < SHADOW_LAYERS; layer++) {
        float edge;
        float lit = shadowLayer(layer, rel, n, facing, edge);
        if (edge >= 1.0) continue;
        float next = smoothstep(1.0 - SHADOW_BLEND, 1.0, edge);
        if (next > 0.0) {
            float ignored;
            lit = mix(lit, layer < SHADOW_LAYERS - 1 ? shadowLayer(layer + 1, rel, n, facing, ignored) : 1.0, next);
        }
        return mix(1.0, lit, strength);
    }
    return 1.0;
}
