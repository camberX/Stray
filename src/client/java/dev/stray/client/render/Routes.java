package dev.stray.client.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Edition;
import dev.stray.client.StrayClient;
import dev.stray.client.config.IslandSaves;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.util.Json;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.zip.GZIPInputStream;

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

	private record Point(int x, int y, int z, String label) {
		Point {
			label = label == null ? "" : label;
		}

		Vec3 centre() {
			return new Vec3(x + 0.5, y + 0.5, z + 0.5);
		}

		/** "3", or "3 name" when it has one. */
		String numbered(int number) {
			return number + (label.isEmpty() ? "" : " " + label);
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

	/** Built-in routes for /stray waypoints load: name, then x y z triples, and where they belong. */
	private record Preset(String name, String where, BooleanSupplier here, int[] coords) {
	}

	private static final List<Preset> PRESETS = List.of(
		new Preset("CH Ruby MF", "the Crystal Hollows", SkyblockLocation::inCrystalHollows, new int[]{
			238, 51, 398, 223, 51, 377, 220, 60, 380, 218, 64, 388, 215, 62, 400,
			217, 66, 400, 217, 57, 393, 220, 59, 396, 224, 61, 394, 228, 60, 391,
			246, 62, 391, 251, 62, 382, 252, 54, 406, 246, 53, 400, 235, 54, 406,
			226, 56, 414, 230, 59, 413, 235, 33, 392, 232, 33, 394, 230, 37, 402,
			228, 34, 413, 230, 39, 413, 227, 45, 414, 244, 42, 415, 250, 43, 412,
			240, 42, 401, 246, 46, 391, 248, 47, 383, 246, 49, 337, 245, 52, 328,
			238, 51, 319, 261, 55, 317, 259, 60, 322, 263, 46, 322, 260, 46, 327,
			266, 55, 334, 272, 57, 333, 253, 36, 320, 249, 35, 327, 245, 37, 344,
			238, 31, 343, 237, 38, 336, 241, 40, 332, 237, 47, 330, 238, 51, 319,
			232, 41, 320, 228, 49, 347, 225, 49, 355, 255, 60, 354, 243, 35, 353,
			248, 38, 353, 255, 48, 354, 245, 49, 357
		})
	);

	private static final Map<String, Island> SAVED = new LinkedHashMap<>();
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

	public static List<String> presetNames() {
		return PRESETS.stream().map(Preset::name).toList();
	}

	public static List<String> routeNames() {
		Island island = SAVED.get(IslandSaves.key());
		return island == null ? List.of() : List.copyOf(island.routes.keySet());
	}

	/** Loads a built-in route onto this island as a fresh route and makes it active. */
	public static String loadPreset(String name) {
		Preset preset = PRESETS.stream().filter(p -> p.name().equalsIgnoreCase(clean(name))).findFirst().orElse(null);
		if (preset == null) {
			return "No built-in route called " + name + ". Built-in: §e" + String.join("§f, §e", presetNames()) + "§f.";
		}
		if (!preset.here().getAsBoolean()) {
			return "§e" + preset.name() + "§f belongs to " + preset.where() + "; load it there.";
		}
		Route route = new Route();
		for (int i = 0; i + 2 < preset.coords().length; i += 3) {
			route.points.add(new Point(preset.coords()[i], preset.coords()[i + 1], preset.coords()[i + 2], ""));
		}
		Island island = island();
		island.routes.put(preset.name(), route);
		island.active = preset.name();
		changed();
		return "Loaded §e" + preset.name() + "§f (" + route.points.size() + " points) and made it active.";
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

	// ------------------------------------------------------------------ import

	private record Imported(String name, List<Point> points) {
	}

	/**
	 * Imports routes from text (normally the clipboard) onto the island you're on. Reads
	 * SkyHanni / Coleweight JSON, Skyblocker ({@code [Skyblocker-Waypoint-Data-V1]} or its
	 * JSON), Skytils V1 ({@code <Skytils-Waypoint-Data>(V1):} or its JSON) and plain
	 * "x y z" lines. Waypointer exports to all of these. Each group becomes a route; the first
	 * becomes active.
	 */
	public static String importText(String text, String wantedName) {
		if (text == null || text.isBlank()) {
			return "Your clipboard is empty. Copy a route first (SkyHanni/Coleweight, Skyblocker, Skytils or x y z lines).";
		}
		List<Imported> groups;
		String source;
		try {
			String trimmed = text.trim();
			if (trimmed.startsWith("WP:") || trimmed.startsWith("WPL:")) {
				return "That's a Waypointer code, which Stray can't read. In Waypointer, export the route as SkyHanni (or Skyblocker/Skytils) and import that.";
			}
			if (trimmed.startsWith("[Skyblocker-Waypoint-Data-V1]")) {
				source = "Skyblocker";
				groups = skyblocker(JsonParser.parseString(gunzip(trimmed.substring("[Skyblocker-Waypoint-Data-V1]".length()))));
			} else if (trimmed.startsWith("<Skytils-Waypoint-Data>(V")) {
				int end = trimmed.indexOf("):");
				String version = end < 0 ? "" : trimmed.substring("<Skytils-Waypoint-Data>(V".length(), end);
				if (!"1".equals(version)) {
					return "Skytils V" + version + " codes aren't supported; export as Skytils V1 or SkyHanni.";
				}
				source = "Skytils";
				groups = skytils(JsonParser.parseString(gunzip(trimmed.substring(end + 2))));
			} else if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
				JsonElement json = JsonParser.parseString(trimmed);
				if (json instanceof JsonObject o && o.has("categories")) {
					source = "Skytils";
					groups = skytils(json);
				} else if (json instanceof JsonArray list && !list.isEmpty() && list.get(0) instanceof JsonObject first && first.has("waypoints")) {
					source = "Skyblocker";
					groups = skyblocker(json);
				} else {
					source = "SkyHanni/Coleweight";
					groups = List.of(new Imported("", coleweight(json)));
				}
			} else {
				source = "coordinates";
				groups = List.of(new Imported("", lines(trimmed)));
			}
		} catch (RuntimeException exception) {
			return "Couldn't read that route: " + (exception.getMessage() == null ? "it isn't in a format Stray knows" : exception.getMessage()) + ".";
		}
		Island island = island();
		List<String> made = new ArrayList<>();
		int total = 0;
		for (Imported group : groups) {
			if (group.points().isEmpty()) {
				continue;
			}
			String base = clean(!wantedName.isBlank() && groups.size() == 1 ? wantedName : group.name().isBlank() ? (wantedName.isBlank() ? "Imported" : wantedName) : group.name());
			String name = base;
			for (int n = 2; island.routes.containsKey(name); n++) {
				name = base + " " + n;
			}
			Route route = new Route();
			route.points.addAll(group.points().subList(0, Math.min(MAX_POINTS, group.points().size())));
			island.routes.put(name, route);
			made.add(name);
			total += route.points.size();
		}
		if (made.isEmpty()) {
			return "No points found in that " + source + " route.";
		}
		island.active = made.get(0);
		changed();
		return "Imported " + total + " points from " + source + " as " + (made.size() == 1 ? "route §e" + made.get(0) : made.size() + " routes (§e" + String.join("§f, §e", made) + "§f)")
			+ "§f onto " + IslandSaves.label() + ".";
	}

	/** SkyHanni / Coleweight: a list of {x, y, z, options: {name}}; numbered names give the order. */
	private static List<Point> coleweight(JsonElement json) {
		if (!json.isJsonArray()) {
			throw new IllegalArgumentException("expected a list of waypoints");
		}
		List<Point> points = new ArrayList<>();
		List<Integer> order = new ArrayList<>();
		boolean numbered = true;
		for (JsonElement element : json.getAsJsonArray()) {
			if (!(element instanceof JsonObject o) || !located(o)) {
				continue;
			}
			JsonObject options = Json.object(o, "options");
			String name = options != null && options.has("name") ? options.get("name").getAsString() : "";
			Integer number = null;
			try {
				number = Integer.parseInt(name.trim());
			} catch (NumberFormatException ignored) {
				numbered = false;
			}
			order.add(number);
			points.add(new Point(floor(o.get("x")), floor(o.get("y")), floor(o.get("z")), number == null ? name : ""));
		}
		if (!numbered) {
			return points;
		}
		return IntStream.range(0, points.size()).boxed().sorted(Comparator.comparingInt(order::get)).map(points::get).toList();
	}

	private static boolean located(JsonObject o) {
		return o.has("x") && o.has("y") && o.has("z");
	}

	private static int floor(JsonElement number) {
		return (int) Math.floor(number.getAsDouble());
	}

	/** A point from its whole x, y and z and its name. */
	private static Point point(JsonObject o) {
		return new Point(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt(), textOf(o.get("name")));
	}

	/** Skyblocker: a list of groups {name, island, waypoints: [{pos: [x, y, z], name}]}. */
	private static List<Imported> skyblocker(JsonElement json) {
		List<Imported> out = new ArrayList<>();
		JsonArray groups = json.isJsonArray() ? json.getAsJsonArray() : new JsonArray();
		if (json.isJsonObject()) {
			groups.add(json);
		}
		for (JsonElement element : groups) {
			if (!(element instanceof JsonObject group)) {
				continue;
			}
			List<Point> points = new ArrayList<>();
			JsonArray waypoints = group.has("waypoints") && group.get("waypoints").isJsonArray() ? group.getAsJsonArray("waypoints") : new JsonArray();
			for (JsonElement w : waypoints) {
				if (!(w instanceof JsonObject o)) {
					continue;
				}
				JsonArray pos = Json.array(o, "pos");
				if (pos != null && pos.size() >= 3) {
					points.add(new Point(floor(pos.get(0)), floor(pos.get(1)), floor(pos.get(2)), textOf(o.get("name"))));
				} else if (located(o)) {
					points.add(point(o));
				}
			}
			out.add(new Imported(textOf(group.get("name")), points));
		}
		return out;
	}

	/** Skytils V1: {categories: [{name, island, waypoints: [{name, x, y, z}]}]}. */
	private static List<Imported> skytils(JsonElement json) {
		if (!(json instanceof JsonObject root) || !root.has("categories")) {
			throw new IllegalArgumentException("no Skytils categories");
		}
		List<Imported> out = new ArrayList<>();
		for (JsonElement element : root.getAsJsonArray("categories")) {
			if (!(element instanceof JsonObject category)) {
				continue;
			}
			List<Point> points = new ArrayList<>();
			JsonArray waypoints = category.has("waypoints") ? category.getAsJsonArray("waypoints") : new JsonArray();
			for (JsonElement w : waypoints) {
				JsonObject o = w.getAsJsonObject();
				if (located(o)) {
					points.add(point(o));
				}
			}
			out.add(new Imported(textOf(category.get("name")), points));
		}
		return out;
	}

	/** Plain text: one "x y z" (or "x, y, z") per line; anything after the numbers is the label. */
	private static List<Point> lines(String text) {
		List<Point> points = new ArrayList<>();
		Pattern line = Pattern.compile("(-?\\d+(?:\\.\\d+)?)[ ,]+(-?\\d+(?:\\.\\d+)?)[ ,]+(-?\\d+(?:\\.\\d+)?)\\s*(.*)");
		for (String raw : text.split("\\R")) {
			Matcher m = line.matcher(raw.trim());
			if (m.find()) {
				points.add(new Point((int) Math.floor(Double.parseDouble(m.group(1))), (int) Math.floor(Double.parseDouble(m.group(2))),
					(int) Math.floor(Double.parseDouble(m.group(3))), m.group(4).trim()));
			}
		}
		if (points.isEmpty()) {
			throw new IllegalArgumentException("it isn't SkyHanni, Skyblocker, Skytils or x y z coordinates");
		}
		return points;
	}

	private static String textOf(JsonElement element) {
		if (element == null || element.isJsonNull()) {
			return "";
		}
		if (element.isJsonPrimitive()) {
			return element.getAsString();
		}
		if (element.isJsonObject() && element.getAsJsonObject().has("text")) {
			return element.getAsJsonObject().get("text").getAsString();
		}
		return "";
	}

	private static String gunzip(String base64) {
		try {
			byte[] bytes = Base64.getDecoder().decode(base64.trim());
			try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
				return new String(in.readNBytes(4 * 1024 * 1024), StandardCharsets.UTF_8);
			}
		} catch (IOException | IllegalArgumentException exception) {
			throw new IllegalArgumentException("the code is damaged or incomplete");
		}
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
			boolean next = StrayClient.menuKeyHeld(config.routeNextKey);
			boolean prev = StrayClient.menuKeyHeld(config.routePrevKey);
			boolean add = StrayClient.menuKeyHeld(config.routeAddKey);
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
		boolean onTop = config.routesThroughWalls && !Edition.LEGIT;
		int rgb = COLORS[Math.floorMod(config.routesColor, COLORS.length)];
		int current = Math.min(route.index, route.points.size() - 1);
		Vec3 eye = client.player.getEyePosition(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		if (editing) {
			for (int i = 0; i < route.points.size(); i++) {
				Point point = route.points.get(i);
				Point next = route.points.get((i + 1) % route.points.size());
				box(point, rgb, onTop);
				if (route.points.size() > 1) {
					RenderCompat.top(Gizmos.line(point.centre(), next.centre(), 0xA0000000 | rgb, 1.5f), onTop);
				}
				label(point, point.numbered(i + 1), i == current ? 0xFFFFFFFF : 0xFFCCCCCC, eye, onTop);
			}
			return;
		}
		Point point = route.points.get(current);
		box(point, rgb, onTop);
		label(point, point.numbered(current + 1) + "  " + String.format(Locale.ROOT, "%.0fm", eye.distanceTo(point.centre())), 0xFFFFFFFF, eye, onTop);
		if (config.routesTracer) {
			Vec3 look = client.player.getViewVector(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
			RenderCompat.top(Gizmos.line(eye.add(look.scale(0.6)), point.centre(), 0xFF000000 | rgb, 2f), onTop);
		}
		if (config.routesShowNext && route.points.size() > 1) {
			int nextIndex = (current + 1) % route.points.size();
			Point next = route.points.get(nextIndex);
			box(next, rgb, onTop);
			RenderCompat.top(Gizmos.line(point.centre(), next.centre(), 0x80000000 | rgb, 1.5f), onTop);
			label(next, String.valueOf(nextIndex + 1), 0xFFAAAAAA, eye, onTop);
		}
	}

	private static void box(Point point, int rgb, boolean onTop) {
		BoxWaypoints.styled(point.x + 0.5, point.y, point.z + 0.5, rgb, onTop);
	}

	private static void label(Point point, String text, int color, Vec3 eye, boolean onTop) {
		Vec3 at = point.centre().add(0, 1.1, 0);
		// Grows with distance so it stays readable far away.
		float scale = TextGizmo.Style.DEFAULT_SCALE * (float) Math.max(1.0, eye.distanceTo(at) / 10.0);
		RenderCompat.top(Gizmos.billboardText(text, at, TextGizmo.Style.forColorAndCentered(color).withScale(scale)), onTop);
	}

	// ------------------------------------------------------------------ helpers

	private static void tell(String text) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null && client.gui != null) {
			client.gui.hud.setOverlayMessage(Component.literal("§bRoute §7» §f" + text), false);
		}
	}

	private static BlockPos target(boolean looking) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return null;
		}
		if (looking) {
			return client.hitResult instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK ? block.getBlockPos() : null;
		}
		// The block you stand on.
		return BlockPos.containing(client.player.position().add(0, -0.2, 0));
	}

	private static int nearest(Route route) {
		Player player = Minecraft.getInstance().player;
		int best = -1;
		double bestDist = Double.MAX_VALUE;
		for (int i = 0; player != null && i < route.points.size(); i++) {
			double dist = player.position().distanceToSqr(route.points.get(i).centre());
			if (dist < bestDist) {
				bestDist = dist;
				best = i;
			}
		}
		return best;
	}

	private static String find(Island island, String name) {
		return island.routes.keySet().stream().filter(clean(name)::equalsIgnoreCase).findFirst().orElse(null);
	}

	private static String clean(String text) {
		return text == null ? "" : text.replace('§', ' ').trim();
	}

	private static void changed() {
		dirty = true;
		save();
	}

	private static void load() {
		JsonObject islands = IslandSaves.readIslands(FILE);
		for (String key : islands.keySet()) {
			if (!(islands.get(key) instanceof JsonObject o)) {
				continue;
			}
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
