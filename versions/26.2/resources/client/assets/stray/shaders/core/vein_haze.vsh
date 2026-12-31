#version 330

// Gemstone veins into their own layer (see VeinHaze). ModelOffset is where the mesh's origin is in the world.
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;

out vec3 worldPos;
out vec4 tint;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    worldPos = Position + ModelOffset;
    tint = Color * ColorModulator;
}
