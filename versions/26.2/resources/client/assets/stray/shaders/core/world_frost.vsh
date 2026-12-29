#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
#ifndef MODEL
in vec2 UV0;
in vec4 Color;
#endif

out vec3 worldPos;
out float haze;
out vec4 vertexColor;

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
