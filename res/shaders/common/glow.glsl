// Sunlight that has come through blades and leaves, to be multiplied with their colour.  rel is where they are from the camera.  Needs
// common/frame.glsl and common/light.glsl.

const vec3  THROUGH = vec3(0.95, 1.15, 0.30);    // its colour
const float GRASS_GLOW = 0.30;

// How nearly one looks into the sun, 0 to 1.
float againstSun(vec3 rel) { return pow(max(dot(normalize(rel), uSunDir), 0.0), 3.0); }

// Most against the sun.
vec3 grassGlow(vec3 rel) {
    return THROUGH * (GRASS_GLOW * (0.9 * againstSun(rel) + 0.14) * sunReach * sunUp());
}

// Of the thin tips of corals, in their own colour.
float tipGlow() { return sunReach * sunUp(); }

// Seen against the sun a leaf glows, and a little from any side that is turned from it.  n is its normal.
vec3 leafGlow(vec3 rel, vec3 n) {
    return THROUGH * ((0.9 * againstSun(rel) + 0.45 * max(-dot(n, uSunDir), 0.0) + 0.12) * sunReach * sunUp());
}
