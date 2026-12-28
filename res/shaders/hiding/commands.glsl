#version 460 core
// Writes how many of each bucket are to be drawn into the commands, after each round of test.glsl and after marked.glsl.  There are four lots
// of commands, one after the other: for what the first round found, for what the second did, for both, and for what then shows.
// Defines supplied by HidingShader: SECOND for after the second round, SHOWN for after marked.glsl.

layout(local_size_x = 64) in;

struct Command {
    uint indices;
    uint count;     // of copies; as they come, the number of their bucket instead
    uint firstIndex;
    int  baseVertex;
    uint start;     // in the list
};
layout(std430, binding = 0) readonly buffer Given { Command given[]; };
layout(std430, binding = 1) buffer Commands { Command commands[]; };
layout(std430, binding = 2) readonly buffer Buckets { uint buckets[]; };

layout(location = 0) uniform int count;

void main() {
    uint i = gl_GlobalInvocationID.x, lot = uint(count);
    if (i >= lot) return;
    Command c    = given[i];
    uint    seen = buckets[c.count], start = c.start;
    c.count      = seen;
#if defined(SHOWN)
    commands[3u * lot + i] = c;
#elif defined(SECOND)
    commands[2u * lot + i] = c;
    uint before  = commands[i].count;
    c.count      = seen - before;
    c.start      = start + before;
    commands[lot + i] = c;
#else
    commands[i]  = c;
#endif
}