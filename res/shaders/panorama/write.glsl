// What is drawn into the panorama is lit at once.  Needs common/frame.glsl, common/surface.glsl and vRelPos, where the pixel is from the camera.
#include "common/light.glsl"
#include "common/shadow.glsl"
#include "common/glow.glsl"

layout(location = 0) out vec4  panoramaLight;       // 1 in the fourth channel: something is there
layout(location = 1) out float panoramaDistance;    // metres from where it is seen

void writeSurface(Surface s) {
    vec3 seen  = (uView * vec4(vRelPos, 1.0)).xyz;
    // Faces are turned to the camera, which may be on their other side.
    vec3 facet = s.kind == AS_PLAIN && dot(s.facet, s.normal) < 0.0 ? -s.facet : s.facet;
    sunReach   = sunShadow(vRelPos, facet);
    underCloud = shadeOfClouds(vRelPos);
    lookAround(vRelPos);
    vec3 lit   = sunAndSky(s.normal, 1.0) * s.colour;
    if (s.kind == AS_LEAF || s.kind == AS_DULL) lit += s.colour * leafGlow(transpose(mat3(uView)) * seen, s.normal) * s.glow;
    panoramaLight    = vec4(lit / 2.0, 1.0);    // PANORAMA_BRIGHT
    panoramaDistance = length(seen);
}
