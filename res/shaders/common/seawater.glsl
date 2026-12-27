// What sea water does to light, for the sea seen from above and from below.

// Light lost per metre of water, and the colour of the water itself.  These and the depth colours are in linear light.
const vec3  EXTINCTION    = vec3(0.10, 0.032, 0.026);
const vec3  SHALLOW_COLOR = vec3(0.02, 0.30, 0.33);
const vec3  DEEP_COLOR    = vec3(0.006, 0.055, 0.15);
const float SHALLOW_UNDER = 14.0;    // metres of water below which the colour is the shallow one
const float DEEP_UNDER    = 110.0;   // and above which it is the deep one
const float MAX_PATH      = 900.0;   // longer paths through the water look the same
const float OPEN_UNDER    = 200.0;   // depth assumed where there is no ground
const float GAMMA         = 2.2;

// About as bright as level ground is lit: all but fully at noon, when the sun is at its highest.
const float AMBIENT = 0.28;
const float DIFFUSE = 0.9;

vec3 displayed(vec3 linear) { return pow(max(linear, vec3(0.0)), vec3(1.0 / GAMMA)); }

vec3 seaColour(float under) { return mix(SHALLOW_COLOR, DEEP_COLOR, smoothstep(SHALLOW_UNDER, DEEP_UNDER, under)); }
