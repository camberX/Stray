#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:globals.glsl>

layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec3 viewDir;
layout(location = 2) in vec2 texCoord0;

layout(location = 0) out vec4 fragColor;

#ifdef CACHED_NEBULA
uniform sampler2D Sampler0;
#endif

// Space Roof: a procedural night sky by view direction. Vertex colour: rgb = tint, a = edge fade.

float hash13(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

vec3 hash33(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

#ifdef NOISE_TEX
// Value noise from NoiseCache's texture: one filtered lookup gives this layer (red) and the next
// (green), instead of hashing the 8 corners.
uniform sampler2D Sampler1;

float valueNoise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec2 uv = i.xy + vec2(37.0, 17.0) * i.z + f.xy;
    vec2 rg = textureLod(Sampler1, (uv + 0.5) / 256.0, 0.0).rg;
    return mix(rg.x, rg.y, f.z);
}
#else
float valueNoise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash13(i);
    float b = hash13(i + vec3(1.0, 0.0, 0.0));
    float c = hash13(i + vec3(0.0, 1.0, 0.0));
    float d = hash13(i + vec3(1.0, 1.0, 0.0));
    float e = hash13(i + vec3(0.0, 0.0, 1.0));
    float g = hash13(i + vec3(1.0, 0.0, 1.0));
    float h = hash13(i + vec3(0.0, 1.0, 1.0));
    float k = hash13(i + vec3(1.0, 1.0, 1.0));
    return mix(mix(mix(a, b, f.x), mix(c, d, f.x), f.y), mix(mix(e, g, f.x), mix(h, k, f.x), f.y), f.z);
}
#endif

// Fractal noise with a given number of octaves (at most 5): fewer where it doesn't show.
float fbm(vec3 p, int octaves) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 5; i++) {
        if (i >= octaves) {
            break;
        }
        v += a * valueNoise(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        a *= 0.5;
    }
    return v;
}

// One star layer: at most one star per cell, drawn as a soft dot that twinkles.
float starLayer(vec3 d, float scale, float size, float density, float t) {
    vec3 p = d * scale;
    vec3 c = floor(p);
    vec3 h = hash33(c);
    if (h.x > density) {
        return 0.0;
    }
    vec3 at = c + 0.25 + 0.5 * hash33(c + 17.0);
    float dist = length(p - at);
    // Outside the dot: nothing (and no twinkle to work out).
    if (dist >= size) {
        return 0.0;
    }
    float twinkle = 0.65 + 0.35 * sin(t * (0.8 + 2.5 * h.y) + h.z * 6.2831);
    return (1.0 - smoothstep(0.0, size, dist)) * twinkle * (0.5 + 0.5 * h.z);
}

// A rare shooting star: a short bright streak along a random path.
float shootingStar(vec3 d, float t) {
    const float PERIOD = 7.0;
    float slot = floor(t / PERIOD);
    float phase = fract(t / PERIOD) * PERIOD;
    vec3 h = hash33(vec3(slot, 3.1, 7.7));
    if (h.x > 0.7 || phase > 0.9) {
        return 0.0;
    }
    float k = phase / 0.9;
    vec3 a = normalize(vec3(h.y - 0.5, 0.75 + 0.25 * h.z, h.x - 0.35));
    vec3 b = normalize(a + vec3(0.6 * (h.z - 0.5), -0.25, 0.6 * (h.y - 0.5)));
    vec3 head = normalize(mix(a, b, k));
    vec3 tail = normalize(mix(a, b, max(k - 0.18, 0.0)));
    vec3 ab = head - tail;
    float u = clamp(dot(d - tail, ab) / max(dot(ab, ab), 1e-6), 0.0, 1.0);
    float dist = length(d - (tail + ab * u));
    float fade = smoothstep(0.0, 0.15, k) * (1.0 - smoothstep(0.7, 1.0, k));
    return (1.0 - smoothstep(0.0, 0.0035, dist)) * u * u * fade;
}

#ifdef CACHED_NEBULA
// A direction to its pixel in NebulaCache's octahedral texture (world y up): no trigonometry.
vec2 octUv(vec3 d) {
    vec3 o = vec3(d.x, d.z, d.y) / (abs(d.x) + abs(d.y) + abs(d.z));
    vec2 p = o.xy;
    if (o.z < 0.0) {
        vec2 s = vec2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
        p = (1.0 - abs(p.yx)) * s;
    }
    return p * 0.5 + 0.5;
}
#endif

