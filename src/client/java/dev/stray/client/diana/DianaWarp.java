package dev.stray.client.diana;

import dev.stray.Edition;
import dev.stray.client.StrayClient;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.hud.StrayTitle;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * The hub warp closest to the burrow guess, ported from SBO's WaypointManager.getClosestWarp (SBO-Kotlin,
 * Apache-2.0; licence in licenses/sbo). A warp is only picked when it saves at least "Warp difference"
 * blocks over flying there, and (with "Don't warp if close") neither you nor the warp is within 60 blocks
 * of the guess. The warp key sends it; Auto warp (full edition) sends it as soon as the guess appears.
 */
public final class DianaWarp {
	/** Name, position, tie priority (lower wins) and the extra blocks it needs to be worth it. */
	public record Warp(String name, String label, Vec3 pos, int priority, int extraBlocks) {
	}

	public static final Warp HUB = new Warp("hub", "Hub", new Vec3(0.5, 77.0, -0.5), 0, 0);
	public static final Warp[] WARPS = {
		new Warp("castle", "Castle", new Vec3(-250.0, 130.0, 45.0), 1, 0),
		new Warp("wizard", "Wizard", new Vec3(44.5, 119.0, 93.5), 2, 0),
		new Warp("da", "Dark Auction", new Vec3(91.5, 75.0, 173.5), 3, 0),
		new Warp("stonks", "Stonks", new Vec3(-36.5, 70.0, -81.5), 4, 0),
		new Warp("taylor", "Taylor", new Vec3(29.5, 73.0, -41.5), 5, 0),
		new Warp("museum", "Museum", new Vec3(29.5, 72.0, 1.5), 6, 0),
		new Warp("crypt", "Crypt", new Vec3(-160.5, 62.0, -106.5), 7, 10),
	};
	private static final double CLOSE = 60.0;

	private static Warp warp;
	private static boolean keyHeld;
	private static long lastWarpAt;
	private static boolean autoPending;

	private DianaWarp() {
	}

	/** The warp for the current guess, or null. */
	public static String warpName() {
		return warp == null ? null : warp.name();
	}

	static void onNewGuess() {
		update();
		StrayConfig config = StrayConfig.get();
		if (warp != null && config.dianaWarpTitle) {
			StrayTitle.show("§d" + warp.label(), "§7Warp is closer to the burrow", 30 * 50);
		}
		autoPending = !Edition.LEGIT && config.dianaAutoWarp && warp != null;
	}

	static void tick(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		if (client.player == null || !config.diana || !config.dianaGuess) {
			warp = null;
			keyHeld = false;
			return;
		}
		if (client.player.tickCount % 5 == 0) {
			update();
		}
		boolean held = StrayClient.menuKeyHeld(config.dianaWarpKey);
		if (held && !keyHeld) {
			if (warp != null) {
				send(client);
			} else if (DianaGuess.guess() != null) {
				DianaGuess.tell("§7No warp is closer than flying to the guess.");
			}
		}
		keyHeld = held;
		if (autoPending && warp != null) {
			send(client);
		}
		autoPending = false;
	}

	private static void send(Minecraft client) {
		long now = System.currentTimeMillis();
		if (now - lastWarpAt < 500L || client.player == null || !DianaGuess.inHub()) {
			return;
		}
		lastWarpAt = now;
		client.player.connection.sendCommand("warp " + warp.name());
		warp = null;
	}

	private static void update() {
		BlockPos guess = DianaGuess.guess();
		Minecraft client = Minecraft.getInstance();
		if (guess == null || client.player == null || !DianaGuess.inHub()) {
			warp = null;
			return;
		}
		warp = finalWarp(Vec3.atCenterOf(guess), client.player.position());
	}

	/** Following the warp chain: after warping, a warp may still be closer; up to 10 steps. */
	private static Warp finalWarp(Vec3 target, Vec3 from) {
		Warp last = null;
		Vec3 at = from;
		for (int i = 0; i < 10; i++) {
			Warp next = closest(target, at);
			if (next == null || next == last) {
				return last;
			}
			last = next;
			at = next.pos();
		}
		return last;
	}

	private static Warp closest(Vec3 target, Vec3 player) {
		StrayConfig config = StrayConfig.get();
		Warp best = HUB;
		double bestDist = target.distanceTo(HUB.pos());
		for (Warp w : WARPS) {
			double d = target.distanceTo(w.pos());
			if (config.dianaWarps.contains(w.name()) && (d < bestDist || d == bestDist && w.priority() < best.priority())) {
				best = w;
				bestDist = d;
			}
		}
		double playerDist = target.distanceTo(player);
		boolean worthIt = playerDist > bestDist + config.dianaWarpDiff + best.extraBlocks();
		boolean far = !config.dianaWarpNotClose || playerDist > CLOSE && player.distanceTo(best.pos()) > CLOSE;
		return worthIt && far ? best : null;
	}
}
