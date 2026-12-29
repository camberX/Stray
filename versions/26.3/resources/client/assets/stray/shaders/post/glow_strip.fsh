#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

// Alpha 1..32/255 marks a mob filled with the haze (MobGlowRenderer.hazeColor): 1 has no glow,
// 2..32 stand for a glow of 15..90%.
float hazeGlow(float a) {
    float mark = floor(a * 255.0 + 0.5);
    return mark < 1.5 ? 0.0 : 0.15 + (mark - 2.0) / 30.0 * 0.75;
}

void main() {
    vec4 color = texture(InSampler, texCoord);
    // Vanilla GLOWING is written fully opaque. ESP and block outline stay at
    // config opacity (0.15–0.90), so drop the opaque samples before the ESP blur.
    if (color.a > 0.92) {
        fragColor = vec4(0.0);
    } else {
        // Alpha 231..234/255 marks "outline + fill" ESP; its halo uses a strong fixed opacity.
        float a = color.a > 0.9045 ? 0.85 : color.a < 0.13 ? hazeGlow(color.a) : color.a;
        // Premultiply so empty texels cannot pull the halo RGB toward black.
        fragColor = vec4(color.rgb * a, a);
    }
}
