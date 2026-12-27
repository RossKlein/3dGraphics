#version 460 core
#include "common/frame.glsl"
#include "common/ground.glsl"
#include "common/cellnoise.glsl"
#include "common/waves.glsl"
#include "common/breakers.glsl"
#include "common/seaplace.glsl"

// The surface of the sea: a round grid about the camera, moved by the waves.  Defines supplied by SeaShader.

layout(location = 1) in ivec2 aPatch;    // which one round the camera, and which one out from it

uniform int   gridRows;

out vec3  vRel;         // camera-relative, world axes
out vec2  vRest;        // where the water there is without waves
out vec4  vStrength;    // of each size of wave
out float vRise;        // metres above the still sea, by the waves of the wind alone
out vec4  vCoast;       // of Coast: sea, depth, share, open
out vec3  vOut;         // and out_, rough

void main() {
    int   row    = aPatch.y * PATCH + gl_VertexID / (PATCH + 1);
    int   column = (aPatch.x * PATCH + gl_VertexID % (PATCH + 1)) % COLUMNS;
    float angle  = float(column) * STEP;
    float far    = row >= gridRows ? HORIZON : gridHeight * sinh(float(row) * STEP);
    vRest = far * vec2(cos(angle), sin(angle));

    Sea sea   = seaFrom(vRest);
    vStrength = sea.strength;
    vCoast    = vec4(sea.coast.sea, sea.coast.depth, sea.coast.share, sea.coast.open);
    vOut      = vec3(sea.coast.out_, sea.coast.rough);
    vRise     = sea.windRise;
    vRel      = vec3(vRest.x + sea.shift.x, sea.shift.y - uCameraPos.y, vRest.y + sea.shift.z);
    gl_Position = uProjection * (uView * vec4(vRel, 1.0));
}
