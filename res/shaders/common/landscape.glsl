// How the terrain colours and lights its ground, shared with what has to run into it without a seam.
// Needs common/frame.glsl, common/light.glsl, common/rock.glsl, common/stone.glsl and common/bare.glsl.

// The mottling of soil.
float landGrain(vec2 worldXZ) {
    return landNoise(worldXZ / 4.0);
}

// ---- The ground -----------------------------------------------------

// The colour of a point of ground in the light, before haze.
//
// world is in metres, y above sea level; n is the smooth normal and facet that of the triangle; soil and soilNormal are
// those of common/soil.glsl and rock is how bare the ground is; pixel is the metres of map that one pixel covers; stone is
// which one it is; rel is the point from the camera, and dpdx and dpdy how that changes from pixel to pixel.
vec3 landscape(vec3 world, vec3 n, vec3 facet, vec3 soil, vec3 soilNormal, float rock, float damp, float pixel,
               int stone, vec3 rel, vec3 dpdx, vec3 dpdy) {
    float rockAmount = bareRock(world, n, rock, pixel);

    float grain = landGrain(world.xz);
    vec3  lit   = sunAndSky(soilNormal, 1.0) * soil;

    if (rockAmount > 0.0) {
        // Of the same stone, colour and light as the rocks that lie on it, its beds level here.
        // Mostly the light of the triangle itself, or the smoothed normals would wash the edges of the faces out
        vec3  hard   = normalize(mix(n, facet, 0.7));
        vec4  face   = groundStone(stone, rel, hard, dpdx, dpdy);
        vec3  broken = normalize(hard - face.xyz + dot(face.xyz, hard) * hard);
        lit = mix(lit, sunAndSky(broken, 1.0) * rockColour(damp, 0.0, world.y) * (1.0 + face.w), rockAmount);
    }
    return lit;
}
