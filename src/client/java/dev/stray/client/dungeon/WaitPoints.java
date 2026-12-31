package dev.stray.client.dungeon;

import com.google.gson.*;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Holds the etherwarp route at a point while an uncounted secret there is in view and in reach. */
public final class WaitPoints {
	private static final Pattern COUNT = Pattern.compile("(\\d+)/(\\d+) Secrets");
	private static final int ITEM_LAG = 60; // ticks an item pickup may take to show in the count
	private static final int DROP = 24; // furthest a dug hole may drop you
	private static final int NO_COUNT = 40; // ticks to wait for a first count before giving up
	private static Map<String, List<int[]>> secrets; // {x, y, z, kind}: 0 stop, 1 bat, 2 item
	private static int mineSkipped = -2;
	private static final Map<String, List<int[]>> LEVERS = new HashMap<>(); // and keys
	private static final Set<String> DONE = new HashSet<>();
	private static final List<Stop> STOPS = new ArrayList<>(); // at the last point reached, not counted yet
	private static String room;
	private static int at = -1, found = -1, total, owed;
	private static long tick, since, owedUntil;

	private static final class Stop {
		final String id;
		final BlockPos pos;
		final boolean bat, below;
		boolean held;

		Stop(String id, BlockPos pos, boolean bat, boolean below) {
			this.id = id;
			this.pos = pos;
			this.bat = bat;
			this.below = below;
		}

		/** Starts once the secret can be seen (a locked cage hides it), ends when the player leaves. */
		void look(Minecraft mc) {
			Vec3 eye = mc.player.getEyePosition();
			double x = pos.getX() + 0.5 - eye.x, y = pos.getY() + 0.5 - eye.y, z = pos.getZ() + 0.5 - eye.z;
			double far = Math.sqrt(x * x + y * y + z * z);
			held = far < (below ? DROP + 4 : bat ? 16 : held ? 8 : 6) && (held || bat || below || seen(mc, eye)); // below: held through the dig and the fall
		}

