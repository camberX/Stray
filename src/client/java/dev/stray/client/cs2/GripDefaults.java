package dev.stray.client.cs2;

import java.util.Map;

/**
 * Default first-person knife positions in the hand, tuned in-game per knife:
 * edge/spine, sideways, along handle, pitch, yaw, roll, size. Knives not listed use no offset.
 */
public final class GripDefaults {
	private static final Map<String, float[]> HAND = Map.ofEntries(
		knife("weapon_knife_butterfly", 0.55f, 2.85f, 0f),
		knife("weapon_bayonet", 0f, 1.34f, 1.15f),
		knife("weapon_knife_survival_bowie", 0.68f, 2.30f, 0.22f),
		knife("weapon_knife_css", 0.63f, 1.04f, -0.19f),
		knife("weapon_knife_falchion", -0.93f, 1.62f, 1.81f),
		knife("weapon_knife_flip", 0.03f, 1.42f, 1.92f),
		knife("weapon_knife_gut", 0f, 1.20f, 1.81f),
		knife("weapon_knife_tactical", 0.27f, 1.26f, 1.56f),
		knife("weapon_knife_karambit", 0.33f, -0.39f, 0.41f, 0f, 0f, 0f, 1.13f),
		knife("weapon_knife_kukri", 0f, 1.92f, 0f),
		knife("weapon_knife_m9_bayonet", 1.07f, 1.64f, 1.40f),
		knife("weapon_knife_gypsy_jackknife", 0f, 1.70f, 1.51f),
		knife("weapon_knife_outdoor", 1.45f, 2.25f, 0.05f),
		knife("weapon_knife_cord", -0.33f, 1.53f, 1.26f),
		knife("weapon_knife_skeleton", 0f, 1.37f, 0.96f),
		knife("weapon_knife_stiletto", 0f, 1.42f, 0.93f),
		knife("weapon_knife_canis", -0.36f, 1.18f, 1.42f),
		knife("weapon_knife_widowmaker", 0f, -0.33f, 1.42f, -7f, 0f, 0f, 1.24f),
		knife("weapon_knife_ursus", 0f, 1.29f, 1.20f)
	);

	private GripDefaults() {
	}

	/** A knife's position, the values left out being those of {@link #none()}. */
	private static Map.Entry<String, float[]> knife(String id, float... position) {
		float[] all = none();
		System.arraycopy(position, 0, all, 0, position.length);
		return Map.entry(id, all);
	}

	private static float[] none() {
		return new float[] {0f, 0f, 0f, 0f, 0f, 0f, 1f};
	}

	/** The default in-hand position for a knife id, as a fresh array. */
	public static float[] hand(String knifeId) {
		float[] g = HAND.get(knifeId);
		return g == null ? none() : g.clone();
	}
}