vec3 spaceColor(vec3 dir, vec3 tint, float t) {
    vec3 d = normalize(dir);
#ifdef CACHED_NEBULA
    // The clouds and the milky band, worked out once (NebulaCache), by direction.
    vec3 cached = texture(Sampler0, octUv(d)).rgb;
    float band = cached.b;
    float mainCloud = cached.r * 2.0;
    float secondCloud = cached.g * 0.8;
#else
    // A faint milky band across the sky.
    float band = exp(-pow(dot(d, normalize(vec3(0.35, 0.15, 1.0))) * 3.2, 2.0));
    vec3 q = d * 2.1 + vec3(0.0, 0.0, t * 0.003);
    float warp = fbm(q * 1.6 + 4.0, 3);
    float n = fbm(q + warp * 0.9, 4);
    float m = fbm(q * 2.7 + 11.0 - warp * 0.5, 3);
    float mainCloud = pow(n, 2.6) * (0.9 + 1.1 * band);
    float secondCloud = pow(m, 4.0) * 0.8;
#endif
    vec3 second = vec3(tint.b, tint.r * 0.6 + tint.b * 0.4, tint.g);
    vec3 color = vec3(0.004, 0.005, 0.014) + tint * 0.05;
    color += tint * mainCloud;
    color += second * secondCloud;
    float stars = starLayer(d, 42.0, 0.11, 0.06, t) * 1.4
        + starLayer(d, 95.0, 0.13, 0.10 + 0.10 * band, t + 3.0)
        + starLayer(d, 190.0, 0.15, 0.12 + 0.18 * band, t + 7.0) * 0.6;
    color += mix(vec3(1.0), tint * 0.5 + 0.5, 0.25) * stars;
#ifdef SHOOTING_STARS
    color += vec3(1.0, 0.97, 0.92) * shootingStar(d, t) * 1.6;
#endif
    return color;
}

// ---------------------------------------------------------------- styles (Style dropdown)

#ifdef STYLE_AURORA
// Aurora: a dark night sky with slow flowing curtains of light in the sky's colour and a second
// hue: thin bright bands with fine rays running up through them, a few stars.
vec3 auroraColor(vec3 dir, vec3 tint, float t) {
    vec3 d = normalize(dir);
    vec3 second = normalize(vec3(tint.g * 0.5 + 0.2, tint.b * 0.4 + 0.75, tint.r * 0.3 + 0.55));
    vec3 color = vec3(0.004, 0.008, 0.02) + tint * 0.02;
    float up = clamp(d.y, 0.0, 1.0);
    vec2 p = d.xz / (up + 0.3);
    vec3 light = vec3(0.0);
    float total = 0.0;
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        // A curtain: a wavy line across the sky, drifting.
        float warp = valueNoise(vec3(p * 0.45 + fi * 4.7, t * 0.02)) * 2.2;
        float line = p.y * 0.4 + sin(p.x * 0.55 + t * 0.05 + fi * 1.9) * 0.9 + warp + fi * 1.35;
        float dist = abs(fract(line * 0.28) - 0.5);
        float band = exp(-dist * dist * 260.0) + exp(-dist * dist * 40.0) * 0.25;
        // Fine rays along the curtain.
        float rays = 0.35 + 0.65 * pow(valueNoise(vec3(p.x * 9.0 + line * 3.0, t * 0.6, fi * 11.0)), 1.5);
        float k = band * rays * (1.0 - 0.15 * fi);
        light += mix(second, tint * 1.4, fi / 3.0) * k;
        total += k;
    }
    color += light * 0.85 * smoothstep(0.02, 0.3, up);
    color += (tint + second) * 0.5 * total * 0.08;
    float stars = starLayer(d, 70.0, 0.11, 0.07, t) + starLayer(d, 150.0, 0.14, 0.1, t + 4.0) * 0.6;
    color += vec3(1.0) * stars * (1.0 - clamp(total, 0.0, 1.0) * 0.8);
#ifdef SHOOTING_STARS
    color += vec3(1.0, 0.97, 0.92) * shootingStar(d, t) * 1.6;
#endif
    return color;
}
#endif

