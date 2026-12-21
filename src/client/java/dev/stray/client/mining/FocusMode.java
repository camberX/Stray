package dev.stray.client.mining;

import dev.stray.client.render.StrayUniforms;

/**
 * Terrain shader setup shared with Monochrome: adds the Stray uniform block and Monochrome's
 * function to the vanilla and Sodium terrain shaders. The focus branch in the shader stays
 * off (Route miner, which used it, is gone).
 */
public final class FocusMode {
	private static final String FOCUS_FN = """
		vec4 strayFocus(vec4 tex, vec4 marker, vec4 light) {
		    float luma = dot(tex.rgb, vec3(0.299, 0.587, 0.114));
		    float r = marker.r;
		    float g = marker.g;
		    float b = marker.b;
		    float peak = max(r, max(g, b));
		    float low = min(r, min(g, b));
		    bool neutral = peak - low < max(peak * 0.12, 0.015);
		    bool pink = r > g * 2.5 && b > g * 2.5 && peak > 0.04;
		    bool cyan = g > r * 2.5 && b > r * 2.5 && peak > 0.04;
		    vec3 rgb;
		    if (pink) {
		        rgb = vec3(1.0, 0.22, 0.78) * (0.65 + 0.55 * luma);
		    } else if (cyan) {
		        rgb = vec3(luma);
		    } else if (neutral && peak > 0.04) {
		        rgb = tex.rgb;
		    } else {
		        rgb = vec3(0.10 + luma * 0.12);
		    }
		    vec3 lit = pink ? max(light.rgb, vec3(0.85)) : light.rgb;
		    return vec4(rgb * lit, tex.a);
		}
		""";

	private FocusMode() {
	}

	public static void bind() {
		StrayUniforms.focus(0f);
	}

	public static String patchVanilla(String source) {
		if (source == null || source.contains("strayTint")) {
			return source;
		}
		if (source.contains("ChunkPosition") && source.contains("vertexColor = Color * sample_lightmap(Sampler2, UV2);")) {
			return source
				//? if >=26.3 {
				.replace("out vec4 vertexColor;", "out vec4 vertexColor;\nlayout(location = 12) flat out vec4 strayTint;\nlayout(location = 13) out vec4 strayLight;")
				//?} else {
				/*.replace("out vec4 vertexColor;", "out vec4 vertexColor;\nflat out vec4 strayTint;\nout vec4 strayLight;")*///?}
				.replace(
					"vertexColor = Color * sample_lightmap(Sampler2, UV2);",
					"strayLight = sample_lightmap(Sampler2, UV2);\n    strayTint = Color;\n    vertexColor = Color * strayLight;"
				);
		}
		if (!source.contains("vec4 color = (UseRgss == 1 ? sampleRGSS(Sampler0, texCoord0, 1.0f / TextureSize) : sampleNearest(Sampler0, texCoord0, 1.0f / TextureSize)) * vertexColor;")) {
			return source;
		}
		String withIns = source.replace(
			"in vec4 vertexColor;",
			//? if >=26.3 {
			"in vec4 vertexColor;\nlayout(location = 12) flat in vec4 strayTint;\nlayout(location = 13) in vec4 strayLight;"
			//?} else {
			/*"in vec4 vertexColor;\nflat in vec4 strayTint;\nin vec4 strayLight;"*///?}
		);
		String withFn = StrayUniforms.insertBlock(withIns).replace("void main() {", FOCUS_FN + dev.stray.client.visual.Monochrome.FN + "void main() {");
		return withFn.replace(
			"vec4 color = (UseRgss == 1 ? sampleRGSS(Sampler0, texCoord0, 1.0f / TextureSize) : sampleNearest(Sampler0, texCoord0, 1.0f / TextureSize)) * vertexColor;",
			"vec4 strayTex = (UseRgss == 1 ? sampleRGSS(Sampler0, texCoord0, 1.0f / TextureSize) : sampleNearest(Sampler0, texCoord0, 1.0f / TextureSize));\n    vec4 color = u_StrayMisc.x > 0.5 ? strayFocus(strayTex, strayTint, strayLight) : strayTex * vertexColor;\n    if (u_StrayMono.a > 0.5 && u_StrayMisc.x < 0.5) {\n        color = strayMono(strayTex, strayTint, strayLight, color);\n    }"
		);
	}

	/**
	 * The fragment patch reads {@code strayTint} and {@code strayLight}, so the
	 * vertex shader always declares and sets them (to neutral white) when it is
	 * Sodium's terrain shader; the real values are used when Sodium's lightmap
	 * line is found. A mismatch fails to link the pipeline and crashes the game.
	 */
	public static String patchSodiumVertex(String source) {
		if (source == null || source.contains("strayTint") || !source.contains("_vert_color")
			|| !source.contains("out vec4 v_Color;") || !source.contains("void main() {")) {
			return source;
		}
		return source
			//? if >=26.3 {
			.replace("out vec4 v_Color;", "out vec4 v_Color;\nlayout(location = 12) flat out vec4 strayTint;\nlayout(location = 13) out vec4 strayLight;")
			//?} else {
			/*.replace("out vec4 v_Color;", "out vec4 v_Color;\nflat out vec4 strayTint;\nout vec4 strayLight;")*///?}
			.replace("void main() {", "void main() {\n    strayTint = vec4(1.0);\n    strayLight = vec4(1.0);")
			.replace(
				"v_Color = _vert_color * texture(u_LightTex, _vert_tex_light_coord);",
				"strayLight = texture(u_LightTex, _vert_tex_light_coord);\n    strayTint = _vert_color;\n    v_Color = _vert_color * strayLight;"
			);
	}

	public static String patchSodiumFragment(String source) {
		if (source == null || source.contains("strayTint") || !source.contains("color *= v_Color;")) {
			return source;
		}
		String withIns = source.contains("in vec4 v_Color; // The interpolated vertex color")
			? source.replace(
				"in vec4 v_Color; // The interpolated vertex color",
				//? if >=26.3 {
				"in vec4 v_Color; // The interpolated vertex color\nlayout(location = 12) flat in vec4 strayTint;\nlayout(location = 13) in vec4 strayLight;"
				//?} else {
				/*"in vec4 v_Color; // The interpolated vertex color\nflat in vec4 strayTint;\nin vec4 strayLight;"*///?}
			)
			//? if >=26.3 {
			: source.replace("in vec4 v_Color;", "in vec4 v_Color;\nlayout(location = 12) flat in vec4 strayTint;\nlayout(location = 13) in vec4 strayLight;");
			//?} else {
			/*: source.replace("in vec4 v_Color;", "in vec4 v_Color;\nflat in vec4 strayTint;\nin vec4 strayLight;");*///?}
		String withFn = StrayUniforms.insertBlock(withIns).replace("void main() {", FOCUS_FN + dev.stray.client.visual.Monochrome.FN + "void main() {");
		return withFn.replace(
			"color *= v_Color;",
			"vec4 strayTex = color;\n    if (u_StrayMisc.x > 0.5) {\n        color = strayFocus(strayTex, strayTint, strayLight);\n    } else {\n        color *= v_Color;\n    }\n    if (u_StrayMono.a > 0.5 && u_StrayMisc.x < 0.5) {\n        color = strayMono(strayTex, strayTint, strayLight, color);\n    }"
		);
	}
}
