// What the water of rivers does to light, for the rivers and for the sea where it runs up into one.  In linear light.
const vec3 RIVER_EXTINCTION = vec3(0.95, 0.70, 0.95);     // light lost per metre
const vec3 RIVER_COLOR      = vec3(0.030, 0.062, 0.040);

// Towards the sea a river takes on its colour, long before it ends: the two are drawn apart, and where one hides the other both have to look the same.
const vec2 RIVER_TURNS_BY = vec2(0.0, 170.0);    // metres inland over which it does: at the first it is all sea, from the other on all river
const vec2 RIVER_ABOVE    = vec2(0.25, 1.50);    // metres that it lies above the sea over which it stays a river, however near that is

// 0 to 1: how much of a river its water still is.  left is how much is left of it where it runs out into the sea.
float riverShare(float inland, float above, float left) {
    return min(left, max(smoothstep(RIVER_TURNS_BY.x, RIVER_TURNS_BY.y, inland), smoothstep(RIVER_ABOVE.x, RIVER_ABOVE.y, above)));
}

// From sea to river, evenly to the eye: by factors, or the first tenth of a river would make up most of the change.
vec3 seaToRiver(vec3 sea, vec3 river, float share) { return sea * pow(river / max(sea, vec3(1e-4)), vec3(share)); }
