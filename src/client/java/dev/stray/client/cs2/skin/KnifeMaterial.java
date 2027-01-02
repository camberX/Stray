package dev.stray.client.cs2.skin;

import dev.stray.client.cs2.s2.Kv3;
import dev.stray.client.cs2.s2.Resource;

import java.util.HashMap;
import java.util.Map;

/** The knife's own material plus its composite inputs (masks, AO, position and surface maps). */
public final class KnifeMaterial {
	public final Map<String, String> base = new HashMap<>();
	public final Map<String, String> inputs = new HashMap<>();
	public float uvScale = 1f;
	public float weaponLength = 10f;

	public KnifeMaterial(Assets assets, String material) {
		Resource r = assets.resource(material);
		if (r == null) {
			return;
		}
		Map<String, Object> d = r.kv3("DATA");
		textures(d, base);
		String inputsPath = null;
		for (Map<String, Object> m : Kv3.maps(d, "m_stringAttributes")) {
			if ("composite_inputs".equals(m.get("m_name"))) {
				inputsPath = String.valueOf(m.get("m_value"));
			}
		}
		Resource ir = inputsPath == null ? null : assets.resource(inputsPath);
		if (ir == null) {
			return;
		}
		Map<String, Object> id = ir.kv3("DATA");
		textures(id, inputs);
		for (Map<String, Object> m : Kv3.maps(id, "m_floatParams")) {
			float v = ((Number) m.get("m_flValue")).floatValue();
			if ("g_flUvScale1".equals(m.get("m_name"))) {
				uvScale = v;
			} else if ("g_flWeaponLength1".equals(m.get("m_name"))) {
				weaponLength = v;
			}
		}
	}

	/** Reads a material's textures: parameter name to file. */
	static void textures(Map<String, Object> d, Map<String, String> out) {
		for (Map<String, Object> m : Kv3.maps(d, "m_textureParams")) {
			out.put((String) m.get("m_name"), String.valueOf(m.get("m_pValue")));
		}
	}
}
