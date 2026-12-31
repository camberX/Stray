package dev.stray.client.dungeon;

import dev.stray.client.config.StrayConfig;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Smart start: on entering a room, finds the quickest warps from where you are to the route's first secret, for whatever route is saved then. */
final class WayIn {
	private static final int BUDGET_MS = 1500;
	private static final double MOVED = 3;
	private static final Map<String, WayIn> ROOMS = new HashMap<>();
	private static String shownKey;
	private static List<BlockPos> shownLead = List.of();
	private static int shownJoin;

	private final List<BlockPos> saved;
	private List<BlockPos> lead = List.of();
	private int join;
	private boolean landed;
	private Vec3 from;
	private RoomCopy copy = new RoomCopy();
	private CompletableFuture<Shortcut.Way> search;

	private WayIn(List<BlockPos> saved) {
		this.saved = saved;
	}

	static void clear() {
		ROOMS.clear();
		forgetAhead();
		shownKey = null;
		shownLead = List.of();
		shownJoin = 0;
	}

	/** The route to use in this room now: extra landings first, then the saved points from where they join it. */
	static Set<BlockPos> route(Set<BlockPos> points, DungeonRooms.Room room) {
		if (room == null || points == null || points.isEmpty()) return points;
		List<BlockPos> now = new ArrayList<>();
		now.addAll(points);
		String key = room.name();
		WayIn w = null;
		if (RouteTools.smart() && !StrayConfig.get().etherwarpAimEdit && !RouteTools.recording()) {
			if (!key.equals(shownKey) && !WaitPoints.started(key)) { // only passed through so far, points stepped on do not count
				ROOMS.remove(key);
				EtherwarpAim.next = 0;
			}
			w = ROOMS.get(key);
			if (w == null || !w.saved.equals(now)) {
				boolean changed = w != null;
				boolean ready = !changed && EtherwarpAim.next == 0 && aheadFound && room.equals(aheadRoom) && ahead.saved.equals(now);
				w = ready ? ahead : new WayIn(now);
				forgetAhead();
				w.landed = changed || EtherwarpAim.next > 0; // part way through already
				ROOMS.put(key, w);
			}
			w.update(room);
		}
		show(key, w == null ? List.of() : w.lead, w == null ? 0 : w.join);
		if (shownLead.isEmpty() && shownJoin == 0) return points;
		Set<BlockPos> all = new LinkedHashSet<>(shownLead);
		all.addAll(now.subList(shownJoin, now.size()));
		return all;
	}

	/** Keeps the next point the same one when points are added or taken away in front of it. */
	private static void show(String key, List<BlockPos> lead, int join) {
		if (key.equals(shownKey) && (!lead.equals(shownLead) || join != shownJoin)) {
			int next = savedIndex(EtherwarpAim.next);
			EtherwarpAim.next = next <= join ? 0 : next - join + lead.size();
			WaitPoints.renumbered();
		}
		shownKey = key;
		shownLead = lead;
		shownJoin = join;
	}

	/** Which saved point a shown one is; -1 before the first, -2 when it is an extra landing or the start of the route was skipped. */
	static int savedIndex(int shown) {
		if (WayOut.active()) return -2;
		if (shown < 0) return shownLead.isEmpty() && shownJoin == 0 ? -1 : -2;
		return shown < shownLead.size() ? -2 : shown - shownLead.size() + shownJoin;
	}

	private void update(DungeonRooms.Room room) {
		if (landed) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		if (RouteTools.standing(EtherwarpAim.live) >= 0) {
			landed = true;
			search = null;
			copy = null;
			return;
		}
		if (search != null) {
			if (!search.isDone()) return;
			Shortcut.Way way = null;
			try {
				way = search.join();
			} catch (RuntimeException e) {
				System.err.println("[Stray] smart start gave up: " + e);
			}
			search = null;
			take(room, way);
		}
		Vec3 at = mc.player.position();
		if (!copy.fill(mc.level, at)) return;
		if (from != null) {
			double x = at.x - from.x, y = at.y - from.y, z = at.z - from.z;
			if (x * x + y * y + z * z < MOVED * MOVED || !EtherwarpAim.live.isEmpty() && RouteTools.inView(EtherwarpAim.live.get(0))) return;
		}
		if (!copy.inside(at)) return; // still in the doorway
		from = at;
		search = begin(room, saved, at, copy.map());
	}

	private static CompletableFuture<Shortcut.Way> begin(DungeonRooms.Room room, List<BlockPos> saved, Vec3 at, Shortcut map) {
		int last = 0;
		while (last < saved.size() - 1 && !WaitPoints.needed(last, saved, room.name()) && !RouteTools.hasBreaks(room.name(), saved.get(last))) last++;
		List<int[]> points = new ArrayList<>();
		for (BlockPos p : saved) points.add(cell(room.toWorld(p)));
		List<double[]> keepOff = new ArrayList<>();
		for (int[] s : WaitPoints.all().getOrDefault(room.name(), List.of())) {
			int[] p = cell(room.toWorld(new BlockPos(s[0], s[1], s[2])));
			keepOff.add(new double[] {p[0], p[1], p[2], s[3] == 1 ? 10.5 : s[3] == 2 ? 4 : 5.5});
		}
		int stop = last;
		return CompletableFuture.supplyAsync(() -> map.find(at.x, at.y, at.z, points, stop, keepOff, BUDGET_MS));
	}

	private void take(DungeonRooms.Room room, Shortcut.Way way) {
		List<BlockPos> found = new ArrayList<>();
		if (way != null) for (int[] a : way.landings()) found.add(room.toRoom(new BlockPos(a[0], a[1], a[2])));
		lead = found;
		join = way == null ? 0 : way.join();
	}

	// ---- the next room, while still on the way to it

	private static WayIn ahead;
	private static DungeonRooms.Room aheadRoom;
	private static boolean aheadFound;

	static void forgetAhead() {
		ahead = null;
		aheadRoom = null;
		aheadFound = false;
	}

	/** The first warp there, in the world, for someone landing at this spot inside it. Null until it is known. Call every tick. */
	static BlockPos ahead(DungeonRooms.Room room, Vec3 land) {
		Minecraft mc = Minecraft.getInstance();
		if (aheadRoom == null || !aheadRoom.equals(room)) {
			forgetAhead();
			aheadRoom = room;
			ahead = new WayIn(new ArrayList<>(EtherwarpAim.SAVED.getOrDefault(room.name(), Set.of())));
		}
		if (ahead.saved.isEmpty() || mc.level == null) return null;
		if (!aheadFound) {
			if (ahead.search == null) {
				if (!ahead.copy.fill(mc.level, land) || !ahead.copy.inside(land)) return null;
				ahead.from = land;
				ahead.search = begin(room, ahead.saved, land, ahead.copy.map());
			}
			if (!ahead.search.isDone()) return null;
			aheadFound = true;
			try {
				Shortcut.Way way = ahead.search.join();
				if (way == null) ahead.saved.clear(); // nothing in view from there: left to the search on entering
				else ahead.take(room, way);
			} catch (RuntimeException e) {
				System.err.println("[Stray] no look ahead: " + e);
				ahead.saved.clear();
			}
			ahead.search = null;
			if (ahead.saved.isEmpty()) return null;
		}
		return room.toWorld(ahead.lead.isEmpty() ? ahead.saved.get(ahead.join) : ahead.lead.get(0));
	}

	private static int[] cell(BlockPos p) {
		return new int[] {p.getX(), p.getY(), p.getZ()};
	}
}
