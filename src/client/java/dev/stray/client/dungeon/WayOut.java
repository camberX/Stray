package dev.stray.client.dungeon;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.map.*;
import dev.stray.client.dungeon.map.Scanner;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** After a room's last secret: warps to the door for the next room worth going to, or back to the nearest one you came through with secrets left. */
final class WayOut {
	private static final int BUDGET_MS = 1500, AGAIN = 20, SETTLE = 40;
	private static final double MOVED = 3;
	private static final String UNKNOWN = "Unknown";
	private static final Set<String> VISITED = new LinkedHashSet<>(), DONE = new HashSet<>(), DISMISSED = new HashSet<>();
	private static String room;
	private static boolean returning; // from a last secret until a room never seen before
	private static int inRoom, sinceSearch;
	private static RoomCopy copy;
	private static CompletableFuture<Shortcut.Exit> search;
	private static Vec3 from;
	private static BlockPos through; // the landing past the door
	private static boolean looked; // the next room's first warp is on the end
	private static DungeonRooms.Room there; // the same room, once it is loaded far enough
	private static String next, plan; // the room behind that door; what to tell about it
	private static List<BlockPos> warps = List.of(), mine = List.of(); // in the world

	private WayOut() {}

	static void clear() {
		VISITED.clear();
		DONE.clear();
		DISMISSED.clear();
		room = null;
		returning = false;
		forget();
	}

	private static void forget() {
		copy = null;
		search = null;
		from = null;
		warps = List.of();
		mine = List.of();
		looked = false;
		next = null;
		there = null;
		plan = null;
	}

	/** Where this is going, for the screen, or null. */
	static String plan() {
		return active() ? plan : null;
	}

	static boolean active() {
		return !warps.isEmpty();
	}

	/** What to mine before the first warp, until something was landed on. */
	static List<BlockPos> mine() {
		return WaitPoints.at() < 0 ? mine : List.of();
	}

	static void dismiss() {
		DISMISSED.add(room);
		forget();
		WaitPoints.renumbered();
	}

	/** The room's secret count. The bar can still show the last room's for a moment after a door. */
	static void counted(String key, int found, int total, boolean last) {
		if (last) {
			DONE.add(key);
			returning = true;
		} else if (found < total) {
			DONE.remove(key);
		} else if (inRoom > SETTLE && total == secrets(key)) {
			DONE.add(key);
		}
	}

	private static int secrets(String key) {
		UniqueRoom r = Scanner.UNIQUE_ROOMS.get(key);
		return r == null || r.data == null ? -1 : r.data.secrets();
	}

	private static boolean done(String key) {
		UniqueRoom r = Scanner.UNIQUE_ROOMS.get(key);
		return DONE.contains(key) || secrets(key) == 0 || r != null && r.mainRoom != null && r.mainRoom.state() == RoomState.GREEN;
	}

	/** The warps out as this room's route, or null when there is no reason to leave or no way found yet. */
	static Set<BlockPos> route(DungeonRooms.Room now) {
		if (now == null) return null;
		String key = now.name();
		if (!key.equals(room)) {
			room = key;
			inRoom = 0;
			forget();
			if (VISITED.add(key) && !(RouteTools.planner() && secrets(key) == 0)) returning = false; // a new room without secrets is only on the way
		}
		inRoom++;
		if (!RouteTools.wayOut() || !returning || StrayConfig.get().etherwarpAimEdit || RouteTools.recording() || DISMISSED.contains(key) || !done(key)) {
			if (active()) forget();
			return null;
		}
		update();
		if (!active()) return null;
		lookAhead(now);
		Set<BlockPos> all = new LinkedHashSet<>();
		for (BlockPos p : warps) all.add(now.toRoom(p));
		return all;
	}

