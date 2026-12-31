#version 330
#extension GL_ARB_separate_shader_objects : require

// The molten haze of vein_haze over the whole title screen.
// ColorModulator: the accent. TextureMat[0]: time in seconds, width, height, and how much
// darker the left side is for text standing on it. TextureMat[1]: how far the haze has risen, the
// mouse as seen from the middle in screen heights, and how much the mouse counts.
#include <minecraft:dynamictransforms.glsl>

uniform sampler2D NoiseSampler;

layout(location = 0) in vec2 texCoord;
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

// The colour turned around the grey axis: a neighbouring hue.
vec3 turn(vec3 c, float a) {
    vec3 k = vec3(0.57735);
    return c * cos(a) + cross(k, c) * sin(a) + k * dot(k, c) * (1.0 - cos(a));
}

void main() {
    float time = TextureMat[0].x;
    vec2 size = TextureMat[0].yz;
    vec2 at = (texCoord - 0.5) * vec2(size.x / size.y, 1.0);
    // The mouse pushes the haze aside and warms it.
    vec2 away = at - TextureMat[1].yz;
    float near = exp(-dot(away, away) * 9.0) * TextureMat[1].w;
    at -= away * near * 0.22;
    vec3 p = vec3(at * 1.55 + 40.0, 9.0 + time * 0.035) - vec3(0.0, time * 0.05, 0.0);
    // Noise bent by noise, twice: it folds over itself like something molten.
    vec2 bend = noise(p + vec3(time * 0.03, 0.0, time * -0.025)) - 0.5;
    vec2 fold = noise(p * 1.9 + vec3(bend * 2.2, 3.7)) - 0.5;
    vec3 q = p * 1.3 + vec3(bend + fold * 0.8, bend.x - bend.y) * 2.4;
    float melt = noise(q).x * 0.58 + noise(q * 2.03 + 17.1).x * 0.28 + noise(q * 4.01 + 41.7).x * 0.14;
    float risen = TextureMat[1].x;
    float front = risen * 2.0 - texCoord.y - (melt - 0.5) * 1.1;
    melt += near * 0.07;
    float body = smoothstep(0.26, 0.74, melt);
    float veins = smoothstep(0.52, 0.80, melt);
    vec3 accent = ColorModulator.rgb;
    vec3 far = max(turn(accent, 0.75), 0.0);
    vec3 tint = mix(accent, far, smoothstep(0.3, 0.7, noise(p * 0.8 + 71.0).y));
    vec3 color = vec3(0.022, 0.024, 0.032) + tint * (0.05 + 0.50 * body * body);
    color += mix(tint, vec3(1.0), 0.35) * veins * veins * 0.34;
    // Rising out of the bottom edge, hot along its front.
    float up = risen >= 1.0 ? 1.0 : smoothstep(0.0, 0.4, front);
    color = color * up + mix(tint, vec3(1.0), 0.3) * up * (1.0 - up) * 1.1 * (1.0 - risen);
    // Darker behind the text, and in the corners.
    color *= mix(1.0 - 0.58 * TextureMat[0].w, 1.0, smoothstep(-0.85, 0.25, at.x));
    color *= 1.0 - 0.35 * smoothstep(0.5, 1.15, length(at));
    float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    fragColor = vec4(color + grain / 255.0, 1.0);
}
