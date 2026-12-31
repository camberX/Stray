#version 330
#extension GL_ARB_separate_shader_objects : require

// Gemstone veins into their own layer (see VeinHaze). ModelOffset is where the mesh's origin is in the world.
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;

layout(location = 0) out vec3 worldPos;
layout(location = 1) out vec4 tint;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    worldPos = Position + ModelOffset;
    tint = Color * ColorModulator;
}
