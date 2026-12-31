package dev.stray.client.dungeon;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;

/** Break markers on the Browse routes screen. They travel in the room's own list as longer entries, which a plain Stray skips. */
public final class BreakShare {
	private static final int MAX = 256; // a room; from the internet
	private static boolean refused;

	/** Stands in for EtherwarpRoutes.upload on the Share button. Shares the warps alone when the site does not take the markers. */
	public static void upload(String name, JsonObject rooms, Consumer<EtherwarpRoutes.Result<String>> done) {
		JsonObject all = rooms.deepCopy();
		for (String room : all.keySet()) all.getAsJsonArray(room).addAll(RouteTools.breakList(RouteTools.breaks().getOrDefault(room, Map.of())));
		int marks = marks(all);
		if (marks == 0 || refused) {
			EtherwarpRoutes.upload(name, rooms, done);
			return;
		}
		EtherwarpRoutes.upload(name, all, first -> {
			if (first.error() == null) {
				done.accept(first);
				check(first.value(), marks);
			} else if (first.error().startsWith("Too fast")) { // nothing was looked at yet
				done.accept(first);
			} else {
				EtherwarpRoutes.upload(name, rooms, plain -> {
					refused = plain.error() == null || !plain.error().equals(first.error());
					if (plain.error() == null) left();
					done.accept(plain);
				});
			}
		});
	}

	/** The site may take the route and still drop what it does not know. */
	private static void check(String id, int marks) {
		if (id == null || id.isEmpty()) return;
		EtherwarpRoutes.detail(id, r -> {
			if (r.value() == null) return;
			if (marks(r.value().rooms()) == marks) EtherwarpAim.chat("\u00a7aShared with " + marks + " break markers.");
			else left();
		});
	}

	private static void left() {
		int[] n = {0, 0};
		Map<String, Map<BlockPos, BlockPos>> known = known();
		RouteTools.breaks().forEach((room, blocks) -> blocks.forEach((block, owner) -> n[known.getOrDefault(room, Map.of()).containsKey(block) ? 0 : 1]++));
		EtherwarpAim.chat("\u00a7aShared. \u00a77stray.gay only keeps warps, but anyone with this Stray gets " + n[0] + " break markers from it" + (n[1] == 0 ? "." : ". " + n[1] + " are newer than Stray's own: send \u00a7fconfig/stray/etherwarp-breaks.json\u00a77 for those."));
	}

	/** Stands in for EtherwarpAim.importRooms on the Use route button. A route shared without any markers gets the ones that come with Stray. */
	public static int take(JsonObject in) {
		int rooms = EtherwarpAim.importRooms(in);
		if (rooms == 0) return rooms;
		if (marks(in) == 0) {
			fill(in);
			return rooms;
		}
		Map<String, Map<BlockPos, BlockPos>> found = new HashMap<>();
		for (String room : in.keySet()) {
			if (!in.get(room).isJsonArray() || points(in.getAsJsonArray(room)) == 0 || room.isBlank() || room.length() > 64) continue;
			Map<BlockPos, BlockPos> blocks = new LinkedHashMap<>();
			for (JsonElement e : in.getAsJsonArray(room)) if (mark(e) && blocks.size() < MAX) blocks.put(RouteTools.pos(e.getAsJsonArray(), 0), RouteTools.owner(e.getAsJsonArray()));
			found.put(room, blocks);
		}
		Path f = RouteTools.file("etherwarp-breaks.json");
		try {
			if (Files.exists(f)) Files.copy(f, RouteTools.file("etherwarp-breaks.backup.json"), StandardCopyOption.REPLACE_EXISTING);
		} catch (Exception e) {
			EtherwarpAim.chat("\u00a7cKept your own break markers, they could not be backed up: " + e.getMessage());
			return rooms;
		}
		found.forEach((room, blocks) -> {
			if (blocks.isEmpty()) RouteTools.breaks().remove(room);
			else RouteTools.breaks().put(room, blocks);
		});
		if (RouteTools.saveBreaks()) EtherwarpAim.chat("\u00a7aGot " + marks(in) + " break markers too.");
		return rooms;
	}

	/** The markers that come with Stray, for warps that are in this route. Only adds: yours stay. */
	private static void fill(JsonObject in) {
		int[] added = {0};
		known().forEach((room, blocks) -> {
			if (!in.has(room) || !in.get(room).isJsonArray()) return;
			Set<?> warps = EtherwarpAim.SAVED.getOrDefault(room, Set.of());
			blocks.forEach((block, owner) -> {
				if (!warps.contains(owner)) return;
				if (RouteTools.breaks().computeIfAbsent(room, k -> new LinkedHashMap<>()).putIfAbsent(block, owner) == null) added[0]++;
			});
		});
		if (added[0] > 0 && RouteTools.saveBreaks()) EtherwarpAim.chat("\u00a7aAdded " + added[0] + " break markers for these warps.");
	}

	private static Map<String, Map<BlockPos, BlockPos>> known() {
		Map<String, Map<BlockPos, BlockPos>> all = new HashMap<>();
		try {
			JsonObject o = RouteTools.bundled();
			for (String room : o.keySet()) {
				Map<BlockPos, BlockPos> blocks = new LinkedHashMap<>();
				for (JsonElement e : o.getAsJsonArray(room)) if (mark(e)) blocks.put(RouteTools.pos(e.getAsJsonArray(), 0), RouteTools.owner(e.getAsJsonArray()));
				all.put(room, blocks);
			}
		} catch (Exception e) {
			System.err.println("[Stray] the bundled break markers could not be read: " + e);
		}
		return all;
	}

	/** Stands in for JsonArray.size where the screen counts a room's points. */
	public static int points(JsonArray room) {
		int n = 0;
		for (JsonElement e : room) if (e.isJsonArray() && e.getAsJsonArray().size() == 3) n++;
		return n;
	}

	private static int marks(JsonObject rooms) {
		int n = 0;
		for (String room : rooms.keySet()) if (rooms.get(room).isJsonArray()) for (JsonElement e : rooms.getAsJsonArray(room)) if (mark(e)) n++;
		return n;
	}

	private static boolean mark(JsonElement e) {
		return e.toString().matches("\\[-?\\d{1,7}(,-?\\d{1,7}){2}(,0|(,-?\\d{1,7}){3})]");
	}
}