	private static void update() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		sinceSearch++;
		if (search != null) {
			if (!search.isDone()) return;
			Shortcut.Exit exit = null;
			try {
				exit = search.join();
			} catch (RuntimeException e) {
				System.err.println("[Stray] no way out: " + e);
			}
			search = null;
			if (exit != null) {
				warps = world(exit.landings());
				if (through != null) warps.add(through);
				mine = world(exit.mine());
				looked = false;
				EtherwarpAim.next = 0;
				WaitPoints.renumbered();
			}
			return;
		}
		Vec3 at = mc.player.position();
		if (from != null) { // off the way: a fall, or nothing found from there
			double x = at.x - from.x, y = at.y - from.y, z = at.z - from.z;
			if (sinceSearch < AGAIN || x * x + y * y + z * z < MOVED * MOVED) return;
			if (active() && (EtherwarpAim.next >= warps.size() - (looked ? 1 : 0) || RouteTools.standing(warps) >= 0 || RouteTools.inView(warps.get(EtherwarpAim.next)))) return;
		}
		if (copy == null) copy = new RoomCopy();
		if (!copy.fill(mc.level, at) || !copy.inside(at)) return;
		plan = null;
		next = null;
		DoorTile door = RouteTools.planner() ? planned() : null;
		if (door == null) door = door();
		if (door != null) next = room.equals(side(door, -1)) ? side(door, 1) : side(door, -1);
		int[] target = door == null ? null : beside(door);
		Shortcut map = copy.map();
		copy = null; // mined blocks grow back: a later search needs a new one
		from = at;
		sinceSearch = 0;
		if (target == null) return;
		through = through(door, target, mc.level);
		search = CompletableFuture.supplyAsync(() -> map.out(at.x, at.y, at.z, target, BUDGET_MS));
	}

	/** Puts the first warp of the room behind an open door after the landing in it, so it is in view on the way there. */
	private static void lookAhead(DungeonRooms.Room now) {
		Minecraft mc = Minecraft.getInstance();
		if (looked || through == null || next == null || !RouteTools.preAim() || !RouteTools.smart() || done(next) || RouteTools.waitsForClear(next)) return;
		if (there == null || !there.name().equals(next)) {
			if (inRoom % 5 != 0) return;
			DungeonRooms.Room r = DungeonRooms.at(mc.level, through.getX(), through.getZ());
			if (r == null || !r.rotated() || !r.name().equals(next) && !UNKNOWN.equals(next)) return; // not loaded far enough yet
			there = r;
			next = r.name();
		}
		BlockPos first = WayIn.ahead(there, new Vec3(through.getX() + 0.5, through.getY() + 1, through.getZ() + 0.5));
		if (first == null) return;
		warps = new ArrayList<>(warps);
		warps.add(first);
		looked = true;
	}

	/** The door towards the best next room, from what Stray's own map shows. */
	private static DoorTile planned() {
		Map<String, Set<String>> links = new HashMap<>();
		Map<String, DoorTile> mine = new HashMap<>();
		for (DoorTile d : Scanner.DOOR_TILES) {
			String a = node(d, -1), b = node(d, 1);
			if (a == null || b == null || a.equals(b) || !shown(a) || !shown(b) || !d.opened && (d.type == DoorType.WITHER || d.type == DoorType.BLOOD)) continue;
			links.computeIfAbsent(a, k -> new LinkedHashSet<>()).add(b);
			links.computeIfAbsent(b, k -> new LinkedHashSet<>()).add(a);
			if (a.equals(room)) mine.putIfAbsent(b, d);
			if (b.equals(room)) mine.putIfAbsent(a, d);
		}
		Map<String, NextRoom.Stop> stops = new HashMap<>();
		for (String r : links.keySet()) {
			if (r.equals(room) || done(r)) continue;
			stops.put(r, known(r) ? new NextRoom.Stop(Math.max(0, secrets(r)), Roulette.seconds(r)) : new NextRoom.Stop(3, 12)); // about what a room has
		}
		List<String> order = NextRoom.order(room, links, stops);
		if (order.isEmpty()) return null;
		plan = "Next: " + name(order.get(0)) + (order.size() > 1 ? ", then " + name(order.get(1)) : "");
		return mine.get(NextRoom.first(room, order.get(0), links));
	}

	/** Like side, but Stray calls every room it does not know yet "Unknown": those stay apart here. */
	private static String node(DoorTile d, int way) {
		String r = side(d, way);
		return UNKNOWN.equals(r) ? "?" + d.x + "," + d.z : r;
	}

	private static boolean shown(String r) {
		UniqueRoom u = Scanner.UNIQUE_ROOMS.get(r);
		return r.equals(room) || r.startsWith("?") || DungeonMap.cheater() || u != null && u.mainRoom != null && u.mainRoom.state() != RoomState.UNDISCOVERED;
	}

	/** Whether the map says which room it is, not only that there is one. */
	private static boolean known(String r) {
		UniqueRoom u = Scanner.UNIQUE_ROOMS.get(r);
		return VISITED.contains(r) || !r.startsWith("?") && DungeonMap.cheater() || u != null && u.mainRoom != null && u.mainRoom.state() != RoomState.UNOPENED;
	}

	private static String name(String r) {
		return known(r) ? r + " (" + secrets(r) + ")" : "a new room";
	}

	private static List<BlockPos> world(List<int[]> cells) {
		List<BlockPos> all = new ArrayList<>();
		for (int[] c : cells) all.add(new BlockPos(c[0], c[1], c[2]));
		return all;
	}

	/** The names on both sides of a door; doors sit half way between two room centres, 32 apart. */
	private static String side(DoorTile d, int way) {
		boolean alongX = Math.floorMod(d.x + 185, 32) != 0;
		UniqueRoom r = Scanner.roomAt(d.x + (alongX ? way * 16 : 0), d.z + (alongX ? 0 : way * 16));
		return r == null ? null : r.name;
	}

	/** The door to go through: nearest room been in with secrets left, the latest found first when there are two. */
	private static DoorTile door() {
		List<String> order = new ArrayList<>(VISITED);
		Collections.reverse(order);
		Map<String, DoorTile> first = new HashMap<>();
		List<String> layer = List.of(room);
		first.put(room, null);
		while (!layer.isEmpty()) {
			Set<String> found = new HashSet<>();
			for (String here : layer) {
				for (DoorTile d : Scanner.DOOR_TILES) {
					String a = side(d, -1), b = side(d, 1), there = here.equals(a) ? b : here.equals(b) ? a : null;
					if (there == null || !VISITED.contains(there) || first.containsKey(there)) continue;
					first.put(there, here.equals(room) ? d : first.get(here));
					found.add(there);
				}
			}
			layer = new ArrayList<>();
			for (String r : order) if (found.contains(r)) layer.add(r);
			for (String r : layer) if (!done(r)) return first.get(r);
		}
		return null;
	}

	/** The floor of the next room straight through an open door, or null when the way there is blocked or not loaded. */
	private static BlockPos through(DoorTile d, int[] near, ClientLevel level) {
		int dx = Integer.signum(d.x - near[0]), dz = Integer.signum(d.z - near[2]);
		for (int off = 1; ; off++) {
			BlockPos floor = new BlockPos(near[0] + dx * off, near[1], near[2] + dz * off);
			for (int up = 1; up <= 2; up++) if (!level.getBlockState(new BlockPos(floor.getX(), near[1] + up, floor.getZ())).isAir()) return null;
			int past = (floor.getX() - d.x) * dx + (floor.getZ() - d.z) * dz;
			if (past > 8) return null;
			if (past >= 5 && level.getBlockState(floor).isCollisionShapeFullBlock(level, floor)) return floor;
		}
	}

	/** Somewhere to land just inside this room at that door. */
	private static int[] beside(DoorTile d) {
		boolean alongX = Math.floorMod(d.x + 185, 32) != 0;
		int way = room.equals(side(d, -1)) ? -1 : 1;
		for (int off : new int[] {3, 4, 5, 2}) {
			int x = d.x + (alongX ? way * off : 0), z = d.z + (alongX ? 0 : way * off);
			for (int y = 74; y > 60; y--) if (copy.at(x, y, z) != Shortcut.AIR && copy.at(x, y + 1, z) == Shortcut.AIR && copy.at(x, y + 2, z) == Shortcut.AIR) return new int[] {x, y, z};
		}
		return null;
	}
}
