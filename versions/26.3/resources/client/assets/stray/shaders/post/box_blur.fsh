#version 330
#extension GL_ARB_separate_shader_objects : require

// One direction of a gaussian blur. Each lookup sits between two pixels and reads both.
uniform sampler2D InSampler;

layout(std140) uniform BlurConfig {
    vec2 BlurDir;
    float Width;
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 stride = BlurDir / vec2(textureSize(InSampler, 0));
    vec3 sum = texture(InSampler, texCoord).rgb;
    float total = 1.0;
    float fall = -0.5 / max(Width * Width, 0.000001);
    float reach = Width * 2.5;
    for (float i = 1.0; i <= reach; i += 2.0) {
        float near = exp(fall * i * i);
        float far = exp(fall * (i + 1.0) * (i + 1.0));
        float both = near + far;
        vec2 at = stride * (i + far / both);
        sum += (texture(InSampler, texCoord + at).rgb + texture(InSampler, texCoord - at).rgb) * both;
        total += both * 2.0;
    }
    fragColor = vec4(sum / total, 1.0);
}
