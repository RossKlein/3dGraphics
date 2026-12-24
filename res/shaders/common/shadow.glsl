// Whether the sun reaches a point, from the depth maps that ShadowMap draws.  Needs common/frame.glsl.

// Three layers of ever wider boxes round the camera.
layout(binding = 7) uniform sampler2DArrayShadow shadowMaps;

layout(std140, binding = 2) uniform Shadows {
    vec4 uShadowRows[9];    // three rows a layer: camera-relative position to texture coordinates and depth
    vec4 uShadowTexel;      // xyz: metres to a texel of each layer; w: how much shadows count, 0 for none
};

// Metres that a layer's depth spans, as ShadowMap has it: its box's radius and as much again beyond, both ways.
const float SHADOW_MARGIN = 500.0;

const float SHADOW_OFFSET  = 1.5;    // texels that a point is moved out along its face before it is looked up
const float SHADOW_BIAS    = 0.7;    // and texels nearer to the sun, more the more the face is turned from it
const float SHADOW_BLUR[3] = float[](1.0, 1.3, 1.6);    // texels between taps, by layer
const float SHADOW_BLEND   = 0.1;    // share of the way from a layer's middle to its side, at the end, over which the next takes over

// The share of the sun that one layer lets through to a point, and in edge how near the layer's side the point is,
// 0 in the middle to 1 at the side.
float shadowLayer(int layer, vec3 rel, vec3 n, float facing, out float edge) {
    float texel = uShadowTexel[layer];
    vec4  at    = vec4(rel + n * (SHADOW_OFFSET * texel), 1.0);
    vec3  p     = vec3(dot(uShadowRows[3 * layer], at), dot(uShadowRows[3 * layer + 1], at),
                       dot(uShadowRows[3 * layer + 2], at));
    edge = 2.0 * max(abs(p.x - 0.5), abs(p.y - 0.5));
    if (edge >= 1.0 || p.z >= 1.0) {
        edge = 1.0;
        return 1.0;
    }
    float slope = min(sqrt(max(1.0 - facing * facing, 0.0)) / max(facing, 0.05), 4.0);
    float deep  = texel * float(textureSize(shadowMaps, 0).x) + 2.0 * SHADOW_MARGIN;
    float ref   = p.z - SHADOW_BIAS * texel * (1.0 + slope) / deep;
    float step_ = SHADOW_BLUR[layer] / float(textureSize(shadowMaps, 0).x);
    float sum   = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            // The middle counts twice as much as the sides and they as the corners.
            sum += textureGrad(shadowMaps, vec4(p.xy + vec2(x, y) * step_, float(layer), ref), vec2(0.0), vec2(0.0))
                   * float((2 - abs(x)) * (2 - abs(y)));
        }
    }
    return sum / 16.0;
}

// The share of the direct sunlight that reaches a point, camera-relative, on a face whose own normal is n, turned to
// the camera.
float sunShadow(vec3 rel, vec3 n) {
    float strength = uShadowTexel.w;
    if (strength <= 0.0) return 1.0;
    float facing = dot(n, uSunDir);
    // Turned from the sun it has none anyway, and counts as in shadow without a look.
    if (facing <= -0.1) return 1.0 - strength;

    for (int layer = 0; layer < 3; layer++) {
        float edge;
        float lit = shadowLayer(layer, rel, n, facing, edge);
        if (edge >= 1.0) continue;
        float next = smoothstep(1.0 - SHADOW_BLEND, 1.0, edge);
        if (next > 0.0) {
            float ignored;
            lit = mix(lit, layer < 2 ? shadowLayer(layer + 1, rel, n, facing, ignored) : 1.0, next);
        }
        return mix(1.0, lit, strength);
    }
    return 1.0;
}
