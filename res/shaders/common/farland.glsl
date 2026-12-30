// The land beyond the rings of common/ground.glsl, as one map of all of it, see FarLand.java.  Needs common/ground.glsl, whose uFar says
// where it lies; there may be none.

layout(binding = 25) uniform sampler2D farHeight;    // metres above the sea, of rivers and lakes that of the water; deep sea around the map

// Where a place is on the map, 0 to 1.
vec2 farAt(vec2 rel) { return (rel - uFar.xy) * uFar.z; }

float farHeightAt(vec2 rel) { return textureLod(farHeight, farAt(rel), 0.0).r; }
