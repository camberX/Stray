package dev.stray.client.dungeon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Picks the room to practice next: mostly the ones with the most time to gain, never one of the last few. */
public final class Roulette {
	private static final int POOL = 8, SKIP = 6;
	private static final double LIMIT = 15; // seconds; one run left standing must not win every spin
	private static final Deque<String> LAST = new ArrayDeque<>();
	static Random random = new Random();

	private record Pick(String room, double gain, double usual, double goal) {}

	private Roulette() {}

	/** A quick clean run, in seconds. Fitted to the best times of rooms run often. */
	static double goal(String room) {
		int warps = EtherwarpAim.SAVED.getOrDefault(room, Set.of()).size(), breaks = RouteTools.breaks().getOrDefault(room, Map.of()).size(), secrets = WaitPoints.all().getOrDefault(room, List.of()).size();
		return 0.3 + 0.35 * warps + 0.2 * breaks + 0.4 * secrets;
	}

	/** What a room takes this player: their own time, or the goal at the pace of the rooms they have times for. */
	static double seconds(String room) {
		double own = usual(room);
		return own > 0 ? Math.min(own, goal(room) * 6) : goal(room) * pace();
	}

	/** From the door it goes best from, or 0 when there is no time yet. */
	private static double usual(String room) {
		double least = 0;
		for (Map.Entry<String, JsonElement> e : Splits.bests().entrySet()) {
			if (!e.getKey().substring(0, e.getKey().lastIndexOf('@')).equals(room)) continue;
			JsonObject o = e.getValue().getAsJsonObject();
			double s = (o.has("usual") ? o.get("usual") : o.get("total")).getAsLong() / 1000.0;
			if (least == 0 || s < least) least = s;
		}
		return least;
	}

	private static double pace() {
		double[] all = EtherwarpAim.SAVED.keySet().stream().filter(r -> usual(r) > 0).mapToDouble(r -> usual(r) / goal(r)).sorted().toArray();
		return all.length < 5 ? 1.5 : Math.clamp(all[all.length / 2], 1, 3);
	}

	public static void spin() {
		EtherwarpAim.savedRooms(); // makes Stray load its own points first
		double pace = pace();
		List<Pick> all = new ArrayList<>();
		for (Map.Entry<String, Set<net.minecraft.core.BlockPos>> e : EtherwarpAim.SAVED.entrySet()) {
			String room = e.getKey();
			if (e.getValue().isEmpty() || room.startsWith("@") || LAST.contains(room) || WaitPoints.all().getOrDefault(room, List.of()).isEmpty()) continue;
			double goal = goal(room), usual = usual(room), gain = Math.min(LIMIT, (usual > 0 ? usual : goal * pace) - goal);
			if (gain > 0) all.add(new Pick(room, gain, usual, goal));
		}
		if (all.isEmpty()) {
			EtherwarpAim.chat("\u00a77No room to pick yet: save a route for one first.");
			return;
		}
		all.sort((a, b) -> Double.compare(b.gain, a.gain));
		List<Pick> pool = all.subList(0, Math.min(POOL, all.size()));
		double spin = random.nextDouble() * pool.stream().mapToDouble(Pick::gain).sum();
		Pick p = pool.get(pool.size() - 1);
		for (Pick each : pool) {
			spin -= each.gain;
			if (spin > 0) continue;
			p = each;
			break;
		}
		LAST.add(p.room);
		if (LAST.size() > SKIP) LAST.poll();
		EtherwarpAim.chat("\u00a7bRun \u00a7f" + p.room + "\u00a7b next. \u00a77" + (p.usual > 0 ? "You take about " + text(p.usual) + ", a clean run is about " + text(p.goal) + "." : "No time there yet, a clean run is about " + text(p.goal) + "."));
	}

	private static String text(double seconds) {
		return String.format(Locale.ROOT, "%.1fs", seconds);
	}
}
