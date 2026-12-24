// Per-frame values shared by all shaders, uploaded once by FrameUniforms.
// The member order and std140 padding must match its layout.
layout(std140, binding = 0) uniform FrameData {
    mat4  uView;          // rotation only: positions are relative to the camera
    mat4  uProjection;
    vec3  uCameraPos;     float uTimeOfDay;     // 0=midnight, 0.25=dawn, 0.5=noon, 0.75=dusk
    vec3  uSunDir;        float uSunIntensity;  // direction toward the sun; 0 when it is not in view
    vec3  uSunColor;      float uHazeStart;
    vec2  uSunScreen;     float uHazeDensity;   float uAspect;   // sun UV; width / height
};
