// A colour as drawn, made brighter by an eye that has opened so many times, and with more contrast.  The numbers are in
// exposure/tuning.glsl.  By brightness, not by channel, or colours would turn gaudy.
vec3 opened(vec3 colour, float times, float contrast, float pivot) {
    const vec3 BRIGHT = vec3(0.299, 0.587, 0.114);
    // What the sun shines on in a dark place is bright already.
    colour *= pow(times, 1.0 - HOLDS_BACK * smoothstep(SUNLIT.x, SUNLIT.y, dot(colour, BRIGHT)));
    // What is beyond white has contrast enough.
    float light = clamp(dot(colour, BRIGHT), 1e-4, 1.0);
    return colour * pow(light / pivot, light > pivot ? contrast * BRIGHTENS : contrast);
}
