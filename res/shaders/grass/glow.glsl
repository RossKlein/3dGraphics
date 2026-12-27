// Sunlight that has come through blades of grass.  Needs common/frame.glsl and common/light.glsl.

const vec3  THROUGH = vec3(0.95, 1.15, 0.30);    // its colour, as in tree/leaf.glsl
const float GLOW    = 0.30;

// To be multiplied with the colour of the blades; rel is where they are from the camera.  Most against the sun.
vec3 grassGlow(vec3 rel) {
    float against = pow(max(dot(normalize(rel), uSunDir), 0.0), 3.0);
    return THROUGH * (GLOW * (0.9 * against + 0.14) * sunReach * sunUp());
}
