// What map.glsl has made.  Needs common/ground.glsl.  Defines supplied by MistShader: RING_VERTS, LOD_COUNT, RING.

layout(binding = 16) uniform sampler2D uMist;    // x: metres above the sea of the ground on the whole, y: how thick the mist is there

vec2 mistOver(vec3 rel) {
    // The points of the map are those of the ring.
    return textureLod(uMist, ((rel.xz - uRings[RING].xy) / uRings[RING].z + float(NV / 2) + 0.5) / float(NV), 0.0).xy;
}