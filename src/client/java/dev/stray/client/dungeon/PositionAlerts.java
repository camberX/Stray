package dev.stray.client.dungeon;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.DungeonParty.DungeonClass;
import dev.stray.client.dungeon.DungeonParty.Member;
import dev.stray.client.hud.StrayTitle;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.ui.TextKeys;
import dev.stray.client.util.Chat;
import dev.stray.client.visual.SpaceRoof;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Positions: named boxes (from one corner to the other) placed in the Positions menu. When a dungeon
 * teammate walks into one, shows a title and/or a chat line: "Mage is at Early enter 2" (or their
 * name instead of the class). When you walk into one that has a party message, sends it once.
 */
public final class PositionAlerts {
	public static final class Area {
		public String name = "";
		public String from = "";
		public String to = "";
		/** Tells you when a teammate gets here. */
		public boolean alert = true;
		/** Sent to party chat when you get here; empty for nothing. */
		public String message = "";
		/** 1 to 7 (Master Mode too), or 0 for every floor. */
		public int floor;

		public String label() {
			return !name.isBlank() ? name : message.isBlank() ? "(no name)" : message;
		}

		public boolean on(int where) {
			return floor == 0 || floor == where;
		}
	}

	/** Party messages at least this far apart, and the same one again only after the longer wait. */
	private static final long MESSAGE_GAP_MS = 1000L;
	private static final long MESSAGE_REPEAT_MS = 5000L;
	/** Areas you are in right now, and when each last sent its message. */
	private static final Set<Area> MINE = Collections.newSetFromMap(new IdentityHashMap<>());
	private static final Map<Area, Long> SENT = new WeakHashMap<>();
	private static long lastMessage;
	/** The floor the menu acts as if you were on, outside runs; 0 for none. */
	private static int forced;

	public static int forced() {
		return forced;
	}

	public static void force(int floor) {
		forced = Math.clamp(floor, 0, 7);
		MINE.clear();
	}

	public static boolean inRun() {
		return SkyblockLocation.inDungeon;
	}

	/** The floor you are on (in a run always the real one), or 0. */
	public static int floor() {
		return inRun() ? SkyblockLocation.dungeonFloor : forced;
	}

	public static boolean valid(Area area) {
		return parse(area.from) != null && parse(area.to) != null;
	}

	/** "F7 · P3 S2 · 108 120 94" for the menu. */
	public static String where(Area area) {
		double[] at = parse(area.from);
		if (at == null) {
			return "not placed";
		}
		String place = area.floor == 0 ? "Any floor" : "F" + area.floor;
		if (area.floor == 7) {
			String part = SpaceRoof.f7Part((int) at[0], (int) at[1], (int) at[2]);
			place += " · " + switch (part) {
				case "p3s1", "p3s2", "p3s3", "p3s4" -> "P3 S" + part.charAt(3);
				case "p3core" -> "P3 core";
				default -> part.toUpperCase(Locale.ROOT);
			};
		}
		return place;
	}

