package dev.stray.client.dungeon;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Position alerts: named boxes (from one corner to the other) set in the menu. When a dungeon
 * teammate walks into one, shows a title and/or a chat line: "Mage is at Early enter 2"
 * (or their name instead of the class).
 */
public final class PositionAlerts {
	public static final class Area {
		public String name = "";
		public String from = "";
		public String to = "";
	}

	private static final Set<String> INSIDE = new HashSet<>();

	private PositionAlerts() {
	}

	public static final String[] STYLES = {"Outline", "Filled", "Outline + fill"};

	public static void init() {
		net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
	}

	public static List<String> areaNames() {
		List<String> out = new java.util.ArrayList<>();
		for (Area area : StrayConfig.get().positionAreas) {
			if (!area.name.isBlank() && !out.contains(area.name.trim())) {
				out.add(area.name.trim());
			}
		}
		return out;
	}

	/** Whether this player is inside the area with that name (false if there's no such area). */
	public static boolean isIn(String areaName, Vec3 at) {
		for (Area area : StrayConfig.get().positionAreas) {
			if (area.name.trim().equalsIgnoreCase(areaName.trim()) && inside(area, at)) {
				return true;
			}
		}
		return false;
	}

	/** Whether a teammate is in area i right now. */
	private static boolean occupied(int index) {
		String tail = "|" + index;
		for (String key : INSIDE) {
			if (key.endsWith(tail)) {
				return true;
			}
		}
		return false;
	}

	/** The areas drawn in the world (never through walls), brighter while someone is inside. */
	private static void draw() {
		StrayConfig config = StrayConfig.get();
		Minecraft client = Minecraft.getInstance();
		if (!config.positionAlerts || !config.positionAreasShow || client.player == null || !SkyblockLocation.inDungeon) {
			return;
		}
		List<Area> areas = config.positionAreas;
		int argb = config.positionAreaColor;
		int rgb = argb & 0xFFFFFF;
		int alpha = argb >>> 24;
		for (int i = 0; i < areas.size(); i++) {
			Area area = areas.get(i);
			double[] a = parse(area.from);
			double[] b = parse(area.to);
			if (a == null || b == null) {
				continue;
			}
			net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(
				Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.min(a[2], b[2]),
				Math.max(a[0], b[0]) + 1, Math.max(a[1], b[1]) + 1, Math.max(a[2], b[2]) + 1);
			boolean lit = config.positionAreasLight && occupied(i);
			int line = ((lit ? 0xFF : Math.max(0x60, alpha)) << 24) | rgb;
			int fill = ((lit ? Math.min(0xA0, alpha * 2 + 0x30) : alpha / 2) << 24) | rgb;
			float width = lit ? 3f : 2f;
			net.minecraft.gizmos.GizmoStyle style = switch (Math.floorMod(config.positionAreasStyle, STYLES.length)) {
				case 0 -> net.minecraft.gizmos.GizmoStyle.stroke(line, width);
				case 1 -> net.minecraft.gizmos.GizmoStyle.fill(fill);
				default -> net.minecraft.gizmos.GizmoStyle.strokeAndFill(line, width, fill);
			};
			net.minecraft.gizmos.Gizmos.cuboid(box, style);
		}
	}

	/** "x y z" (commas or spaces) into three numbers, or null. */
	static double[] parse(String text) {
		if (text == null) {
			return null;
		}
		String[] parts = text.trim().replace(',', ' ').split("\\s+");
		if (parts.length != 3) {
			return null;
		}
		try {
			return new double[]{Double.parseDouble(parts[0]), Double.parseDouble(parts[1]), Double.parseDouble(parts[2])};
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static boolean inside(Area area, Vec3 at) {
		double[] a = parse(area.from);
		double[] b = parse(area.to);
		if (a == null || b == null) {
			return false;
		}
		// Block coordinates: both corner blocks count as inside.
		return at.x >= Math.min(a[0], b[0]) && at.x < Math.max(a[0], b[0]) + 1
			&& at.y >= Math.min(a[1], b[1]) && at.y < Math.max(a[1], b[1]) + 1
			&& at.z >= Math.min(a[2], b[2]) && at.z < Math.max(a[2], b[2]) + 1;
	}

	public static void tick(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		if (!config.positionAlerts || client.player == null || !SkyblockLocation.inDungeon) {
			INSIDE.clear();
			return;
		}
		List<Area> areas = config.positionAreas;
		Set<String> now = new HashSet<>();
		for (DungeonParty.Member member : DungeonParty.others()) {
			if (member.entity == null || member.dead) {
				continue;
			}
			Vec3 at = member.entity.position();
			for (int i = 0; i < areas.size(); i++) {
				Area area = areas.get(i);
				if (!inside(area, at)) {
					continue;
				}
				String key = member.name + "|" + i;
				now.add(key);
				if (!INSIDE.contains(key)) {
					alert(client, config, member, area);
				}
			}
		}
		INSIDE.clear();
		INSIDE.addAll(now);
	}

	private static void alert(Minecraft client, StrayConfig config, DungeonParty.Member member, Area area) {
		boolean byName = config.positionAlertsName || member.clazz == null || member.clazz == DungeonParty.DungeonClass.EMPTY;
		String who = byName ? member.name : member.clazz.label;
		int rgb = member.clazz == null ? 0xFFFFFF : member.clazz.color & 0xFFFFFF;
		String place = area.name.isBlank() ? "a position" : area.name;
		Component line = Component.literal(who).withColor(rgb).append(Component.literal(" is at ").withColor(0xFFFFFF))
			.append(Component.literal(place).withColor(0xFFFF55));
		if (config.positionAlertsTitle) {
			client.gui.hud.setTimes(0, 30, 8);
			client.gui.hud.setSubtitle(Component.empty());
			client.gui.hud.setTitle(line);
		}
		if (config.positionAlertsChat && client.player != null) {
			client.player.sendSystemMessage(Component.literal("§bStray §7» ").append(line));
		}
	}

	/** Test the alert for the menu button: you as Mage at the first named area. */
	public static void test() {
		Minecraft client = Minecraft.getInstance();
		StrayConfig config = StrayConfig.get();
		Area area = config.positionAreas.isEmpty() ? new Area() : config.positionAreas.get(0);
		String name = client.getUser() == null ? "Player" : client.getUser().getName();
		alert(client, config, DungeonParty.testMember(name, DungeonParty.DungeonClass.MAGE, null), area);
	}
}
