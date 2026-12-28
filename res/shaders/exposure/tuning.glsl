// How the eye gets used to the light, and how its picture is shown.  All that is to be tuned is here.
// Brightness is that of the picture as it is drawn, from 0 to 1.

// ---- How far the eye opens ----
const float ENOUGH_DAY   = 0.28;  // mean brightness from which on the picture is shown as drawn; open land has 0.4 to 0.6
const float ENOUGH_NIGHT = 0.18;  // the same at night and mostly at dusk, which then keep their mood; there it has 0.07 and 0.24
const float FOLLOWS      = 0.9;  // how much of what is missing to that is made up for: 0 nothing, 1 all of it
const float MOST_DAY     = 2.8;   // times brighter that a picture gets at most by day
const float MOST_NIGHT   = 1.5;   // and at night, which is to stay night

// ---- Against the sun, where it stays closed so that what stands before the sun is black ----
const float SUN_CLOSES  = 1.0;                  // how much of its opening is taken back: 0 nothing, 1 all of it
const vec2  SUN_ANGLES  = vec2(75.0, 35.0);     // degrees between the view and the sun at which that begins, and is full
const float GLARING     = 0.55;                 // brightness from which on light counts as glare, and the share of the picture
const vec2  GLARE_SHARE = vec2(0.01, 0.06);     // with it at which that begins and is full: behind a rock without any sky the eye opens

// ---- How fast, in seconds to do about two thirds of the way ----
const float OPENING = 0.9;        // into the dark
const float CLOSING = 0.6;        // into the light

// ---- Which pixels the eye measures, to find how bright the picture is (the mean brightness above) ----
// The first two together have to stay below 1.  Neither makes those pixels themselves darker or brighter.
const float IGNORE_DARKEST   = 0.23;  // 0.23: the darkest 23 % of the pixels are not measured.  Higher: dark places are brightened less
const float IGNORE_BRIGHTEST = 0.22;  // 0.22: nor are the brightest 22 %, such as sky between leaves.  Higher: dark places are brightened more
const float CORNERS_COUNT    = 0.45;  // how much a pixel in the corners counts: 1 as much as one in the middle, 0 not at all

// ---- How it is shown, all of it only as far as the eye has opened ----
const float CONTRAST    = 0.30;   // more contrast for every doubling of the brightness
const float BRIGHTENS   = 0.15;   // how much of that contrast what is brighter than the pivot gets: 1 all of it, which washes out leaves in the sun
const float HOLDS_BACK  = 0.50;   // how much less than the rest the sunlit parts of a dark place are brightened: 0 is as much
const vec2  SUNLIT      = vec2(0.25, 0.70);    // brightness as drawn from which on that begins, and is full
const float PIVOT_DAY   = 0.27;   // brightness that contrast leaves alone: darker gets darker, brighter gets brighter
const float PIVOT_NIGHT = 0.14;   // the same at night

// ---- Tonemapping, by AgX: how light from 0 to far beyond white becomes a picture ----
const float TONE_BRIGHTNESS     = 1.23;   // times brighter that the picture gets before it
const float TONE_CONTRAST_DAY   = 1.23;   // 1 is plain AgX, which is soft and flat; 1.35 is its look called Punchy
const float TONE_CONTRAST_DARKS = 1.00;   // the same by day for the darks alone: higher makes shadows blacker, lower shows more in them
const float TONE_HIGHLIGHTS     = 0.60;   // how far foam, clouds and other whites are spread up to real white: 0 leaves them light grey and flat, 0.7 is the most
const float TONE_CONTRAST_NIGHT = 0.95;   // the same at night, when more would swallow what little can be seen
const float TONE_SATURATION_DARKS = 1.05; // used INSTEAD of TONE_SATURATION in the darks, not on top of it; in between, one blends into the other
const float TONE_SATURATION     = 1.22;   // 1 is plain AgX, which is pale; 1.4 is Punchy

// ---- Colour correction, after all of that; on and off in the settings menu ----
const float WARMTH          = 0.00;                      // of the whole picture: 0 as drawn, more is warmer, below 0 is cooler
const float MIDS_SATURATION       = 1.02;                // how strong colours of middle brightness are: 1 as they are, 1.02 is 2 % more, below 1 is paler
const float HIGHLIGHTS_SATURATION = 1.02;                // the same for bright colours
const vec2  MIDS_FROM       = vec2(0.15, 0.35);          // brightness, 0 black to 1 white, over which shadows turn into mids; shadows keep their saturation
const vec2  HIGHLIGHTS_FROM = vec2(0.55, 0.80);          // and mids into highlights
const float GREENS_CALMER   = 0.15;                      // how much of their colour greens lose: 0 none, 1 all of it
const float GREENS_OLIVE    = 0.16;                      // how far they go towards olive and yellow: 0 not at all
const float REDS_STRONGER   = 0.25;                      // how much more colour reds and oranges get: 0 none
const vec3  SHADOWS_TINT    = vec3(0.98, 1.00, 1.02);    // times the red, green and blue of what is dark: slightly cool
const vec3  HIGHLIGHTS_TINT = vec3(1.01, 1.00, 0.99);    // and of what is bright, but for the blue sky: slightly warm

// ---- Only used while Tonemapping is OFF in the settings menu ----
// When the eye opens in a dark place, bright spots would go past white and lose all detail.  These two squeeze them back in.
const float SHOULDER    = 0.55;   // colours brighter than this are squeezed to fit below white; darker ones stay as they are.  Lower: softer highlights
const float KEEPS_HUE   = 0.75;   // colour of those squeezed highlights: 1 keeps it (a bright blue sky stays blue), 0 lets it fade towards white

// 1 by day to 0 at night, by the sine of the sun's height.  Lower by dusk, or it would be as bright as the day.
float dayShare(float height) { return smoothstep(-0.1, 0.5, height); }