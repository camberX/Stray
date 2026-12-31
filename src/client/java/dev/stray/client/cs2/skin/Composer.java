package dev.stray.client.cs2.skin;

/**
 * Builds a finished knife texture the way CS2's composite materials do: the knife's
 * composite inputs, a paint kit and a seed/wear go in; albedo and a roughness/metal/AO
 * map come out, both in the knife's UV space.
 *
 * Paint styles (F_PAINT_STYLE): 0 solid, 1 hydrographic, 2 spray, 3 anodized,
 * 4 anodized multicolored, 5 anodized airbrushed, 6 custom, 7 patina, 8 gunsmith.
 */
public final class Composer {
	public static final class Result {
		public final int size;
		/** ARGB. */
		public final int[] albedo;
		/** RGBA bytes: r = roughness, g = metalness, b = ambient occlusion, a = paint coverage. */
		public final byte[] material;

		Result(int size) {
			this.size = size;
			albedo = new int[size * size];
			material = new byte[size * size * 4];
		}
	}

	private Composer() {
	}

	public static Result compose(Assets assets, KnifeMaterial knife, PaintKit kit, int seed, float wear, int size) {
		Result out = new Result(size);
		int texSize = Math.max(256, size);
		Tex color = assets.texture(knife.base.get("g_tColor"), texSize);
		Tex metal = assets.texture(knife.base.get("g_tMetalness"), texSize);
		Tex masks = assets.texture(knife.inputs.get("g_tMasks"), texSize);
		Tex ao = assets.texture(knife.inputs.get("g_tAmbientOcclusion"), texSize);
		Tex pos = assets.texture(knife.inputs.get("g_tPosition"), texSize);

		Tex pattern = null;
		Tex patternRough = null;
		Tex wearTex = null;
		Tex grunge = null;
		PaintKit.Roll roll = null;
		int style = -1;
		float patternScale = 1f;
		// Spray projections run along the weapon: positions in the map are 0..1 of its bounds.
		float projectScale = 1f;
		float paintRough = 0.5f;
		float brightness = 1f;
		float[] c0 = null;
		float[] c1 = null;
		float[] c2 = null;
		float[] c3 = null;
		if (kit != null) {
			pattern = assets.texture(kit.textures.get("g_tPattern"), 2048);
			patternRough = assets.texture(kit.textures.get("g_tPatternRoughness"), 1024);
			wearTex = assets.texture(kit.textures.getOrDefault("g_tWear", "materials/models/weapons/customization/shared/paint_wear.vtex"), 1024);
			grunge = assets.texture(kit.textures.get("g_tGrunge"), 1024);
			roll = kit.roll(seed);
			wear = clamp(wear);
			style = kit.style;
			patternScale = kit.fl("g_flPatternTexCoordScale", 1f);
			if (kit.in("g_bIgnoreWeaponSizeScale") == 0) {
				patternScale *= knife.uvScale;
			}
			if (kit.in("g_bIgnoreWeaponSizeScale") != 1) {
				projectScale = knife.weaponLength / Math.max(1f, kit.fl("g_flWeaponLength1", 32f));
			}
			paintRough = kit.fl("g_flPaintRoughness", 0.5f);
			brightness = kit.fl("g_flColorBrightness", 1f);
			c0 = kit.vec("g_vColor0");
			c1 = kit.vec("g_vColor1");
			c2 = kit.vec("g_vColor2");
			c3 = kit.vec("g_vColor3");
		}
		boolean projected = style == 2 || style == 5;
		boolean anodized = style == 3 || style == 4 || style == 5;
		int patternVariant = projected ? 0 : variant;

		float[] s = new float[4];
		float[] c = new float[4];
		float[] m = new float[4];
		float[] mt = new float[4];
		float[] p = new float[4];
		float[] pr = new float[4];
		float[] wv = new float[4];
		float[] gv = new float[4];
		float[] ps = new float[4];
		float[] col = new float[3];

		for (int y = 0; y < size; y++) {
			float v = (y + 0.5f) / size;
			for (int x = 0; x < size; x++) {
				float u = (x + 0.5f) / size;
				sample(color, u, v, c, 0.5f);
				sample(metal, u, v, mt, 0f);
				sample(masks, u, v, m, 0f);
				sample(ao, u, v, s, 1f);
				float rough = mt[0];
				float metalness = mt[1];
				float coverage = 0f;

				if (kit != null) {
					// Pattern coordinates: rotate about the centre, scale, then offset (all rolled from the seed).
					float pu = u;
					float pv = v;
					if (projected && pos != null) {
						// Position map = model position / weapon length + 0.5: z runs along the knife, y across it.
						sample(pos, u, v, ps, 0f);
						pu = ps[2] * projectScale;
						pv = ps[1] * projectScale;
					}
					float[] t = transform(pu, pv, roll.pattern(), patternScale, patternVariant);
					if (pattern != null) {
						boolean clampU = kit.in("g_nPatternTextureHorizontalSampling") != 0;
						boolean clampV = kit.in("g_nPatternTextureVerticalSampling") != 0;
						pattern.sample(clampU ? clamp(t[0]) : t[0], clampV ? clamp(t[1]) : t[1], true, p);
					} else {
						p[0] = p[1] = p[2] = 0f;
						p[3] = 1f;
					}

					// Wear: the wear map is scratched off first where the knife's wear mask (base alpha) is bright.
					float[] wt = transform(u, v, roll.wear(), roll.wear().scale(), variant);
					if (wearTex != null) {
						wearTex.sample(wt[0], wt[1], true, wv);
					} else {
						wv[0] = 1f;
					}
					float durability = 1f - c[3];
					float threshold = wear * (0.55f + 1.1f * (1f - durability));
					float paint = smooth(threshold - 0.03f, threshold + 0.03f, wv[0]);
					float[] gt = transform(u, v, roll.grunge(), roll.grunge().scale(), variant);
					if (grunge != null) {
						grunge.sample(gt[0], gt[1], true, gv);
					} else {
						gv[0] = gv[1] = gv[2] = 1f;
					}

					// where the finish applies
					float region = anodized || style == 7 ? m[0] : style < 0 || style > 8 ? 0f : 1f;
					switch (style) {
						case 0 -> colors(col, c0, c1, c2, c3, m);
						case 1, 2 -> {
							colors(col, c0, c1, c2, c3, p);
							mix(col, c2, m[1]);
							mix(col, c3, m[2]);
						}
						case 3 -> System.arraycopy(c0, 0, col, 0, 3);
						case 4, 5 -> colors(col, c0, c1, c2, c3, p);
						// The pattern is a colour image; for a patina (7) over the bare metal.
						case 6, 7, 8 -> System.arraycopy(p, 0, col, 0, 3);
						default -> {
						}
					}
					if (kit.in("g_nColorAdjustmentMode") == 1) {
						// Adjustment mode 1 pushes saturation and contrast: a power curve.
						for (int k = 0; k < 3; k++) {
							col[k] = (float) Math.pow(clamp(col[k]), brightness);
						}
					} else {
						scale(col, brightness);
					}
					if (anodized) {
						// Anodized paint is a tinted clear coat over polished metal: keep the metal's detail.
						scale(col, 0.65f + 0.7f * luminance(c));
					}
					// Grunge darkens the paint a little more as it wears.
					scale(col, 1f - wear * 0.5f * (1f - luminance(gv)));

					coverage = clamp(region * paint);
					for (int k = 0; k < 3; k++) {
						c[k] = c[k] + (clamp(col[k]) - c[k]) * coverage;
					}
					float paintMetal = anodized || style == 7 || style == 8 && p[3] > 0.5f ? 1f : 0f;
					float pRough = paintRough;
					if (patternRough != null) {
						patternRough.sample(t[0], t[1], true, pr);
						pRough = pr[0];
					}
					rough = rough + (pRough - rough) * coverage;
					metalness = metalness + (paintMetal - metalness) * coverage;
				}

				int i = y * size + x;
				out.albedo[i] = 0xFF000000 | (to8(c[0]) << 16) | (to8(c[1]) << 8) | to8(c[2]);
				out.material[i * 4] = (byte) to8(rough);
				out.material[i * 4 + 1] = (byte) to8(metalness);
				out.material[i * 4 + 2] = (byte) to8(s[0]);
				out.material[i * 4 + 3] = (byte) to8(coverage);
			}
		}
		return out;
	}

