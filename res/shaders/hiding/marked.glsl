#version 460 core
// Lists the trees again of which marks.glsl has found some leaves of a part, for the command of that part.

layout(local_size_x = 64) in;

struct Command { uint indices; uint count; uint firstIndex; int baseVertex; uint start; };
layout(std430, binding = 0) readonly buffer Given { Command given[]; };
layout(std430, binding = 1) writeonly buffer Shown { uint shown[]; };
layout(std430, binding = 2) buffer Counts { uint counts[]; };           // how many each command has in the list
layout(std430, binding = 3) readonly buffer Marks { uint marks[]; };
layout(std430, binding = 4) readonly buffer Seen { uint seen[]; };
layout(std430, binding = 5) readonly buffer Owners { uint owners[]; };

layout(location = 0) uniform int count;     // of places in the list

void main() {
    uint i = gl_GlobalInvocationID.x;
    if (i >= uint(count) || marks[i] == 0u) return;
    uint command = owners[i];
    shown[given[command].start + atomicAdd(counts[command], 1u)] = seen[i];
}
