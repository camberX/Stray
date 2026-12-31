package dev.stray.client.dungeon;

import com.google.gson.*;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.ui.MenuFont;
import java.nio.file.*;
import java.util.*;
import java.util.function.LongSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** Times each room from the first step to the last secret, against the best run from the same door. */
public final class Splits {
	private static final long SHOW_MS = 3000;
	static LongSupplier clock = () -> System.nanoTime() / 1_000_000;
	private static final Set<String> SEEN = new HashSet<>();
	private static final Map<Integer, Long> TIMES = new LinkedHashMap<>(); // route point -> ms since the start
	private static JsonObject bests;
	private static String run;
	private static Vec3 origin;
	private static long start = -1, shownAt;
	private static boolean over;
	private static String shown;
	private static int color;

	private Splits() {}

	static void reset() {
		SEEN.clear();
		TIMES.clear();
		run = null;
		origin = null;
		start = -1;
		over = false;
		shown = null;
	}

	static void tick(String key) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		Vec3 at = mc.player.position();
		long now = clock.getAsLong();
		double x = origin == null ? 0 : at.x - origin.x, z = origin == null ? 0 : at.z - origin.z, moved = x * x + z * z;
		if (origin == null || run == null && key == null && moved > 64) { // still being placed in the world
			origin = at;
			start = -1;
		} else if (start < 0 && moved > 0.01) {
			start = now;
		}
		if (key == null || key.equals(run)) return;
		if (run != null) {
			origin = at;
			start = now;
		}
		run = key;
		over = !SEEN.add(key); // coming back to a room does not time it again
		TIMES.clear();
	}

	/** The clock of a hidden route starts when it appears. */
	static void hold() {
		if (Minecraft.getInstance().player == null || !TIMES.isEmpty()) return;
		origin = Minecraft.getInstance().player.position();
		start = clock.getAsLong();
	}

	static void landed(int point) {
		if (point < 0 || !RouteTools.splits() || RouteTools.recording() || over || start < 0 || TIMES.containsKey(point)) return;
		long ms = clock.getAsLong() - start;
		TIMES.put(point, ms);
		JsonObject best = best();
		Long then = best == null || !sameRoute(best) ? null : split(best, point);
		shown = "Point " + (point + 1) + "   " + seconds(ms) + (then == null ? "" : "   " + signed(ms - then));
		color = then == null ? 0xFFEEF1F5 : ms <= then ? 0xFF6BE38A : 0xFFFF6B6B;
		shownAt = clock.getAsLong();
	}

	/** The room's last secret was just counted. */
	static void finished() {
		if (!RouteTools.splits() || RouteTools.recording() || over || start < 0 || run == null) return;
		over = true;
		if (RouteTools.hidden()) return; // found them all while clearing: not a run of the route
		long total = clock.getAsLong() - start;
		JsonObject best = best();
		String say = "\u00a7f" + run + "\u00a77: \u00a7f" + seconds(total);
		if (best == null) {
			say += "\u00a77, saved as your best.";
		} else {
			long then = best.get("total").getAsLong();
			say += total < then ? "\u00a7a, new best! \u00a77(was " + seconds(then) + ")" : "\u00a77, \u00a7c" + signed(total - then) + "\u00a77 on your best.";
			if (total >= then && sameRoute(best)) say += worst(best, total);
		}
		EtherwarpAim.chat(say);
		String door = door();
		if (door == null) return;
		double usual = best == null ? total : total > 4 * best.get("total").getAsLong() ? usual(best) : 0.7 * usual(best) + 0.3 * total; // left standing is not a run
		if (best == null || total < best.get("total").getAsLong()) save(total);
		if (!bests.has(door)) return;
		bests.getAsJsonObject(door).addProperty("usual", Math.round(usual));
		write();
	}

	/** The stretch that lost the most time; both runs must have gone point to point the same way there. */
	private static String worst(JsonObject best, long total) {
		long most = 50, last = 0, lastThen = 0;
		int from = -1;
		String where = "";
		for (Map.Entry<Integer, Long> e : TIMES.entrySet()) {
			Long then = split(best, e.getKey());
			if (then == null) continue;
			long lost = e.getValue() - last - (then - lastThen);
			if (lost > most) {
				most = lost;
				where = from < 0 ? "getting to point " + (e.getKey() + 1) : "point " + (from + 1) + " to " + (e.getKey() + 1);
			}
			last = e.getValue();
			lastThen = then;
			from = e.getKey();
		}
		long lost = total - last - (best.get("total").getAsLong() - lastThen);
		if (lost > most) {
			most = lost;
			where = from < 0 ? "" : "after point " + (from + 1);
		}
		return where.isEmpty() ? "" : " Most lost: \u00a7f" + where + " \u00a7c(" + signed(most) + ")";
	}

	// ---- best runs

	private static String door() {
		DungeonRooms.Room r = DungeonRooms.current();
		if (r == null || run == null) return null;
		BlockPos p = r.toRoom(new BlockPos((int) Math.floor(origin.x), (int) Math.floor(origin.y), (int) Math.floor(origin.z)));
		return run + "@" + Math.floorDiv(p.getX(), 8) + "," + Math.floorDiv(p.getZ(), 8);
	}

	private static double usual(JsonObject best) {
		return (best.has("usual") ? best.get("usual") : best.get("total")).getAsDouble();
	}

	private static JsonObject best() {
		String door = door();
		return door == null || !bests().has(door) ? null : bests.getAsJsonObject(door);
	}

	/** Room and door -> the best run from there. */
	static JsonObject bests() {
		if (bests == null) {
			bests = new JsonObject();
			Path f = RouteTools.file("etherwarp-splits.json");
			try {
				if (Files.exists(f)) bests = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
			} catch (Exception e) {
				System.err.println("[Stray] etherwarp-splits.json could not be read, starting over: " + e);
			}
		}
		return bests;
	}

	private static Long split(JsonObject best, int point) {
		JsonObject points = best.getAsJsonObject("points");
		return points.has("" + point) ? points.get("" + point).getAsLong() : null;
	}

	private static boolean sameRoute(JsonObject best) {
		return best.get("route").getAsString().equals(route());
	}

	private static String route() {
		StringBuilder b = new StringBuilder();
		for (BlockPos p : EtherwarpAim.SAVED.getOrDefault(run, Set.of())) b.append(p.getX()).append(' ').append(p.getY()).append(' ').append(p.getZ()).append(';');
		return b.toString();
	}

	private static void save(long total) {
		String door = door();
		if (door == null) return;
		JsonObject points = new JsonObject(), o = new JsonObject();
		TIMES.forEach((point, ms) -> points.addProperty("" + point, ms));
		o.addProperty("total", total);
		o.addProperty("route", route());
		o.add("points", points);
		bests.add(door, o);
	}

	private static void write() {
		try {
			Files.writeString(RouteTools.file("etherwarp-splits.json"), bests.toString());
		} catch (Exception e) {
			EtherwarpAim.chat("\u00a7cCould not save your best time: " + e.getMessage());
		}
	}

	private static String seconds(long ms) {
		return String.format(Locale.ROOT, "%.2fs", ms / 1000.0);
	}

	private static String signed(long ms) {
		return String.format(Locale.ROOT, "%+.2fs", ms / 1000.0);
	}

	// ---- on screen

	static String shown() {
		return shown != null && clock.getAsLong() - shownAt < SHOW_MS ? shown : null;
	}

	/** A pill under the edit mode one. */
	public static void hud(GuiGraphicsExtractor g) {
		String rec = RouteTools.recordingText(), split = RouteTools.splits() ? shown() : null, now = rec != null ? rec : split != null ? split : WayOut.plan();
		Minecraft mc = Minecraft.getInstance();
		if (now == null || mc.player == null || mc.gui.hud.isHidden()) return;
		Component text = MenuFont.shadow(now);
		float w = mc.font.width(text) + 16f, x = (g.guiWidth() - w) * 0.5f, y = 26f;
		GuiDraw.roundedFine(g, x, y, w, 16f, 8f, 0xC00B0D13);
		GuiDraw.text(g, mc.font, text, x + 8f, Math.round(GuiDraw.middle(y, 16f)), rec != null ? 0xFFFF6B6B : split != null ? color : 0xFFEEF1F5, false);
	}
}
