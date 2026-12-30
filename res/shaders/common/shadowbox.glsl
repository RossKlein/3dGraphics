// Where the layers of the shadow map are, as ShadowMap has it.

layout(std140, binding = 2) uniform Shadows {
    vec4 uShadowRows[12];   // three rows a layer: camera-relative position to texture coordinates and depth
    vec4 uShadowTexel;      // metres to a texel of each layer; w is 0 while the last one is not there
    vec4 uShadowPieces;     // x: how many pieces of shadow/marks.glsl a layer has along a side; y: how much shadows count, 0 for none; z: and those of the last layer
};

const int   SHADOW_LAYERS = 4;      // the last is only there while the camera comes down from afar, else every point is beside it

const float SHADOW_BLEND = 0.1;    // share of the way from a layer's middle to its side, at the end, over which the next takes over

// A camera-relative point in a layer: 0 to 1 across, up and away from the sun.
vec3 inLayer(int layer, vec3 rel) {
    vec4 at = vec4(rel, 1.0);
    return vec3(dot(uShadowRows[3 * layer], at), dot(uShadowRows[3 * layer + 1], at), dot(uShadowRows[3 * layer + 2], at));
}