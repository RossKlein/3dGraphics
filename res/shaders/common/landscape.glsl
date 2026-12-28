// How the terrain colours and lights its ground, shared with what has to run into it without a seam.
// Needs common/frame.glsl, common/rock.glsl, common/sandstone.glsl, common/stone.glsl,
// common/bare.glsl and common/ground.glsl.

#include "common/wetrock.glsl"

// The mottling of soil.
float landGrain(vec2 worldXZ) {
    return landNoise(worldXZ / 4.0);
}

// ---- Which stone ----------------------------------------------------
// The ground says it at its cells only, so where cells differ each pixel picks one.  The colour is not bound to that: it goes
// over from red to white by itself, more slowly.

const float ROCK_STRAY = 1.7;     // cells that a pixel looks aside, which makes the border ragged and hides the cells
const float ROCK_SEAM  = 0.30;    // how far both textures show beside it: less is sharper

struct GroundRock {
    int   first, second;    // of the world's stones
    float share;            // of the second, 0 to 0.5
    float white;            // 0 for red to 1
};

// The four cells around a point of a ring, in the order of textureGather: (0, 1), (1, 1), (1, 0), (0, 0).
ivec4 rocksAround(int ring, ivec2 cell) {
    ivec2 step = (uRingOrigins[ring].xy + clamp(cell, 0, NQ - 1)) & (NV - 1);
    return ivec4(textureGather(groundColour, vec3(vec2(step + 1) / float(NV), ring), 1) * 255.0 + 0.5);
}

// cell is the point in the cells of the ring, and world its x and z in metres.
GroundRock groundRock(int ring, vec2 cell, vec2 world) {
    vec2 at = cell;
    ivec4 around = rocksAround(ring, ivec2(floor(at)));
    ivec4 far    = ivec4(rocksAround(ring, ivec2(floor(at)) - 2).xz, rocksAround(ring, ivec2(floor(at)) + 2).xz);
    if (around == ivec4(around.x) && far == around) return GroundRock(around.x & 7, 0, 0.0, float(around.x >> 3) / 31.0);

    vec2 fine = world / (1.7 * uRings[ring].z);
    at += ROCK_STRAY * (vec2(landNoise(fine + 11.0), landNoise(fine + 57.0))
                        + 0.5 * vec2(landNoise(fine * 3.1 + 23.0), landNoise(fine * 3.1 + 83.0)) - 0.75);
    ivec2 corner = ivec2(floor(at));
    vec2  f      = at - vec2(corner);
    around       = rocksAround(ring, corner);
    vec4  weight = vec4((1.0 - f.x) * f.y, f.x * f.y, f.x * (1.0 - f.y), (1.0 - f.x) * (1.0 - f.y));

    GroundRock rock = GroundRock(0, 0, 0.0, dot(weight, vec4(around >> 3)) / 31.0);
    around &= 7;
    float most = -1.0, next = -1.0;
    for (int i = 0; i < 4; i++) {
        float all = dot(weight, vec4(equal(around, ivec4(around[i]))));
        if (all > most) {
            if (around[i] != rock.first) {
                next = most;
                rock.second = rock.first;
            }
            most = all;
            rock.first = around[i];
        } else if (around[i] != rock.first && all > next) {
            next = all;
            rock.second = around[i];
        }
    }
    if (next > 0.0) rock.share = 0.5 * (1.0 - smoothstep(0.0, ROCK_SEAM, most - next));
    return rock;
}

// As groundStone of common/stone.glsl, of both stones where they meet.
vec4 groundRockFace(GroundRock rock, vec3 rel, vec3 n, vec3 dpdx, vec3 dpdy) {
    vec4 face = groundStone(rock.first, rel, n, dpdx, dpdy);
    return rock.share > 0.0 ? mix(face, groundStone(rock.second, rel, n, dpdx, dpdy), rock.share) : face;
}

// ---- The ground -----------------------------------------------------

// What a point of ground is made of.  Where soil runs out over stone it is something between the two, which is then lit as one.
struct Land {
    vec3 colour;
    vec3 normal;    // that is lit
    float bare;     // 0 to 1: how much of it is stone
};

// world is in metres, y above sea level; n is the smooth normal and facet that of the triangle; soil and soilNormal are
// those of common/soil.glsl and rock is how bare the ground is; pixel is the metres of map that one pixel covers; ring and
// cell say where on the rings of common/ground.glsl it is; rel is the point from the camera, and dpdx and dpdy how that changes from pixel to pixel.
Land landscape(vec3 world, vec3 n, vec3 facet, vec3 soil, vec3 soilNormal, float rock, float damp, float pixel,
               int ring, vec2 cell, vec3 rel, vec3 dpdx, vec3 dpdy) {
    float rockAmount = bareRock(world, n, rock, pixel);

    float grain = landGrain(world.xz);
    Land  land  = Land(soil, soilNormal, rockAmount);

    if (rockAmount > 0.0) {
        // Of the same stone, colour and light as the rocks that lie on it, its beds level here.
        // Mostly the light of the triangle itself, or the smoothed normals would wash the edges of the faces out
        vec3  hard   = normalize(mix(n, facet, 0.7));
        GroundRock here = groundRock(ring, cell, world.xz);
        vec4  face   = groundRockFace(here, rel, hard, dpdx, dpdy);
        vec3  broken = normalize(hard - face.xyz + dot(face.xyz, hard) * hard);
        vec3  colour = sandstoneColour(here.white, world, smoothstep(0.75, 0.45, hard.y), face.w, 0.0, damp,
                                       length(rel)) * rockWet(ring, cell, rel, world);
        land.colour = mix(soil, colour * (1.0 + face.w), rockAmount);
        land.normal = normalize(mix(soilNormal, broken, rockAmount));
    }
    return land;
}
