#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
#ifndef MODEL
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Color;
#endif

layout(location = 0) out vec3 worldPos;
layout(location = 1) out float haze;
layout(location = 2) out vec4 vertexColor;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
#ifdef MODEL
    // A whole mob in one draw: TextureMat holds its size and colour, ColorModulator the haze.
    worldPos = Position * TextureMat[0].xyz + ModelOffset;
    haze = ColorModulator.w;
    vertexColor = TextureMat[1];
#else
    // Positions come relative to a block near the boxes; ModelOffset is where that is.
    worldPos = Position + ModelOffset;
    haze = UV0.x;
    vertexColor = Color;
#endif
}
