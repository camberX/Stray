package dev.stray.client.cs2.skin;

import dev.stray.client.cs2.s2.Kv3;
import dev.stray.client.cs2.s2.Resource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One finish: the paint material's parameters plus the seed ranges from its composite material. */
public final class PaintKit {
	public final int style;
	private final Map<String, Float> floats = new HashMap<>();
	private final Map<String, Integer> ints = new HashMap<>();
	private final Map<String, float[]> vectors = new HashMap<>();
	public final Map<String, String> textures = new HashMap<>();
	/** Seed-rolled variables: name -> {minX, maxX, minY, maxY}; missing means the paint's fixed value. */
	private final Map<String, float[]> ranges = new HashMap<>();

	private PaintKit(Map<String, Object> vmat, Map<String, Object> vcompmat) {
		for (Map<String, Object> m : Kv3.maps(vmat, "m_intParams")) {
			ints.put((String) m.get("m_name"), ((Number) m.get("m_nValue")).intValue());
		}
		for (Map<String, Object> m : Kv3.maps(vmat, "m_floatParams")) {
			floats.put((String) m.get("m_name"), ((Number) m.get("m_flValue")).floatValue());
		}
		for (Map<String, Object> m : Kv3.maps(vmat, "m_vectorParams")) {
			float[] v = Kv3.floats(m.get("m_value"));
			vectors.put((String) m.get("m_name"), v == null ? new float[4] : v);
		}
		KnifeMaterial.textures(vmat, textures);
		style = ints.getOrDefault("F_PAINT_STYLE", 0);
		collectRanges(vcompmat);
	}

	private void collectRanges(Object node) {
		if (node instanceof Map<?, ?> map) {
			if (map.get("m_vecLooseVariables") instanceof List<?> list) {
				for (Object v : list) {
					Map<?, ?> var = (Map<?, ?>) v;
					if (Boolean.TRUE.equals(var.get("m_bHasFloatBounds"))) {
						ranges.put((String) var.get("m_strName"), new float[]{
							f(var.get("m_flValueFloatX_Min")), f(var.get("m_flValueFloatX_Max")),
							f(var.get("m_flValueFloatY_Min")), f(var.get("m_flValueFloatY_Max"))
						});
					}
				}
			}
			for (Object v : map.values()) {
				collectRanges(v);
			}
		} else if (node instanceof List<?> list) {
			for (Object v : list) {
				collectRanges(v);
			}
		}
	}

	private static float f(Object o) {
		return o instanceof Number n ? n.floatValue() : 0f;
	}

	public int in(String key) {
		return ints.getOrDefault(key, 0);
	}

	public float fl(String key, float def) {
		return floats.getOrDefault(key, def);
	}

	public float[] vec(String key) {
		return vectors.getOrDefault(key, new float[4]);
	}

	public static PaintKit load(Assets assets, String name) {
		Resource vmat = assets.resource("materials/models/weapons/customization/paints/vmats/" + name + ".vmat");
		if (vmat == null) {
			return null;
		}
		Resource comp = assets.resource("weapons/paints/legacy/" + name + ".vcompmat");
		return new PaintKit(vmat.kv3("DATA"), comp == null ? null : comp.kv3("DATA"));
	}

	/** Seed-rolled values in CS2's order (same as CS:GO): pattern offset XY, pattern rotation, then wear and grunge transforms. */
	public record Roll(Placement pattern, Placement wear, Placement grunge) {
	}

	/** How a texture is laid on the knife; {@code scale} is rolled first and the rotation last. */
	public record Placement(float scale, float offsetX, float offsetY, float rotation) {
	}

	public Roll roll(int seed) {
		ValveRandom r = new ValveRandom(seed);
		float[] off = vec("g_vPatternTexCoordOffset");
		float[] po = ranges.get("g_vPatternTexCoordOffset");
		// Arguments are evaluated in order, so this is also the order of the draws.
		return new Roll(
			new Placement(1f, draw(r, po, 0, off[0]), draw(r, po, 2, off[1]),
				draw(r, ranges.get("g_flPatternTexCoordRotation"), 0, fl("g_flPatternTexCoordRotation", 0f))),
			placement(r),
			placement(r)
		);
	}

	private static Placement placement(ValveRandom r) {
		return new Placement(r.nextFloat(1.6f, 1.8f), r.nextFloat(0f, 1f), r.nextFloat(0f, 1f), r.nextFloat(0f, 360f));
	}

	/** Always consumes one draw so later values line up with the game, rolled or not. */
	private static float draw(ValveRandom r, float[] range, int index, float fixed) {
		if (range == null) {
			r.nextFloat(fixed, fixed);
			return fixed;
		}
		return r.nextFloat(range[index], range[index + 1]);
	}
}
