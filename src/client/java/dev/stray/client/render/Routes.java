package dev.stray.client.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.stray.client.config.IslandSaves;
import dev.stray.client.config.StrayConfig;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Routes: ordered waypoints per SkyBlock island, in the spirit of Waypointer's routes (written
 * from its feature list, not its code). Each island keeps any number of named routes and one
 * active route. The point you're heading to is drawn with a line from you and a label with
 * its number and distance; reaching it moves on to the next (wrapping round). Editor mode shows
 * every point, numbered and joined up. Visual only.
 */
public final class Routes {
	private static final Path FILE = IslandSaves.DIR.resolve("routes.json");
	private static final int MAX_POINTS = 512;
	public static final String[] COLOR_NAMES = {"Cyan", "Green", "Yellow", "Orange", "Red", "Pink", "Purple", "White"};
	public static final int[] COLORS = {0x40E0FF, 0x55FF55, 0xFFFF55, 0xFFAA00, 0xFF5555, 0xFF77CC, 0xAA66FF, 0xFFFFFF};

	private static final class Point {
		final int x;
		final int y;
		final int z;
		final String label;

		Point(int x, int y, int z, String label) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.label = label == null ? "" : label;
		}

		Vec3 centre() {
			return new Vec3(x + 0.5, y + 0.5, z + 0.5);
		}
	}

	private static final class Route {
		final List<Point> points = new ArrayList<>();
		int index;
	}

	private static final class Island {
		final Map<String, Route> routes = new LinkedHashMap<>();
		String active = "";
	}

	private static final Map<String, Island> SAVED = new LinkedHashMap<>();
	private static boolean loaded;
	private static boolean editing;
	private static boolean dirty;

	private Routes() {
	}

	public static void init() {
		load();
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> save());
	}

	// ------------------------------------------------------------------ queries

	private static Island island() {
		return SAVED.computeIfAbsent(IslandSaves.key(), k -> new Island());
	}

	private static Route active() {
		Island island = SAVED.get(IslandSaves.key());
		return island == null || island.active.isEmpty() ? null : island.routes.get(island.active);
	}

	public static boolean editing() {
		return editing;
	}

	// ------------------------------------------------------------------ actions (each returns what to say in chat)

	public static String status() {
		Island island = SAVED.get(IslandSaves.key());
		if (island == null || island.routes.isEmpty()) {
			return "No routes on " + IslandSaves.label() + ". Make one with /stray route create <name>.";
		}
		Route route = active();
		if (route == null) {
			return "No active route. Pick one with /stray route select <name>.";
		}
		return "Route §e" + island.active + "§f: " + (route.points.isEmpty() ? "no points yet" : "point " + (route.index + 1) + "/" + route.points.size())
			+ (editing ? " §7(editing)" : "");
	}

	public static String list() {
		Island island = SAVED.get(IslandSaves.key());
		if (island == null || island.routes.isEmpty()) {
			return "No routes on " + IslandSaves.label() + ".";
		}
		StringBuilder out = new StringBuilder("Routes on " + IslandSaves.label() + ":");
		for (Map.Entry<String, Route> entry : island.routes.entrySet()) {
			out.append("\n ").append(entry.getKey().equals(island.active) ? "§a▶ " : "§7- ").append("§f").append(entry.getKey())
				.append(" §7(").append(entry.getValue().points.size()).append(" points)");
		}
		return out.toString();
	}

	public static String create(String name) {
		String key = clean(name);
		if (key.isEmpty()) {
			return "Give the route a name.";
		}
		Island island = island();
		if (island.routes.containsKey(key)) {
			island.active = key;
			changed();
			return "Route §e" + key + "§f already exists; it's now active.";
		}
		island.routes.put(key, new Route());
		island.active = key;
		changed();
		return "Created route §e" + key + "§f. Add points with /stray route add (or the Add point key).";
	}

	public static String select(String name) {
		Island island = island();
		String key = find(island, name);
		if (key == null) {
			return "No route called " + name + " on this island.";
		}
		island.active = key;
		changed();
		return "Active route: §e" + key + "§f.";
	}

	public static String delete(String name) {
		Island island = island();
		String key = find(island, name);
		if (key == null) {
			return "No route called " + name + " on this island.";
		}
		island.routes.remove(key);
		if (key.equals(island.active)) {
			island.active = island.routes.isEmpty() ? "" : island.routes.keySet().iterator().next();
		}
		changed();
		return "Deleted route §e" + key + "§f.";
	}

	/** Adds a point where you stand (or the block you look at), after the last point. */
	public static String add(String label, boolean looking) {
		return place(label, looking, false);
	}

	/** Adds a point just before the one you're heading to. */
	public static String insert(String label, boolean looking) {
		return place(label, looking, true);
	}

	private static String place(String label, boolean looking, boolean before) {
		Route route = active();
		if (route == null) {
			return "No active route. Make one with /stray route create <name>.";
		}
		if (route.points.size() >= MAX_POINTS) {
			return "This route has " + MAX_POINTS + " points already.";
		}
		BlockPos at = target(looking);
		if (at == null) {
			return looking ? "You're not looking at a block." : "Not in a world.";
		}
		Point point = new Point(at.getX(), at.getY(), at.getZ(), clean(label));
		int number;
		if (before && !route.points.isEmpty()) {
			route.points.add(route.index, point);
			number = route.index + 1;
		} else {
			route.points.add(point);
			number = route.points.size();
		}
		changed();
		return "Added point §e" + number + "§f at " + at.getX() + " " + at.getY() + " " + at.getZ() + (point.label.isEmpty() ? "" : " (" + point.label + ")") + ".";
	}

	/** Removes point n (1-based), or the one nearest to you when n is 0. */
	public static String remove(int number) {
		Route route = active();
		if (route == null || route.points.isEmpty()) {
			return "The active route has no points.";
		}
		int index = number > 0 ? number - 1 : nearest(route);
		if (index < 0 || index >= route.points.size()) {
			return "There's no point " + number + ".";
		}
		route.points.remove(index);
		if (route.index > index || route.index >= route.points.size()) {
			route.index = Math.max(0, route.index - 1);
		}
		changed();
		return "Removed point §e" + (index + 1) + "§f.";
	}

	public static String move(int from, int to) {
		Route route = active();
		if (route == null || from < 1 || to < 1 || from > route.points.size() || to > route.points.size()) {
			return "Use point numbers from 1 to " + (route == null ? 0 : route.points.size()) + ".";
		}
		Point point = route.points.remove(from - 1);
		route.points.add(to - 1, point);
		changed();
		return "Moved point " + from + " to " + to + ".";
	}

	public static String step(int by) {
		Route route = active();
		if (route == null || route.points.isEmpty()) {
			return "The active route has no points.";
		}
		route.index = Math.floorMod(route.index + by, route.points.size());
		changed();
		return "Heading to point §e" + (route.index + 1) + "§f/" + route.points.size() + ".";
	}

	public static String jump(int number) {
		Route route = active();
		if (route == null || number < 1 || number > route.points.size()) {
			return "Use a point number from 1 to " + (route == null ? 0 : route.points.size()) + ".";
		}
		route.index = number - 1;
		changed();
		return "Heading to point §e" + number + "§f.";
	}

	public static String clearPoints() {
		Route route = active();
		if (route == null) {
			return "No active route.";
		}
		int n = route.points.size();
		route.points.clear();
		route.index = 0;
		changed();
		return "Removed all " + n + " points.";
	}

	public static String toggleEditing() {
		editing = !editing;
		return editing ? "Route editor on: every point shows, numbered." : "Route editor off.";
	}

	// ------------------------------------------------------------------ every tick

	private static boolean nextHeld;
	private static boolean prevHeld;
	private static boolean addHeld;

	/** Reaching the point you're heading to moves on to the next one; the route keys. */
	public static void tick(Minecraft client) {
		if (dirty && client.player != null && client.player.tickCount % 100 == 0) {
			save();
		}
		StrayConfig config = StrayConfig.get();
		if (config.routes && client.player != null) {
			boolean next = dev.stray.client.StrayClient.menuKeyHeld(config.routeNextKey);
			boolean prev = dev.stray.client.StrayClient.menuKeyHeld(config.routePrevKey);
			boolean add = dev.stray.client.StrayClient.menuKeyHeld(config.routeAddKey);
			if (next && !nextHeld) {
				tell(step(1));
			}
			if (prev && !prevHeld) {
				tell(step(-1));
			}
			if (add && !addHeld) {
				tell(add("", false));
			}
			nextHeld = next;
			prevHeld = prev;
			addHeld = add;
		}
		Route route = active();
		if (!config.routes || editing || route == null || route.points.isEmpty() || client.player == null) {
			return;
		}
		Point point = route.points.get(Math.min(route.index, route.points.size() - 1));
		double radius = Math.max(0.5, config.routesRadius);
		if (client.player.position().add(0, 0.5, 0).distanceToSqr(point.centre()) <= radius * radius) {
			route.index = (route.index + 1) % route.points.size();
			dirty = true;
		}
	}

	// ------------------------------------------------------------------ drawing

	private static void draw() {
		StrayConfig config = StrayConfig.get();
		Route route = active();
		Minecraft client = Minecraft.getInstance();
		if (!config.routes || route == null || route.points.isEmpty() || client.player == null) {
			return;
		}
		boolean onTop = config.routesThroughWalls && !dev.stray.Edition.LEGIT;
		int rgb = COLORS[Math.floorMod(config.routesColor, COLORS.length)];
		int current = Math.min(route.index, route.points.size() - 1);
		Vec3 eye = client.player.getEyePosition(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		if (editing) {
			for (int i = 0; i < route.points.size(); i++) {
				Point point = route.points.get(i);
				Point next = route.points.get((i + 1) % route.points.size());
				boolean here = i == current;
				box(point, here ? 0xFF000000 | rgb : 0xB0000000 | rgb, here ? 0x50000000 | rgb : 0x20000000 | rgb, onTop);
				if (route.points.size() > 1) {
					top(Gizmos.line(point.centre(), next.centre(), 0xA0000000 | rgb, 1.5f), onTop);
				}
				label(point, (i + 1) + (point.label.isEmpty() ? "" : " " + point.label), here ? 0xFFFFFFFF : 0xFFCCCCCC, eye, onTop);
			}
			return;
		}
		Point point = route.points.get(current);
		box(point, 0xFF000000 | rgb, 0x50000000 | rgb, onTop);
		double dist = eye.distanceTo(point.centre());
		label(point, (current + 1) + (point.label.isEmpty() ? "" : " " + point.label) + "  " + String.format(Locale.ROOT, "%.0fm", dist), 0xFFFFFFFF, eye, onTop);
		if (config.routesTracer) {
			Vec3 look = client.player.getViewVector(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
			top(Gizmos.line(eye.add(look.scale(0.6)), point.centre(), 0xFF000000 | rgb, 2f), onTop);
		}
		if (config.routesShowNext && route.points.size() > 1) {
			int nextIndex = (current + 1) % route.points.size();
			Point next = route.points.get(nextIndex);
			box(next, 0x80000000 | rgb, 0x18000000 | rgb, onTop);
			top(Gizmos.line(point.centre(), next.centre(), 0x80000000 | rgb, 1.5f), onTop);
			label(next, String.valueOf(nextIndex + 1), 0xFFAAAAAA, eye, onTop);
		}
	}

	private static void box(Point point, int outline, int fill, boolean onTop) {
		AABB box = new AABB(point.x, point.y, point.z, point.x + 1, point.y + 1, point.z + 1);
		top(Gizmos.cuboid(box, GizmoStyle.strokeAndFill(outline, 2f, fill)), onTop);
	}

	private static void label(Point point, String text, int color, Vec3 eye, boolean onTop) {
		Vec3 at = point.centre().add(0, 1.1, 0);
		// Grows with distance so it stays readable far away.
		float scale = TextGizmo.Style.DEFAULT_SCALE * (float) Math.max(1.0, eye.distanceTo(at) / 10.0);
		top(Gizmos.billboardText(text, at, TextGizmo.Style.forColorAndCentered(color).withScale(scale)), onTop);
	}

	private static void top(GizmoProperties gizmo, boolean onTop) {
		if (onTop) {
			gizmo.setAlwaysOnTop();
		}
	}

	// ------------------------------------------------------------------ helpers

	private static void tell(String text) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null && client.gui != null) {
			client.gui.hud.setOverlayMessage(net.minecraft.network.chat.Component.literal("§bRoute §7» §f" + text), false);
		}
	}

	private static BlockPos target(boolean looking) {
		Minecraft client = Minecraft.getInstance();
		Player player = client.player;
		if (player == null) {
			return null;
		}
		if (looking) {
			HitResult hit = client.hitResult;
			return hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK ? block.getBlockPos() : null;
		}
		// The block you stand on.
		return BlockPos.containing(player.position().add(0, -0.2, 0));
	}

	private static int nearest(Route route) {
		Player player = Minecraft.getInstance().player;
		if (player == null) {
			return -1;
		}
		int best = -1;
		double bestDist = Double.MAX_VALUE;
		for (int i = 0; i < route.points.size(); i++) {
			double dist = player.position().distanceToSqr(route.points.get(i).centre());
			if (dist < bestDist) {
				bestDist = dist;
				best = i;
			}
		}
		return best;
	}

	private static String find(Island island, String name) {
		String key = clean(name);
		for (String route : island.routes.keySet()) {
			if (route.equalsIgnoreCase(key)) {
				return route;
			}
		}
		return null;
	}

	private static String clean(String text) {
		return text == null ? "" : text.replace('§', ' ').trim();
	}

	private static void changed() {
		dirty = true;
		save();
	}

	private static void load() {
		if (loaded) {
			return;
		}
		loaded = true;
		JsonObject islands = IslandSaves.readIslands(FILE);
		for (String key : islands.keySet()) {
			JsonElement element = islands.get(key);
			if (!element.isJsonObject()) {
				continue;
			}
			JsonObject o = element.getAsJsonObject();
			Island island = new Island();
			island.active = o.has("active") ? o.get("active").getAsString() : "";
			JsonObject routes = o.has("routes") && o.get("routes").isJsonObject() ? o.getAsJsonObject("routes") : new JsonObject();
			for (String name : routes.keySet()) {
				JsonObject r = routes.getAsJsonObject(name);
				Route route = new Route();
				route.index = r.has("index") ? r.get("index").getAsInt() : 0;
				JsonArray points = r.has("points") ? r.getAsJsonArray("points") : new JsonArray();
				for (JsonElement p : points) {
					JsonObject point = p.getAsJsonObject();
					route.points.add(new Point(point.get("x").getAsInt(), point.get("y").getAsInt(), point.get("z").getAsInt(),
						point.has("label") ? point.get("label").getAsString() : ""));
				}
				route.index = route.points.isEmpty() ? 0 : Math.floorMod(route.index, route.points.size());
				island.routes.put(name, route);
			}
			SAVED.put(key, island);
		}
	}

	private static void save() {
		dirty = false;
		JsonObject islands = new JsonObject();
		for (Map.Entry<String, Island> entry : SAVED.entrySet()) {
			Island island = entry.getValue();
			if (island.routes.isEmpty()) {
				continue;
			}
			JsonObject o = new JsonObject();
			o.addProperty("active", island.active);
			JsonObject routes = new JsonObject();
			for (Map.Entry<String, Route> r : island.routes.entrySet()) {
				JsonObject route = new JsonObject();
				route.addProperty("index", r.getValue().index);
				JsonArray points = new JsonArray();
				for (Point point : r.getValue().points) {
					JsonObject p = new JsonObject();
					p.addProperty("x", point.x);
					p.addProperty("y", point.y);
					p.addProperty("z", point.z);
					if (!point.label.isEmpty()) {
						p.addProperty("label", point.label);
					}
					points.add(p);
				}
				route.add("points", points);
				routes.add(r.getKey(), route);
			}
			o.add("routes", routes);
			islands.add(entry.getKey(), o);
		}
		IslandSaves.writeIslands(FILE, islands);
	}
}
