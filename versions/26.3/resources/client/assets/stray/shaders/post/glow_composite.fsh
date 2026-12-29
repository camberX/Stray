#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

uniform sampler2D InSampler;
uniform sampler2D MaskSampler;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

float vanillaA(vec4 sampleColor) {
    return sampleColor.a > 0.92 ? 1.0 : 0.0;
}

// Alpha 1..32/255 marks a mob filled with the haze (MobGlowRenderer.hazeColor): 1 has no glow,
// 2..32 stand for a glow of 15..90%.
float hazeGlow(float a) {
    float mark = floor(a * 255.0 + 0.5);
    return mark < 1.5 ? 0.0 : 0.15 + (mark - 2.0) / 30.0 * 0.75;
}

float espA(vec4 sampleColor) {
    if (sampleColor.a < 0.13) {
        return hazeGlow(sampleColor.a);
    }
    if (sampleColor.a > 0.9045 && sampleColor.a <= 0.92) {
        return 0.85;
    }
    return (sampleColor.a > 0.001 && sampleColor.a <= 0.92) ? sampleColor.a : 0.0;
}

// Alpha 231..234/255 (between the ESP opacity range and vanilla glow) marks "outline + fill":
// the shape itself is filled at 20/35/50/65%.
float fillA(vec4 sampleColor) {
    if (sampleColor.a <= 0.9045 || sampleColor.a > 0.92) {
        return 0.0;
    }
    float level = clamp(floor(sampleColor.a * 255.0 + 0.5) - 231.0, 0.0, 3.0);
    return 0.2 + 0.15 * level;
}

vec4 vanillaSobel(vec2 oneTexel) {
    vec4 center = texture(MaskSampler, texCoord);
    vec4 left = texture(MaskSampler, texCoord - vec2(oneTexel.x, 0.0));
    vec4 right = texture(MaskSampler, texCoord + vec2(oneTexel.x, 0.0));
    vec4 up = texture(MaskSampler, texCoord - vec2(0.0, oneTexel.y));
    vec4 down = texture(MaskSampler, texCoord + vec2(0.0, oneTexel.y));
    float ca = vanillaA(center);
    float la = vanillaA(left);
    float ra = vanillaA(right);
    float ua = vanillaA(up);
    float da = vanillaA(down);
    float total = clamp(abs(ca - la) + abs(ca - ra) + abs(ca - ua) + abs(ca - da), 0.0, 1.0);
    vec3 outColor = center.rgb * ca + left.rgb * la + right.rgb * ra + up.rgb * ua + down.rgb * da;
    return vec4(outColor * 0.2, total);
}

void main() {
    vec2 oneTexel = 1.0 / InSize;
    vec4 blur = texture(InSampler, texCoord);
    vec4 mask = texture(MaskSampler, texCoord);
    float inside = espA(mask);

    float n = inside;
    n = max(n, espA(texture(MaskSampler, texCoord + vec2(oneTexel.x, 0.0))));
    n = max(n, espA(texture(MaskSampler, texCoord - vec2(oneTexel.x, 0.0))));
    n = max(n, espA(texture(MaskSampler, texCoord + vec2(0.0, oneTexel.y))));
    n = max(n, espA(texture(MaskSampler, texCoord - vec2(0.0, oneTexel.y))));
    n = max(n, espA(texture(MaskSampler, texCoord + vec2(oneTexel.x, oneTexel.y))));
    n = max(n, espA(texture(MaskSampler, texCoord + vec2(-oneTexel.x, oneTexel.y))));
    n = max(n, espA(texture(MaskSampler, texCoord + vec2(oneTexel.x, -oneTexel.y))));
    n = max(n, espA(texture(MaskSampler, texCoord + vec2(-oneTexel.x, -oneTexel.y))));
    float rim = max(n - inside, 0.0);

    float outer = max(blur.a - inside, 0.0);
    outer = pow(clamp(outer, 0.0, 1.0), 0.62);

    vec3 color = blur.rgb / max(blur.a, 0.001);
    if (inside > 0.001) {
        color = mask.rgb / max(mask.a < 0.13 ? inside : mask.a, 0.001);
    }

    float espAout = (outer * 1.05 + rim * 0.92) * (1.0 - inside);
    espAout = clamp(espAout, 0.0, 1.0);
    vec4 vanilla = vanillaSobel(oneTexel);
    vec3 vanillaColor = vanilla.rgb / max(vanilla.a, 0.001);

    // ENTITY_OUTLINE_BLIT uses SRC_ALPHA, so keep straight (unpremultiplied) RGB.
    // Mixing premul RGB here was the black vignette at the halo edge.
    float alpha = clamp(espAout + vanilla.a, 0.0, 1.0);
    vec3 rgb = alpha > 0.001
        ? (color * espAout + vanillaColor * vanilla.a) / alpha
        : vec3(0.0);
    float fill = fillA(mask);
    if (fill > 0.001) {
        vec3 fillColor = mask.rgb / max(mask.a, 0.001);
        float outA = alpha + fill * (1.0 - alpha);
        rgb = (rgb * alpha + fillColor * fill * (1.0 - alpha)) / max(outA, 0.001);
        alpha = outA;
    }
    fragColor = vec4(rgb, alpha);
}
