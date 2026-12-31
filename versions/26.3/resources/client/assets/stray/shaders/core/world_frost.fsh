#version 330
#extension GL_ARB_separate_shader_objects : require

// The inside of a GlowBox: the blurred world at this very pixel, tinted, with slow molten
// swirls drifting through it. ColorModulator holds the time in
// seconds and the size of the screen.
#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
uniform sampler2D NoiseSampler;
#ifdef MODEL
uniform sampler2D MaskSampler;
#endif

layout(location = 0) in vec3 worldPos;
layout(location = 1) in float haze;
layout(location = 2) in vec4 vertexColor;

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

#ifdef MODEL
// Whether a pixel belongs to a mob of this one's kind: marked for the haze, in exactly this line's colour.
bool marked(ivec2 at) {
    vec4 mask = texelFetch(MaskSampler, clamp(at, ivec2(0), textureSize(MaskSampler, 0) - 1), 0);
    vec3 off = abs(mask.rgb - TextureMat[2].rgb);
    return mask.a > 0.0 && mask.a <= 0.13 && max(off.r, max(off.g, off.b)) < 0.0025;
}

bool ring(ivec2 at, float reach) {
    int steps = reach < 2.6 ? 8 : 16;
    for (int i = 0; i < steps; i++) {
        float angle = float(i) * 6.2831853 / float(steps);
        if (marked(at + ivec2(round(vec2(cos(angle), sin(angle)) * reach)))) {
            return true;
        }
    }
    return false;
}
#endif

void main() {
#ifdef MODEL
    // Only where the outline buffer has a mob marked for the haze, and a line around it.
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    if (!marked(pixel)) {
        if (TextureMat[2].a <= 0.0) {
            discard;
        }
        // Rings around the pixel: the line's own width, smaller ones for thin limbs, and a wider one that softens its edge.
        float width = TextureMat[3].x;
        float edge = 0.0;
        for (float reach = width; reach > 0.5 && edge <= 0.0; reach -= 3.0) {
            edge = ring(pixel, reach) ? 1.0 : 0.0;
        }
        if (edge <= 0.0 && ring(pixel, width + 0.8)) {
            edge = 0.5;
        }
        if (edge <= 0.0) {
            discard;
        }
        fragColor = vec4(TextureMat[2].rgb, TextureMat[2].a * edge);
        return;
    }
#endif
    vec2 size = ColorModulator.yz;
    vec2 at = gl_FragCoord.xy / size;
    vec3 tint = vertexColor.rgb;
    float amount = vertexColor.a;
    float light = 0.0;
    if (haze > 0.0) {
        float time = ColorModulator.x;
        vec3 p = worldPos * 0.9 - vec3(0.0, time * 0.16, 0.0);
        // Noise bent by noise: it folds over itself like something molten.
        vec2 bend = noise(p + vec3(time * 0.11, 0.0, time * -0.09)) - 0.5;
        vec3 q = p * 1.4 + vec3(bend.x, bend.y, bend.x - bend.y) * 2.6;
        float melt = noise(q).x * 0.55 + noise(q * 2.03 + 17.1).x * 0.3 + noise(q * 4.01 + 41.7).x * 0.15;
        at += (bend + (melt - 0.5)) * haze * vec2(size.y / size.x, 1.0) * 0.045;
        float veins = smoothstep(0.42, 0.72, melt);
        light = (veins - 0.4) * haze;
        amount = clamp(amount * (1.0 + (veins - 0.35) * 1.8 * haze), 0.0, 1.0);
    }
    vec3 color = mix(texture(Sampler0, clamp(at, 0.0, 1.0)).rgb, tint, amount);
    // The swirls glow a little in the colour, or in plain light without one.
    vec3 shine = mix(vec3(1.0), tint, min(1.0, vertexColor.a * 4.0));
    fragColor = vec4(clamp(color + shine * light * 0.16, 0.0, 1.0), 1.0);
}
