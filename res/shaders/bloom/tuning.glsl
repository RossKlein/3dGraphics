// How what is brighter than white glows on the picture ("bloom").

const float BLOOM_STRENGTH = 0.18;                 // of that light, how much is spread: the simplest one to change
const float BLOOM_MIDDAY   = 3.0;                  // times that strength while the sun is high: 1 is the same all day
const vec2  BLOOM_HIGH     = vec2(0.35, 0.75);     // sine of the sun's height over which that comes in: below the first, sundown stays as it is
const vec2  BLOOM_FROM     = vec2(0.95, 1.35);     // brightness as drawn, 1 being white, over which that begins: lower and all of a bright sky glows
const float BLOOM_MOST     = 2.8;                  // as drawn, the brightest that counts, or the sun would white out all around it
const float BLOOM_WIDE     = 0.85;                 // how much each wider ring counts by the one within it: more is wider and softer
