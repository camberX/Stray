package dev.stray.client.mining;

// Corpse detection ported from SkyHanni (https://github.com/hannibal2/SkyHanni), LGPL-2.1:
// a Glacite Mineshaft corpse is an armor stand wearing its type's helmet, and looting one
// prints "<TYPE> CORPSE LOOT!".

import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.ItemIds;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.render.BoxWaypoints;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Corpse ESP: boxes and labels on Glacite Mineshaft corpses, by type, greyed out once looted. */
public final class CorpseEsp {
	public enum Type {
		LAPIS("Lapis", 0x5555FF, "LAPIS_ARMOR_HELMET", null),
		TUNGSTEN("Tungsten", 0xAAAAAA, "MINERAL_HELMET", "TUNGSTEN_KEY"),
		UMBER("Umber", 0xFFAA00, "ARMOR_OF_YOG_HELMET", "UMBER_KEY"),
		VANGUARD("Vanguard", 0xFFFFFF, "VANGUARD_HELMET", "SKELETON_KEY");

		final String label;
		final int rgb;
		final String helmet;
		/** The key it takes, or null when it opens without one. */
		final String key;

		Type(String label, int rgb, String helmet, String key) {
			this.label = label;
			this.rgb = rgb;
			this.helmet = helmet;
			this.key = key;
		}

		static Type ofHelmet(String id) {
			for (Type type : values()) {
				if (type.helmet.equals(id)) {
					return type;
				}
			}
			return null;
		}

		static Type ofName(String name) {
			for (Type type : values()) {
				if (type.name().equalsIgnoreCase(name)) {
					return type;
				}
			}
			return null;
		}
	}

	private static final class Corpse {
		final Type type;
		Vec3 pos;
		boolean looted;

		Corpse(Type type, Vec3 pos) {
			this.type = type;
			this.pos = pos;
		}
	}

	/** "LAPIS CORPSE LOOT!" (colour codes already stripped). */
	private static final Pattern LOOTED = Pattern.compile("^\\s*(\\w+) CORPSE LOOT!\\s*$");
	private static final int LOOT_RANGE = 6;

	/** Corpses seen in this mineshaft, by armor stand; kept while their stand is out of entity range. */
	private static final Map<UUID, Corpse> CORPSES = new LinkedHashMap<>();

	private CorpseEsp() {
	}

	public static void init() {
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
	}

	private static boolean on() {
		return StrayConfig.get().corpseEsp && SkyblockLocation.inMineshaft();
	}

	public static void tick(Minecraft client) {
		if (client.level == null || client.player == null || !on()) {
			CORPSES.clear();
			return;
		}
		for (Entity entity : client.level.entitiesForRendering()) {
			if (!(entity instanceof ArmorStand stand)) {
				continue;
			}
			Type type = Type.ofHelmet(ItemIds.skyblockId(stand.getItemBySlot(EquipmentSlot.HEAD)));
			if (type == null) {
				continue;
			}
			Corpse corpse = CORPSES.get(stand.getUUID());
			if (corpse == null) {
				CORPSES.put(stand.getUUID(), new Corpse(type, stand.position()));
			} else {
				corpse.pos = stand.position();
			}
		}
	}

	/** Chat (plain): looting a corpse marks the nearest one of that type as looted. */
	public static void onChat(String plain) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || CORPSES.isEmpty()) {
			return;
		}
		Matcher m = LOOTED.matcher(plain);
		if (!m.matches()) {
			return;
		}
		Type type = Type.ofName(m.group(1));
		Corpse nearest = null;
		double best = LOOT_RANGE * LOOT_RANGE;
		for (Corpse corpse : CORPSES.values()) {
			double d = corpse.pos.distanceToSqr(client.player.position());
			if (!corpse.looted && (type == null || corpse.type == type) && d <= best) {
				best = d;
				nearest = corpse;
			}
		}
		if (nearest != null) {
			nearest.looted = true;
		}
	}

	private static void draw() {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || CORPSES.isEmpty() || !on()) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		boolean onTop = config.corpseEspThroughWalls && !dev.stray.Edition.LEGIT;
		Vec3 eye = client.player.getEyePosition(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		for (Corpse corpse : CORPSES.values()) {
			if (corpse.looted && config.corpseEspHideLooted) {
				continue;
			}
			int rgb = corpse.looted ? 0x555555 : corpse.type.rgb;
			BoxWaypoints.styled(corpse.pos.x, corpse.pos.y, corpse.pos.z, rgb, onTop);
			Vec3 at = corpse.pos.add(0, StrayConfig.get().waypointHeight + 0.6, 0);
			double dist = eye.distanceTo(at);
			String text = corpse.type.label + " Corpse" + (corpse.looted ? " (looted)" : "")
				+ String.format(Locale.ROOT, " %.0fm", dist);
			float scale = TextGizmo.Style.DEFAULT_SCALE * (float) Math.max(1.0, dist / 10.0);
			GizmoProperties label = Gizmos.billboardText(text, at, TextGizmo.Style.forColorAndCentered(0xFF000000 | rgb).withScale(scale));
			if (onTop) {
				label.setAlwaysOnTop();
			}
		}
	}
}