	/** A new area {@code radius} blocks around your feet, or null without a world. */
	public static Area around(int radius) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return null;
		}
		BlockPos at = client.player.blockPosition();
		Area area = new Area();
		area.from = PositionPlacer.text(at.getX() - radius, at.getY(), at.getZ() - radius);
		area.to = PositionPlacer.text(at.getX() + radius, at.getY() + 2, at.getZ() + radius);
		area.floor = floor();
		return area;
	}

	private static final Set<String> INSIDE = new HashSet<>();

	private PositionAlerts() {
	}

	public static final String[] STYLES = {"Outline", "Filled", "Outline + fill"};

	public static void init() {
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
	}

	public static List<String> areaNames() {
		List<String> out = new ArrayList<>();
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
		if (client.player == null) {
			return;
		}
		PositionPlacer.draw();
		// Trying out a floor or placing shows them all, with names, whatever the settings say.
		boolean editing = PositionPlacer.active() || !inRun() && forced > 0;
		if (!editing && (!config.positionAlerts || !config.positionAreasShow || !inRun())) {
			return;
		}
		int floor = floor();
		List<Area> areas = config.positionAreas;
		int argb = config.positionAreaColor;
		int rgb = argb & 0xFFFFFF;
		int alpha = argb >>> 24;
		for (int i = 0; i < areas.size(); i++) {
			Area area = areas.get(i);
			AABB box = floor > 0 && !area.on(floor) ? null : box(area);
			if (box == null) {
				continue;
			}
			boolean lit = config.positionAreasLight && (occupied(i) || MINE.contains(area));
			int line = ((lit ? 0xFF : Math.max(0x60, alpha)) << 24) | rgb;
			int fill = ((lit ? Math.min(0xA0, alpha * 2 + 0x30) : alpha / 2) << 24) | rgb;
			float width = lit ? 3f : 2f;
			GizmoStyle style = switch (Math.floorMod(config.positionAreasStyle, STYLES.length)) {
				case 0 -> GizmoStyle.stroke(line, width);
				case 1 -> GizmoStyle.fill(fill);
				default -> GizmoStyle.strokeAndFill(line, width, fill);
			};
			Gizmos.cuboid(box, style);
			if (editing) {
				Vec3 top = new Vec3(box.getCenter().x, box.maxY + 0.4, box.getCenter().z);
				Gizmos.billboardText(area.label(), top, TextGizmo.Style.whiteAndCentered().withScale(0.6f)).setAlwaysOnTop();
			}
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

	/** The area with both corner blocks in it, or null when its corners can't be read. */
	private static AABB box(Area area) {
		double[] a = parse(area.from);
		double[] b = parse(area.to);
		if (a == null || b == null) {
			return null;
		}
		return new AABB(
			Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.min(a[2], b[2]),
			Math.max(a[0], b[0]) + 1, Math.max(a[1], b[1]) + 1, Math.max(a[2], b[2]) + 1);
	}

	private static boolean inside(Area area, Vec3 at) {
		AABB box = box(area);
		return box != null && box.contains(at);
	}

	public static void tick(Minecraft client) {
		PositionPlacer.tick(client);
		StrayConfig config = StrayConfig.get();
		if (client.player == null || !config.positionAlerts && (inRun() || forced == 0) || floor() == 0 && !inRun()) {
			INSIDE.clear();
			MINE.clear();
			return;
		}
		own(client, config);
		if (!inRun()) {
			INSIDE.clear();
			return;
		}
		int floor = floor();
		List<Area> areas = config.positionAreas;
		Set<String> now = new HashSet<>();
		for (Member member : DungeonParty.others()) {
			if (member.entity == null || member.dead) {
				continue;
			}
			Vec3 at = member.entity.position();
			for (int i = 0; i < areas.size(); i++) {
				Area area = areas.get(i);
				if (!area.alert || !area.on(floor) || !inside(area, at)) {
					continue;
				}
				String key = member.name + "|" + i;
				now.add(key);
				if (!INSIDE.contains(key)) {
					alert(client, config, member, areas.get(i));
				}
			}
		}
		INSIDE.clear();
		INSIDE.addAll(now);
	}

	/** The areas you walk into: their party message in a run, a preview of all they do outside one. */
	private static void own(Minecraft client, StrayConfig config) {
		Member self = inRun() ? DungeonParty.self() : null;
		boolean dead = self != null && self.dead;
		Vec3 at = client.player.position();
		int floor = floor();
		MINE.retainAll(config.positionAreas);
		for (Area area : config.positionAreas) {
			boolean in = !dead && area.on(floor) && inside(area, at);
			if (!in) {
				MINE.remove(area);
			} else if (MINE.add(area)) {
				if (inRun()) {
					send(client, area);
				} else {
					test(area);
				}
			}
		}
	}

	private static void send(Minecraft client, Area area) {
		String message = TextKeys.singleLine(area.message).trim();
		long now = System.currentTimeMillis();
		Long last = SENT.get(area);
		if (message.isEmpty() || !SkyblockLocation.onHypixel || now - lastMessage < MESSAGE_GAP_MS || last != null && now - last < MESSAGE_REPEAT_MS) {
			return;
		}
		lastMessage = now;
		SENT.put(area, now);
		client.player.connection.sendCommand("pc " + message);
	}

	private static void alert(Minecraft client, StrayConfig config, Member member, Area area) {
		boolean byName = config.positionAlertsName || member.clazz == null || member.clazz == DungeonClass.EMPTY;
		String who = byName ? member.name : member.clazz.label;
		int rgb = member.clazz == null ? 0xFFFFFF : member.clazz.color & 0xFFFFFF;
		String place = area.name.isBlank() ? "a position" : area.name;
		Component line = Component.literal(who).withColor(rgb).append(Component.literal(" is at ").withColor(0xFFFFFF))
			.append(Component.literal(place).withColor(0xFFFF55));
		if (config.positionAlertsTitle) {
			StrayTitle.show(line, Component.empty(), 38 * 50);
		}
		if (config.positionAlertsChat && client.player != null) {
			client.player.sendSystemMessage(Chat.line(line));
		}
	}

	/** Shows what an area does without sending anything: the alert (you as Mage) and the party message. */
	public static void test(Area area) {
		Minecraft client = Minecraft.getInstance();
		if (area.alert) {
			String name = client.getUser() == null ? "Player" : client.getUser().getName();
			alert(client, StrayConfig.get(), DungeonParty.testMember(name, DungeonClass.MAGE, null), area);
		}
		if (!area.message.isBlank() && client.player != null) {
			client.player.sendSystemMessage(Chat.line("§7Would send to the party: §f" + area.message));
		}
	}
}
