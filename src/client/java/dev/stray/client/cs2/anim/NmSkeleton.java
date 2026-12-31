package dev.stray.client.cs2.anim;

import dev.stray.client.cs2.s2.Kv3;
import dev.stray.client.cs2.s2.Resource;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A .vnmskel: bone names, parents and the parent-space reference pose. */
public final class NmSkeleton {
	public final String[] names;
	public final int[] parents;
	/** Per bone: x y z, qx qy qz qw, scale (parent space). */
	public final float[][] reference;
	private final Map<String, Integer> index = new HashMap<>();

	@SuppressWarnings("unchecked")
	public NmSkeleton(Resource res) {
		Map<String, Object> d = res.kv3("DATA");
		List<Object> ids = (List<Object>) d.get("m_boneIDs");
		names = new String[ids.size()];
		for (int i = 0; i < names.length; i++) {
			names[i] = String.valueOf(ids.get(i));
			index.put(names[i].toLowerCase(), i);
		}
		parents = toInts(d.get("m_parentIndices"), names.length);
		reference = new float[names.length][];
		List<Object> ref = (List<Object>) d.get("m_parentSpaceReferencePose");
		for (int i = 0; i < names.length; i++) {
			reference[i] = transform(ref == null || i >= ref.size() ? null : ref.get(i));
		}
	}

	public int bone(String name) {
		return index.getOrDefault(name.toLowerCase(), -1);
	}

	/** Valve stores a transform as position xyz, uniform scale, quaternion xyzw (7 floats when scale is omitted). */
	static float[] transform(Object o) {
		float[] v = floats(o);
		if (v == null || v.length < 7) {
			return new float[]{0, 0, 0, 0, 0, 0, 1, 1};
		}
		int r = v.length == 7 ? 3 : 4;
		return new float[]{v[0], v[1], v[2], v[r], v[r + 1], v[r + 2], v[r + 3], r == 3 ? 1f : v[3]};
	}

	/** A typed number array, null for anything else (lists too). */
	static float[] floats(Object o) {
		return o instanceof List<?> ? null : Kv3.floats(o);
	}

	static int[] toInts(Object o, int n) {
		int[] a = Kv3.ints(o);
		return a == null ? new int[n] : Arrays.copyOf(a, n);
	}
}