	private static void sample(Tex t, float u, float v, float[] out, float def) {
		if (t == null) {
			out[0] = out[1] = out[2] = def;
			out[3] = 1f;
			return;
		}
		t.sample(u, v, false, out);
	}

	/**
	 * Pattern transform convention for UV-mapped styles: rotate about the origin, scale, then add
	 * the offset (bits 4 and 8). Calibrated on Case Hardened Karambits: with it the known backside
	 * blue gems (417, 150, 406, ...) rank in the top 2% of all 1001 seeds for blue, and 387 shows
	 * a blue playside. Spray projections keep their own calibration (variant 0).
	 */
	private static final int variant = Integer.getInteger("stray.cs2.variant", 12);

	/** Rotate by -degrees, scale, then subtract the offset (variant 0 matches the game's spray projection). */
	private static float[] transform(float u, float v, PaintKit.Placement at, float scale, int variant) {
		float ox = (variant & 4) != 0 ? -at.offsetX() : at.offsetX();
		float oy = (variant & 4) != 0 ? -at.offsetY() : at.offsetY();
		float a = (float) Math.toRadians((variant & 8) != 0 ? at.rotation() : -at.rotation());
		float cs = (float) Math.cos(a);
		float sn = (float) Math.sin(a);
		if ((variant & 16) != 0) {
			// Offset first, then rotate about the origin and scale.
			float qu = u - ox;
			float qv = v - oy;
			return new float[]{(qu * cs - qv * sn) * scale, (qu * sn + qv * cs) * scale};
		}
		float c = (variant & 1) != 0 ? 0.5f : 0f;
		float du = u - c;
		float dv = v - c;
		float ru = du * cs - dv * sn;
		float rv = du * sn + dv * cs;
		if ((variant & 2) != 0) {
			return new float[]{(ru + c) * scale - ox, (rv + c) * scale - oy};
		}
		return new float[]{ru * scale + c - ox, rv * scale + c - oy};
	}

	private static void colors(float[] col, float[] c0, float[] c1, float[] c2, float[] c3, float[] p) {
		System.arraycopy(c0, 0, col, 0, 3);
		mix(col, c1, p[0]);
		mix(col, c2, p[1]);
		mix(col, c3, p[2]);
	}

	private static void mix(float[] col, float[] c, float t) {
		t = clamp(t);
		for (int k = 0; k < 3; k++) {
			col[k] += (c[k] - col[k]) * t;
		}
	}

	private static void scale(float[] col, float by) {
		for (int k = 0; k < 3; k++) {
			col[k] *= by;
		}
	}

	private static float luminance(float[] c) {
		return 0.2126f * c[0] + 0.7152f * c[1] + 0.0722f * c[2];
	}

	private static float smooth(float a, float b, float x) {
		float t = clamp((x - a) / (b - a));
		return t * t * (3 - 2 * t);
	}

	private static float clamp(float v) {
		return v < 0 ? 0 : v > 1 ? 1 : v;
	}

	private static int to8(float v) {
		return Math.round(clamp(v) * 255f);
	}
}
