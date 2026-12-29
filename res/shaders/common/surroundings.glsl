// What stands and lies around a place and tints the light there that does not come straight from the sun: leaves overhead and the ground below.
// Needs common/frame.glsl.  surroundings/map.glsl makes the map, every 16 m up to 2 km from the camera; worlds without one have none of this.

layout(binding = 24) uniform sampler2D uSurroundings;    // x: metres above the sea of the ground, y: how closed the leaves are over it,
                                                         // zw: red and blue of its colour, as light that is 1 bright

// ---- Tuning ---------------------------------------------------------------
const vec2 UNDER_CROWNS = vec2(22.0, 55.0);    // metres above the ground over which one comes out from under the leaves
// ---------------------------------------------------------------------------

// Set once by lookAround, before anything is lit, as sunReach is.
float underLeaves = 0.0;          // 0 to 1
vec4  groundTint  = vec4(0.0);    // the colour of the ground, 1 bright; a: 1 where the map has it

// rel is the place from the camera.
void lookAround(vec3 rel) {
    if (uAroundPer <= 0.0) return;
    vec2  at   = (rel.xz - uAroundCentre) * uAroundPer;
    float here = 1.0 - smoothstep(0.8, 0.98, 2.0 * max(abs(at.x), abs(at.y)));
    if (here <= 0.0) return;
    vec4  found = textureLod(uSurroundings, at + 0.5, 0.0);
    underLeaves = here * found.y * (1.0 - smoothstep(UNDER_CROWNS.x, UNDER_CROWNS.y, rel.y + uCameraPos.y - found.x));
    groundTint  = vec4(found.z, (1.0 - 0.30 * found.z - 0.11 * found.w) / 0.59, found.w, here);
}
