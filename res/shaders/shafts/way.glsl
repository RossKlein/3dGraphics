// How much air there is on the way to something, for the shafts of light.  They are kept as the share of it that is lit, and only laid over
// the picture as an amount: that share is much the same for all that is near by on the screen, however far off each is.

const vec2 BEGINS = vec2(1.0, 8.0);         // metres from the camera over which the shafts begin
const vec2 ENDS   = vec2(80.0, 400.0);      // and over which they are given up

// Metres from the camera to where a smoothstep over ends has let through as much as if it were open from there on.
float opened(vec2 ends, float metres) {
    float t = clamp((metres - ends.x) / (ends.y - ends.x), 0.0, 1.0);
    return (ends.y - ends.x) * t * t * t * (1.0 - 0.5 * t) + max(metres - ends.y, 0.0);
}

// Metres of air that count on the way to what is so far off.
float airTo(float metres) { return opened(BEGINS, metres) - opened(ENDS, metres); }

// How much the lit share on the way to one thing says about that on the way to another, by the air on both.  What is further off has all
// of the nearer one's way before it, but a trunk close by knows next to nothing of the forest behind.
float tellsOf(float air, float others) {
    float r = (others + 0.05) / (air + 0.05);
    return r < 1.0 ? r * r * r : 1.0 / r;
}