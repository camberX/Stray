#version 330
#extension GL_ARB_separate_shader_objects : require

// Puts the vein layer (see VeinHaze) over the world, with one line around each patch of colour.
uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

const vec2 AROUND[8] = vec2[8](
    vec2(1.0, 0.0), vec2(-1.0, 0.0), vec2(0.0, 1.0), vec2(0.0, -1.0),
    vec2(0.7071, 0.7071), vec2(-0.7071, 0.7071), vec2(0.7071, -0.7071), vec2(-0.7071, -0.7071)
);

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    vec4 here = texelFetch(InSampler, pixel, 0);
    if (here.a > 0.0) {
        fragColor = here;
        return;
    }
    ivec2 last = textureSize(InSampler, 0) - 1;
    // One pixel, two at 4K.
    float width = max(1.0, round(float(last.y + 1) / 1080.0));
    for (int i = 0; i < 8; i++) {
        vec4 near = texelFetch(InSampler, clamp(pixel + ivec2(round(AROUND[i] * width)), ivec2(0), last), 0);
        if (near.a > 0.0) {
            // Pixels that only touch at a corner are fainter: slanted lines stay thin and smooth.
            fragColor = vec4(mix(near.rgb / max(0.35, max(near.r, max(near.g, near.b))), vec3(1.0), 0.25), i < 4 ? 0.9 : 0.35);
            return;
        }
    }
    discard;
}
