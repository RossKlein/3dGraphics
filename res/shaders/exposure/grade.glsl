// Colour correction of the finished picture, as it goes to the screen: 0 to 1, encoded.  The numbers are in exposure/tuning.glsl.

// 0 to 1: how green a colour is.  Yellow, turquoise and blue are not, and so sand, the sea and the sky stay as they are.
float greenness(vec3 c) {
    float most = max(c.g, 1e-4);
    return smoothstep(0.02, 0.30, (c.g - c.r) / most) * smoothstep(0.08, 0.40, (c.g - c.b) / most);
}

// 0 to 1: how red a colour is.  Orange and pink are in part; sand and grey bark are not.
float redness(vec3 c) {
    return smoothstep(0.12, 0.50, (c.r - max(c.g, c.b)) / max(c.r, 1e-4));
}

vec3 graded(vec3 colour) {
    const vec3 BRIGHT = vec3(0.299, 0.587, 0.114);
    float light = dot(colour, BRIGHT);

    // ---- Greens: calmer, and towards olive by the red that they lack ----
    float green = greenness(colour);
    vec3  calm  = mix(vec3(light), colour, 1.0 - GREENS_CALMER * green);
    calm.r += GREENS_OLIVE * green * max(calm.g - calm.r, 0.0);
    calm   *= light / max(dot(calm, BRIGHT), 1e-4);    // as bright as before

    // ---- Reds: stronger.  No colour is both, so those are as they came ----
    calm = max(mix(vec3(light), calm, 1.0 + REDS_STRONGER * redness(colour)), 0.0);

    // ---- Saturation of mids and highlights, but not of shadows ----
    float saturation = mix(MIDS_SATURATION, HIGHLIGHTS_SATURATION, smoothstep(HIGHLIGHTS_FROM.x, HIGHLIGHTS_FROM.y, light));
    saturation = mix(1.0, saturation, smoothstep(MIDS_FROM.x, MIDS_FROM.y, light));
    calm = max(mix(vec3(dot(calm, BRIGHT)), calm, saturation), 0.0);

    // ---- Shadows and highlights ----
    // A blue sky is bright, but no sunlight.
    float blue = smoothstep(0.0, 0.25, (colour.b - colour.r) / max(colour.b, 1e-4));
    calm *= mix(vec3(1.0), SHADOWS_TINT, 1.0 - smoothstep(0.05, 0.45, light));
    calm *= mix(vec3(1.0), HIGHLIGHTS_TINT, smoothstep(0.40, 0.85, light) * (1.0 - blue));

    // ---- All of it warmer, and as bright as before ----
    vec3 warm = vec3(1.0 + WARMTH, 1.0, 1.0 - WARMTH);
    calm *= warm / dot(warm, BRIGHT);
    return clamp(calm, 0.0, 1.0);
}