#ifdef STYLE_SEA
// Under the sea: looking up through deep water, caustic light nets moving across, soft light
// shafts and a few rising bubbles, teal leaning to the sky's colour.
vec3 seaColor(vec3 dir, vec3 tint, float t) {
    vec3 d = normalize(dir);
    float up = clamp(d.y, 0.0, 1.0);
    vec3 deep = mix(vec3(0.0, 0.045, 0.07), tint * 0.2, 0.3);
    vec3 shallow = mix(vec3(0.04, 0.27, 0.33), tint * 0.5 + vec3(0.0, 0.14, 0.16), 0.3);
    vec3 color = mix(deep, shallow, pow(up, 1.5));
    vec2 p = d.xz / (up + 0.18) * 1.8;
    // Organic caustics: the pattern bent by slow noise so it isn't a grid.
    vec2 w = vec2(valueNoise(vec3(p * 0.6, t * 0.08)), valueNoise(vec3(p * 0.6 + 5.2, t * 0.08))) * 2.4;
    float c = 0.0;
    for (int i = 0; i < 2; i++) {
        float fi = float(i);
        vec2 q = (p + w) * (1.6 + fi * 0.9) + vec2(t * 0.2 * (fi + 1.0), -t * 0.15 * (fi + 1.0));
        c += pow(1.0 - abs(sin(q.x + sin(q.y * 1.3 + t * 0.35)) * sin(q.y + sin(q.x * 1.1 - t * 0.27))), 9.0);
    }
    color += (vec3(0.55, 0.95, 1.0) * 0.55 + tint * 0.2) * c * 0.22 * smoothstep(0.05, 0.6, up);
    float shafts = pow(valueNoise(vec3(d.x * 6.0 + t * 0.04, d.z * 6.0, t * 0.02)), 3.0);
    color += vec3(0.6, 0.95, 1.0) * shafts * 0.1 * (1.0 - up * 0.5);
    // Bubbles: small rings drifting up.
    vec3 b = d * 22.0 + vec3(0.0, -t * 0.6, 0.0);
    vec3 cell = floor(b);
    vec3 h = hash33(cell);
    if (h.x < 0.03) {
        float r = length(b - (cell + 0.3 + 0.4 * hash33(cell + 5.0)));
        float size = 0.12 + 0.14 * h.y;
        float ring = 1.0 - smoothstep(0.015, 0.045, abs(r - size));
        float fill = (1.0 - smoothstep(0.0, size, r)) * 0.15;
        color += vec3(0.75, 0.95, 1.0) * (ring * 0.45 + fill);
    }
    return color;
}
#endif

#ifdef STYLE_STORM
// Storm: heavy dark clouds rolling slowly, now and then lit up by a lightning flash.
vec3 stormColor(vec3 dir, vec3 tint, float t) {
    vec3 d = normalize(dir);
    float up = clamp(d.y, 0.0, 1.0);
    vec2 p = d.xz / (up + 0.25) * 2.0;
    vec2 drift = vec2(t * 0.03, t * 0.012);
    float n = fbm(vec3(p * 1.1 + drift, t * 0.012), 4);
    float m = fbm(vec3(p * 2.6 - drift * 1.6, 4.0 + t * 0.02), 3);
    float shape = n * 0.8 + m * 0.35;
    float cloud = smoothstep(0.22, 0.62, shape);
    float edge = smoothstep(0.45, 0.7, shape);
    vec3 dark = vec3(0.05, 0.055, 0.07) + tint * 0.03;
    vec3 lit = vec3(0.23, 0.24, 0.28) + tint * 0.1;
    vec3 color = mix(dark, lit, cloud * cloud) + vec3(0.08, 0.085, 0.1) * edge;
    // Lightning: a slot every few seconds, about every other one flashes (twice, quickly).
    float slot = floor(t / 5.5);
    float phase = t - slot * 5.5;
    vec3 h = hash33(vec3(slot, 9.1, 2.7));
    float flash = 0.0;
    if (h.x < 0.55) {
        float at = h.y * 4.0;
        float s = phase - at;
        if (s > 0.0) {
            flash = exp(-s * 9.0) + 0.6 * exp(-max(s - 0.18, 0.0) * 12.0) * step(0.18, s);
        }
    }
    vec2 where = vec2(h.z - 0.5, h.y - 0.5) * 3.0;
    float near = exp(-dot(p - where, p - where) * 0.25);
    color += (vec3(0.75, 0.8, 1.0) * 0.7 + tint * 0.2) * flash * (0.25 + cloud) * (0.35 + near);
    return color;
}
#endif


