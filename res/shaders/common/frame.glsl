// Per-frame values shared by all shaders, uploaded once by FrameUniforms.
// The member order and std140 padding must match its layout.
layout(std140, binding = 0) uniform FrameData {
    mat4  uView;          // rotation only: positions are relative to the camera
    mat4  uProjection;
    vec3  uCameraPos;     float uTimeOfDay;     // 0=midnight, 0.25=dawn, 0.5=noon, 0.75=dusk
    vec3  uSunDir;        float uSunIntensity;  // direction toward the sun; 0 when it is not in view
    vec3  uSunColor;      float uHazeStart;
    vec2  uSunScreen;     float uHazeDensity;   float uAspect;   // sun UV; width / height
    uint  uDitherTurn;    // of 64, how far the thresholds of common/dither.glsl are turned on in this frame
    float uAirSeconds;       // of the weather
    vec2  uDrift;         // metres along x and z that the wind has carried the clouds so far
    vec4  uWind;          // xy: where it blows to, a unit vector; z: how hard, 1 for a fresh wind; w: 1 if clouds shade the ground
    vec4  uClouds;        // 0 to 1 each: low clouds, how tall those get, cirrus, ripples
    float uHazeBend;      // 1: haze thickens evenly beyond uHazeStart; more: hardly at first and then ever faster, see Haze.java
    float uAroundPer;     // 1 / metres across the map of common/surroundings.glsl, 0 if there is none
    vec2  uAroundCentre;  // where its middle is from the camera, along x and z
};
