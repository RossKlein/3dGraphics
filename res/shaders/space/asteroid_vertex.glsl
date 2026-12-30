#version 460 core
#include "common/frame.glsl"
#include "common/unpack.glsl"

// A rock of the field that the opening flies through, see Asteroids.java.

layout(location = 0) in vec3 aPosition;   // metres from the mesh's origin
layout(location = 1) in vec4 aPacked;     // normal, see common/unpack.glsl

struct Rock {
    vec4 place;     // of its middle, metres; w: its scale
    vec4 axis;      // that it tumbles round, a unit vector; w: radians that it is turned round it at the start
    vec4 middle;    // in the mesh's own metres; w: radians a second that it tumbles by
    vec4 look;      // x: 0 to 1, how dark its stone is
};
layout(std430, binding = 0) readonly buffer Rocks { Rock rocks[]; };

uniform float uSeconds;     // since the opening began

out vec3 vRelPos;           // camera-relative, world axes
out vec3 vStonePos;         // metres in the rock's own space, as if it were no larger than in a world
out vec3 vStoneNormal;
flat out mat3 vTurn;        // from there to world axes
flat out float vDark;
flat out uint vSeed;

mat3 turned(vec3 axis, float by) {
    float c = cos(by), s = sin(by);
    vec3  a = axis * (1.0 - c);
    return mat3(a.x * axis + vec3(c, s * axis.z, -s * axis.y),
                a.y * axis + vec3(-s * axis.z, c, s * axis.x),
                a.z * axis + vec3(s * axis.y, -s * axis.x, c));
}

void main() {
    Rock rock  = rocks[gl_BaseInstance];
    vec3 away  = rock.place.xyz - uCameraPos;
    mat3 turn  = turned(rock.axis.xyz, rock.axis.w + rock.middle.w * uSeconds);
    vec3 local = (aPosition - rock.middle.xyz) * rock.place.w;
    vec3 rel   = away + turn * local;

    gl_Position  = uProjection * (uView * vec4(rel, 1.0));
    vRelPos      = rel;
    vStonePos    = local / LARGER;
    vStoneNormal = unpackNormal(aPacked);
    vTurn        = turn;
    vDark        = rock.look.x;
    vSeed        = uint(gl_BaseInstance);
}