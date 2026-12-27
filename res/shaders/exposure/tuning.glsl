// How the eye gets used to the light, and how its picture is shown.  All that is to be tuned is here.
// Brightness is that of the picture as it is drawn, from 0 to 1.

// ---- How far the eye opens ----
const float ENOUGH_DAY   = 0.30;  // mean brightness from which on the picture is shown as drawn; open land has 0.4 to 0.6
const float ENOUGH_NIGHT = 0.20;  // the same at night and mostly at dusk, which then keep their mood; there it has 0.07 and 0.24
const float FOLLOWS      = 0.9;  // how much of what is missing to that is made up for: 0 nothing, 1 all of it
const float MOST_DAY     = 3.0;   // times brighter that a picture gets at most by day
const float MOST_NIGHT   = 1.5;   // and at night, which is to stay night

// ---- How fast, in seconds to do about two thirds of the way ----
const float OPENING = 0.9;        // into the dark
const float CLOSING = 0.6;        // into the light

// ---- What counts ----
const float DARKEST   = 0.20;     // share of the picture, its darkest, that is left out of the mean
const float BRIGHTEST = 0.22;     // and its brightest, such as the sun and the sky between leaves
const float RIM       = 0.45;     // how much the corners count, against 1 in the middle

// ---- How it is shown, all of it only as far as the eye has opened ----
const float CONTRAST    = 0.42;   // more contrast for every doubling of the brightness
const float PIVOT_DAY   = 0.27;   // brightness that contrast leaves alone: darker gets darker, brighter gets brighter
const float PIVOT_NIGHT = 0.14;   // the same at night

// ---- Tonemapping, by AgX: how light from 0 to far beyond white becomes a picture ----
const float TONE_BRIGHTNESS     = 1.26;   // times brighter that the picture gets before it
const float TONE_CONTRAST_DAY   = 1.25;   // 1 is plain AgX, which is soft and flat; 1.35 is its look called Punchy
const float TONE_CONTRAST_NIGHT = 0.95;   // the same at night, when more would swallow what little can be seen
const float TONE_SATURATION     = 1.42;   // 1 is plain AgX, which is pale; 1.4 is Punchy

// ---- The same with tonemapping switched off in the settings menu, only as far as the eye has opened ----
const float SHOULDER    = 0.55;   // brightness from which on it is pressed together, so that nothing is cut off
const float KEEPS_HUE   = 0.75;   // there, 1 keeps a colour such as the sky's as it is, 0 lets it go pale as in a photo

// 1 by day to 0 at night, by the sine of the sun's height.  Lower by dusk, or it would be as bright as the day.
float dayShare(float height) { return smoothstep(-0.1, 0.5, height); }