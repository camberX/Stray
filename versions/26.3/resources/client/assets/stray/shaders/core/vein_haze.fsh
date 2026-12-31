#version 330
#extension GL_ARB_separate_shader_objects : require

// The molten haze of world_frost in a gemstone's colour. TextureMat[0].x holds the time in seconds.
#include <minecraft:dynamictransforms.glsl>

uniform sampler2D NoiseSampler;

layout(location = 0) in vec3 worldPos;
layout(location = 1) in vec4 tint;

layout(location = 0) out vec4 fragColor;

// Two smooth 3D noises in one lookup (see HazeNoise for how the picture is laid out).
vec2 noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec2 at = i.xy + vec2(37.0, 239.0) * mod(i.z, 256.0) + f.xy + 0.5;
    vec4 n = textureLod(NoiseSampler, at / 256.0, 0.0);
    return mix(n.rb, n.ga, f.z);
}

void main() {
    float time = TextureMat[0].x;
    vec3 p = worldPos * 0.9 - vec3(0.0, time * 0.16, 0.0);
    // Noise bent by noise: it folds over itself like something molten.
    vec2 bend = noise(p + vec3(time * 0.11, 0.0, time * -0.09)) - 0.5;
    vec3 q = p * 1.4 + vec3(bend.x, bend.y, bend.x - bend.y) * 2.6;
    float melt = noise(q).x * 0.55 + noise(q * 2.03 + 17.1).x * 0.3 + noise(q * 4.01 + 41.7).x * 0.15;
    float veins = smoothstep(0.36, 0.7, melt);
    // Thin fog everywhere, thick and lighter where it gathers.
    float amount = clamp(tint.a * (0.75 + veins * 1.35), 0.02, 0.95);
    fragColor = vec4(mix(tint.rgb * (0.82 + 0.18 * veins), vec3(1.0), veins * veins * 0.22), amount);
}
