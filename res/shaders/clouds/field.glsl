// Where there is cloud, and how thick.  Needs common/frame.glsl and common/cloudshade.glsl.
//
// Low clouds are a field in three dimensions.  They have flat undersides, all at one height, and round tops, that are the higher the more of
// the noise there is.  uClouds says how much there is of what where there is any; the weather map, stretched over
// whole continents, where there is none, some and much, and once more, over some kilometres, how that is spread.
// Everything is in metres of the air, which drifts: at.xz counts from where the wind started, at.y from CLOUD_BASE.

layout(binding = 0) uniform sampler3D cloudShape;      // see clouds/noise.glsl
layout(binding = 1) uniform sampler3D cloudDetail;
layout(binding = 2) uniform sampler3D cloudWeather;    // WeatherMap: low clouds, how tall, cirrus, ripples; over time by its third axis

const float SHAPE_TILE      = CLOUD_PERIOD / 6.0;
const float SHAPE_TEXEL     = SHAPE_TILE / 128.0;
const float BULGE_TILE      = CLOUD_PERIOD / 21.0;    // of the detail as well: lumps some 300 m across and smaller
const float DETAIL_TILE     = 290.0;
const float FINEST_TILE     = 53.0;                  // of the same once more, near by
const float FINEST_TO       = 700.0;                 // metres away at which that ends
const float LANDS           = 256000.0;              // metres that the map of the lands spans: some 50 km from much cloud to little
const float GROUPS          = 8700.0;                // and that the finest map of cover spans, for groups of clouds and single ones
const float WEATHER_SECONDS = 2400.0;                // for the map to go through all of its times
const float RISING          = 1.1;                   // metres a second that the noise moves up through a cloud, so that it billows

const float FLAT_HIGH  = 700.0;     // metres from the underside of fluffy clouds to the highest top
const float TALL_HIGH  = 3300.0;    // and of towering ones
const float SOLID      = 12.0;      // how soon from its side inwards a cloud is as thick as it gets
const float BULGES     = 0.30;      // how far the lumps stand out of it
const float ERODED     = 0.075;     // how far the fine noise eats into it
const float EXTINCTION = 0.034;     // light lost to a metre of it

float highest() { return mix(FLAT_HIGH, TALL_HIGH, uClouds.y); }

vec4 weatherAt(vec2 at) { return textureLod(cloudWeather, vec3(at / CLOUD_PERIOD, uAirSeconds / WEATHER_SECONDS), 0.0); }

// The weather of whole lands: 0 to 1 for each sort, every value as common as any other.  It changes more slowly.
vec4 landsAt(vec2 at) { return textureLod(cloudWeather, vec3(at / LANDS + 0.37, uAirSeconds / (3.0 * WEATHER_SECONDS)), 0.0); }

const float NONE_TO = 0.20;    // of the lands' x: up to where there is none.  From there on it is one long slope,
const float MUCH    = 1.6;     // up to this, times uClouds.x,
const float SLOPE   = 1.5;     // slow at first

// Times uClouds.x, how much low cloud there is over a land.  A sky that is grey is so everywhere.
float muchOver(vec4 land) {
    float much = MUCH * pow(max((land.x - NONE_TO) / (1.0 - NONE_TO), 0.0), SLOPE);
    return mix(much, 1.0, smoothstep(0.55, 0.95, uClouds.x));
}

// How far inside of a cloud a point is, below 0 for outside, without fine noise.  up is 0 at the underside to 1 at the top.
float insideCloud(vec3 at, vec4 land, float lod, out float up) {
    up = 0.0;
    float mean  = min(uClouds.x * muchOver(land), 1.0);
    if (mean < 0.01) return -1.0;
    vec4  here  = weatherAt(at.xz);
    // Cover over ever smaller distances: kilometres, groups of clouds, single ones.  They are multiplied, so that where any of
    // them is low the sky is open, and few places have much.  A closed sky has hardly any of it.
    float group = textureLod(cloudWeather, vec3(at.xz / GROUPS + 0.61, uAirSeconds / WEATHER_SECONDS), 0.0).x;
    float broken = mean * (0.15 + 1.7 * here.x) * (0.10 + 1.8 * group);
    float cover = clamp(mix(broken, mean + 0.2 * (here.x - 0.5), smoothstep(0.55, 0.95, mean)), 0.0, 0.98);
    if (cover < 0.02) return -1.0;
    up = at.y / mix(FLAT_HIGH, TALL_HIGH, uClouds.y * smoothstep(0.35, 0.80, here.y) * smoothstep(0.30, 0.60, land.y));
    if (up <= 0.0 || up >= 1.0) return -1.0;
    float shape = textureLod(cloudShape, (at - vec3(0.0, RISING * uAirSeconds, 0.0)) / SHAPE_TILE, lod).r;
    float inside = shape - 1.0 + cover * smoothstep(0.0, 0.05, up) * (1.0 - up * up);
    if (inside <= 0.0) return inside;
    float bulge = textureLod(cloudDetail, (at - vec3(0.0, 1.5 * RISING * uAirSeconds, 0.0)) / BULGE_TILE, lod).r;
    // less at the underside, which is flat
    return inside - BULGES * (1.0 - bulge) * mix(0.35, 1.0, smoothstep(0.0, 0.3, up)) * (1.0 - 0.6 * smoothstep(0.1, 0.5, inside));
}

// 0 to 1.  inside is what the function above says, dist how far from the camera it is.
float thickness(vec3 at, float inside, float up, float dist, float lod) {
    float lump = textureLod(cloudDetail, (at - vec3(0.0, 2.0 * RISING * uAirSeconds, 0.0)) / DETAIL_TILE, lod).r;
    float near = 1.0 - smoothstep(0.5 * FINEST_TO, FINEST_TO, dist);
    if (near > 0.0) lump = mix(lump, textureLod(cloudDetail, at / FINEST_TILE, 0.0).r, 0.28 * near);
    // round above, frayed below
    float eaten = mix(lump, 1.0 - lump, smoothstep(0.05, 0.25, up));
    return clamp((inside - ERODED * eaten) * SOLID, 0.0, 1.0);
}