		private boolean seen(Minecraft mc, Vec3 eye) {
			for (double y : new double[] {0.45, 0.8}) {
				Vec3 to = new Vec3(pos.getX() + 0.5, pos.getY() + y, pos.getZ() + 0.5);
				BlockHitResult hit = mc.level.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
				if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pos)) return true;
			}
			return false;
		}
	}

	private WaitPoints() {}

	static boolean holding() {
		for (Stop s : STOPS) if (s.held) return true;
		return false;
	}

	/** Held for a secret that can be taken from here, not one still to dig down to. */
	static boolean holdingHere() {
		for (Stop s : STOPS) if (s.held && !s.below) return true;
		return false;
	}

	/** Marked blocks here still to mine: the next point can be in view before the secret behind them is. */
	private static boolean mining() {
		return at != mineSkipped && RouteTools.breaksInReach();
	}

	/** The point to aim at and click, or null while the route is held. */
	public static BlockPos target() {
		return RouteTools.recording() || RouteTools.pause() && (holding() || mining()) ? null : EtherwarpAim.target();
	}

	public static void clear() {
		DONE.clear();
		STOPS.clear();
		WayIn.clear();
		WayOut.clear();
		Splits.reset();
		RouteTools.worldChanged();
		room = null;
		owed = 0;
		found = -1;
	}

	public static void onActionBar(String text) {
		if (text == null || room == null) return;
		Matcher m = COUNT.matcher(text.replaceAll("\u00a7.", ""));
		if (!m.find()) return;
		int now = Integer.parseInt(m.group(1));
		total = Integer.parseInt(m.group(2));
		boolean last = found >= 0 && found < total && now >= total;
		int gained = found < 0 ? 0 : Math.max(0, now - found);
		found = now;
		WayOut.counted(room, now, total, last);
		// an item picked up on the way here is counted late; it must not end this wait
		int late = Math.min(gained, owed);
		owed -= late;
		if (last) {
			Splits.finished();
			RouteTools.roomDone();
		}
		if (found >= total) STOPS.clear();
		else finish(gained - late);
	}

	public static void update(String key, List<BlockPos> live) {
		tick++;
		Splits.tick(key);
		if (key == null) RouteTools.noRoom();
		if (RouteTools.hidden()) Splits.hold();
		RouteTools.record(key);
		if (!Objects.equals(key, room)) {
			room = key;
			at = -1;
			found = -1;
			owed = 0;
			STOPS.clear();
		}
		if (key == null || live.isEmpty()) {
			STOPS.clear();
			return;
		}
		if (tick > owedUntil) owed = 0;
		int on = RouteTools.standing(live);
		if (on >= 0 && on != at) {
			at = on;
			mineSkipped = -2;
			Splits.landed(WayIn.savedIndex(on));
			STOPS.clear();
			arrive(on, live);
		}
		boolean before = holding();
		for (Stop stop : STOPS) stop.look(Minecraft.getInstance());
		if (!holding()) return;
		if (!before) since = tick;
		if (found < 0 && tick - since > NO_COUNT) finish(STOPS.size());
	}

	static void skip() {
		if (WayOut.active()) WayOut.dismiss();
		else if (holding()) finish(STOPS.size());
		else mineSkipped = at;
	}

	/** The last point landed on in this room, or -1. */
	static int at() {
		return at;
	}

	static String count() {
		return found < 0 ? "unknown" : found + "/" + total;
	}

	/** Whether a secret of that room was taken yet. */
	static boolean started(String key) {
		for (String id : DONE) if (id.startsWith(key + ' ')) return true;
		return false;
	}

	/** The points have other numbers now; the one being stood on counts as new. */
	static void renumbered() {
		at = -1;
	}

	private static void arrive(int i, List<BlockPos> live) {
		DungeonRooms.Room r = DungeonRooms.current();
		if (r == null || WayOut.active()) return;
		List<BlockPos> points = new ArrayList<>();
		for (BlockPos p : live) points.add(r.toRoom(p));
		boolean dug = RouteTools.dug(r.name(), points.get(i));
		for (int[] s : at(i, points, all().getOrDefault(r.name(), List.of()), r.name())) {
			BlockPos p = new BlockPos(s[0], s[1], s[2]);
			if (DONE.contains(id(p))) continue;
			if (s[3] == 2) {
				DONE.add(id(p));
				owed++;
				owedUntil = tick + ITEM_LAG;
			} else if (found < 0 || found < total) {
				STOPS.add(new Stop(id(p), r.toWorld(p), s[3] == 1, dug && points.get(i).getY() - s[1] > 3));
			}
		}
	}

	/** Ticks off up to this many of the secrets being held for. */
	private static void finish(int count) {
		for (Iterator<Stop> it = STOPS.iterator(); count > 0 && it.hasNext();) {
			Stop s = it.next();
			if (!s.held) continue;
			DONE.add(s.id);
			it.remove();
			count--;
		}
	}

	private static String id(BlockPos p) {
		return room + ' ' + p.getX() + ' ' + p.getY() + ' ' + p.getZ();
	}

	/** The secrets whose closest route point is number i. One with no point near belongs to the hole that drops down to it. */
	static List<int[]> at(int i, List<BlockPos> points, List<int[]> list, String room) {
		List<int[]> n = new ArrayList<>();
		for (int[] s : list) {
			int at = nearest(s, points, null, 5);
			if (at < 0) at = nearest(s, points, room, 5);
			if (at < 0) at = nearest(s, points, null, 6); // a step away, as far as a stop is held
			if (at == i) n.add(s);
		}
		return n;
	}

	/** The closest point in reach of a secret, or -1. With a room: the dug ones above it, as if on its level. */
	private static int nearest(int[] s, List<BlockPos> points, String room, double reach) {
		double best = s[3] == 1 ? 10 : s[3] == 2 ? 4.6 : reach;
		int at = -1;
		for (int j = 0; j < points.size(); j++) {
			BlockPos p = points.get(j);
			double x = p.getX() - s[0], y = p.getY() + 2.1 - s[1], z = p.getZ() - s[2];
			if (room != null) {
				if (y < 0 || y > DROP || !RouteTools.dug(room, p)) continue;
				y *= 0.02; // of two holes over each other the lower one
			}
			double d = Math.sqrt(x * x + y * y + z * z);
			if (d < best) {
				best = d;
				at = j;
			}
		}
		return at;
	}

	/** Something to do at route point i: a secret, a lever or a key. */
	static boolean needed(int i, List<BlockPos> points, String room) {
		return !at(i, points, all().getOrDefault(room, List.of()), room).isEmpty() || !at(i, points, LEVERS.getOrDefault(room, List.of()), room).isEmpty();
	}

	static Map<String, List<int[]>> all() {
		if (secrets != null) return secrets;
		Map<String, List<int[]>> map = new HashMap<>();
		Path file = FabricLoader.getInstance().getConfigDir().resolve("stray").resolve("rooms").resolve("rooms-modern.json");
		// without your own copy, the one inside Stray
		try (Reader in = Files.exists(file) ? Files.newBufferedReader(file) : new InputStreamReader(WaitPoints.class.getResourceAsStream("/assets/stray/dungeon/rooms-modern.json"), StandardCharsets.UTF_8)) {
			for (JsonElement e : JsonParser.parseReader(in).getAsJsonArray()) {
				JsonObject o = e.getAsJsonObject();
				List<int[]> list = new ArrayList<>();
				map.put(o.get("name").getAsString(), list);
				if (!o.has("secretCoords")) continue;
				JsonObject types = o.getAsJsonObject("secretCoords");
				for (String type : types.keySet()) {
					int kind = switch (type) { case "chest", "wither" -> 0; case "bat" -> 1; case "item" -> 2; default -> -1; };
					List<int[]> into = kind < 0 ? LEVERS.computeIfAbsent(o.get("name").getAsString(), k -> new ArrayList<>()) : list; // levers and keys never raise the count
					for (JsonElement c : types.getAsJsonArray(type)) {
						JsonObject p = c.getAsJsonObject();
						into.add(new int[] {p.get("x").getAsInt(), p.get("y").getAsInt(), p.get("z").getAsInt(), kind});
					}
				}
			}
		} catch (Exception e) {
			System.err.println("[Stray] no secret list, etherwarp routes will not wait: " + e);
		}
		return secrets = map;
	}
}