#ifdef STYLE_NORTHERN
// Northern lights: big hanging curtains, green with a bright lower rim, turning pink and purple
// higher up, fine vertical rays rippling through them, a soft green glow low down and stars
// behind. Real aurora colours, only lightly tinted by the sky's colour.
vec3 northernColor(vec3 dir, vec3 tint, float t) {
    vec3 d = normalize(dir);
    float up = clamp(d.y, 0.0, 1.0);
    vec2 p = d.xz / (up + 0.25);
    vec3 green = mix(vec3(0.12, 1.0, 0.42), tint, 0.15);
    vec3 pink = mix(vec3(0.85, 0.22, 0.72), tint, 0.15);
    vec3 color = vec3(0.003, 0.008, 0.02);
    vec3 light = vec3(0.0);
    float total = 0.0;
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        vec2 q = p * (0.55 + fi * 0.12) + vec2(fi * 3.7, fi * 1.3);
        // The curtain's folds: a slow, wavy lower edge drifting across the sky.
        float fold = sin(q.x * 0.9 + t * 0.04 + fi * 2.1) * 0.8 + valueNoise(vec3(q.x * 0.6, fi * 7.0, t * 0.03)) * 1.6;
        // How far up the curtain: 0 on its lower edge, growing as it rises.
        float s = q.y - fold - (fi - 1.0) * 1.8;
        float edge = smoothstep(-0.06, 0.0, s);
        float body = edge * exp(-max(s, 0.0) * 1.6);
        // Rays: fine streaks running up the curtain, flickering.
        float x = q.x * 7.0 + fold * 2.0;
        float rays = 0.3 + 0.7 * pow(valueNoise(vec3(x, t * 0.5 + fi * 5.0, fi)), 2.0);
        rays *= 0.75 + 0.25 * sin(x * 3.1 + t * 1.3);
        float rim = exp(-s * s * 60.0) * edge;
        vec3 c = mix(green, pink, smoothstep(0.2, 1.4, s));
        float k = (body * rays + rim * 0.6) * (1.0 - fi * 0.2);
        light += c * k;
        total += k;
    }
    color += light * 0.9 * smoothstep(0.02, 0.25, up);
    color += green * 0.05 * (1.0 - up);
    float stars = starLayer(d, 70.0, 0.11, 0.07, t) + starLayer(d, 150.0, 0.14, 0.1, t + 4.0) * 0.6;
    color += vec3(1.0) * stars * (1.0 - clamp(total, 0.0, 1.0) * 0.8);
#ifdef SHOOTING_STARS
    color += vec3(1.0, 0.97, 0.92) * shootingStar(d, t) * 1.6;
#endif
    return color;
}
#endif

// The style's colour for this pixel; dir is the camera-relative position.
vec3 skyColor(vec3 dir, vec3 tint, float t) {
#if defined(STYLE_AURORA)
    return auroraColor(dir, tint, t);
#elif defined(STYLE_SEA)
    return seaColor(dir, tint, t);
#elif defined(STYLE_STORM)
    return stormColor(dir, tint, t);
#elif defined(STYLE_NORTHERN)
    return northernColor(dir, tint, t);
#else
    return spaceColor(dir, tint, t);
#endif
}

void main() {
    // UV0: x = how far inside the sky (0 at its edge, 1 from the edge fade on), y = opacity.
    float opacity = texCoord0.y;
#ifdef SKY_SHEET
    // The flat layer: always fully sky, and no discard anywhere in this shader, so the GPU can
    // skip its pixels hidden behind blocks before running it.
    float cover = 1.0;
#else
    float fade = clamp(texCoord0.x, 0.0, 1.0);
    if (fade <= 0.0) {
        discard;
    }
    // A soft gradient into the bricks, nudged a little by clouds fixed to the blocks (world
    // position, like vanilla terrain) so it isn't a perfectly straight band.
    float cover = 1.0;
    if (fade < 0.999) {
        vec3 world = viewDir + vec3(CameraBlockPos) - CameraOffset;
        float n = fbm(world * 0.32, 3) * 0.85 + valueNoise(world * 2.1) * 0.15;
        float soft = smoothstep(0.0, 1.0, fade);
        cover = clamp(soft + (n - 0.5) * 1.6 * soft * (1.0 - soft), 0.0, 1.0);
        cover = cover * cover * (3.0 - 2.0 * cover);
        if (cover <= 0.003) {
            discard;
        }
    }
#endif
    // GameTime is the day fraction: in seconds, for drift and twinkle.
    float t = GameTime * 1200.0;
    vec3 color = skyColor(viewDir, vertexColor.rgb, t);
    // A faint glow in the tint through the middle of the gradient.
    float rim = cover * (1.0 - cover) * 4.0;
    color += vertexColor.rgb * rim * 0.12;
    fragColor = vec4(color, cover * opacity * ColorModulator.a);
}
