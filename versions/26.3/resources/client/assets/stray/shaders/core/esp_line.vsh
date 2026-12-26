#version 330
#extension GL_ARB_separate_shader_objects : require

// Vanilla's line shader for lines kept on the graphics card (see EspGpu).
#include <minecraft:fog.glsl>
#include <minecraft:globals.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec3 Normal;
layout(location = 3) in float LineWidth;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 vertexColor;

const float NEAR = -0.05;
const float VIEW_SHRINK = 1.0 - (1.0 / 256.0);
const mat4 VIEW_SCALE = mat4(
    VIEW_SHRINK, 0.0, 0.0, 0.0,
    0.0, VIEW_SHRINK, 0.0, 0.0,
    0.0, 0.0, VIEW_SHRINK, 0.0,
    0.0, 0.0, 0.0, 1.0
);

void main() {
    // Stored round the mesh's own origin; ModelOffset moves it to the camera.
    vec3 pos = Position + ModelOffset;
    vec4 view = ModelViewMat * vec4(pos, 1.0);
    vec3 along = mat3(ModelViewMat) * Normal;

    // An end behind you slides along the line to just in front of the camera, as vanilla does
    // on the CPU: dividing by a negative w would throw it across the screen.
    if (view.z > NEAR) {
        if (abs(along.z) < 1.0e-6) {
            gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
            sphericalVertexDistance = 0.0;
            cylindricalVertexDistance = 0.0;
            vertexColor = vec4(0.0);
            return;
        }
        view.xyz += along * ((NEAR - view.z) / along.z);
    }

    vec4 linePosStart = ProjMat * VIEW_SCALE * view;
    vec4 linePosEnd = ProjMat * VIEW_SCALE * vec4(view.xyz + along, 1.0);

    vec3 ndc1 = linePosStart.xyz / linePosStart.w;
    vec3 ndc2 = linePosEnd.xyz / linePosEnd.w;

    vec2 lineScreenDirection = normalize((ndc2.xy - ndc1.xy) * ScreenSize);
    vec2 lineOffset = vec2(-lineScreenDirection.y, lineScreenDirection.x) * LineWidth / ScreenSize;

    if (lineOffset.x < 0.0) {
        lineOffset *= -1.0;
    }

    float side = gl_VertexIndex % 2 == 0 ? 1.0 : -1.0;
    gl_Position = vec4((ndc1 + side * vec3(lineOffset, 0.0)) * linePosStart.w, linePosStart.w);

    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);
    vertexColor = Color;
}
