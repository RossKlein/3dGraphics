// How sun and sky light a surface.  Needs common/frame.glsl.

// Colours are gamma-encoded and the pipeline has no gamma step, so light is added up as real light and encoded here.
// Adding it up encoded instead makes everything that faces away from the sun nearly black.
//
// n is the unit normal.  open is how much a point sees of its surroundings, 1 for all of it.
float sunAndSky(vec3 n, float open) {
    float sky    = (0.28 + 0.09 * n.y) * open;
    float bounce = 0.04;    // from the ground and the rock around it, which reaches everywhere
    // Hollows are mostly in the shadow of what surrounds them, and there are no real shadows yet.
    float sun    = 0.76 * max(dot(n, uSunDir), 0.0) * mix(0.35, 1.0, open);
    // The sky goes dim at night, and a sun below the horizon lights nothing.
    float day    = mix(0.36, 1.0, smoothstep(-0.2, 0.25, uSunDir.y));
    sun *= smoothstep(-0.1, 0.05, uSunDir.y);
    return pow((sky + bounce) * day + sun, 1.0 / 2.2);
}
