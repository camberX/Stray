package dev.stray.client.mining.fx;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import dev.stray.client.render.HudLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ported from Kamie's GlassAddons (MIT, see assets/stray/mining_fx/LICENSE-GlassAddons.txt).
 *
 * Movable HUD box counting PRISTINE! procs by size (1x .. 5x+), gemstone blocks broken without a proc, Gemstone
 * Spread, all gemstones mined, and the coins the procs were worth. Counts are kept in the config so they survive restarts until you reset them.
 */
public final class ProcTracker {
	private static final int GOLD = 0xFFFFD700;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GRAY = 0xFFAAAAAA;
	private static final int[] TIER_COLORS = {0, 0xFFFFD700, 0xFF55FF55, 0xFF55FFFF, 0xFFD070FF, 0xFFFF70C0};
	private static final int SPREAD = 0xFF7FE0FF;
	private static final int PAD = 4;

	private static boolean dirty;
	private static int saveTicks;

	private ProcTracker() {}

	/** A proc happened (size 1..5, 5 = 5x or more). */
	public static void onProc(int mult, long coins) {
		FxConfig cfg = FxConfig.get();
		if (!cfg.trackerHud) return;
		FxStats.get().procCounts[Math.clamp(mult, 1, 5)]++;
		FxStats.get().procCoins += coins;
		dirty = true;
	}

	private static boolean isGem(BlockState state) {
		return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().contains("stained_glass");
	}

	/** Last block you were hitting, and when. */
	private static long targetPos = Long.MIN_VALUE;
	private static long targetAt;
	/** Last counted break (so one break isn't counted twice by both detection paths). */
	private static long countedPos = Long.MIN_VALUE;
	private static long countedAt;

	/** When you last hit or broke a gemstone yourself. */
	private static long minedGemAt;
	/** Hypixel's break sound arrives a moment later (your ping), when you may be on the next block already. */
	private static final long MINED_GEM_MS = 2000;

	static boolean minedGemLately() {
		return System.currentTimeMillis() - minedGemAt <= MINED_GEM_MS;
	}

	private static void count(BlockPos pos) {
		long now = System.currentTimeMillis();
		minedGemAt = now;
		if (pos.asLong() == countedPos && now - countedAt < 200) return; // both detection paths fire in the same tick
		countedPos = pos.asLong();
		countedAt = now;
		if (FxConfig.get().trackerHud) {
			FxStats.get().gemBreaks++;
			FxStats.get().spreadBreaks++;
		}
		spreadThisBreak = false;
		dirty = true;
		PristineFx.onBlockBroken(pos);
		// Spread gemstones the server removed just before yours.
		EARLY.remove(pos.asLong());
		EARLY.entrySet().removeIf(e -> {
			if (now - e.getValue() <= EARLY_MS && near(pos, BlockPos.of(e.getKey()))) spread(BlockPos.of(e.getKey()));
			return true;
		});
	}

	// Gemstone Spread: breaking a gemstone can break gemstones next to it too. Those just vanish together with yours,
	// close to it. They don't roll procs, so they have their own lines in the tracker.

	/** Your last break already had a spread gemstone. */
	private static boolean spreadThisBreak;
	/** Gemstones that vanished without you hitting them, and when: spread if yours breaks right after. */
	private static final java.util.Map<Long, Long> EARLY = new java.util.HashMap<>();
	private static final long EARLY_MS = 150;

	private static boolean near(BlockPos a, BlockPos b) {
		return a.distChessboard(b) <= 4;
	}

	private static void spread(BlockPos pos) {
		FxConfig cfg = FxConfig.get();
		if (cfg.trackerHud) {
			FxStats.get().spreadGems++;
			if (!spreadThisBreak) FxStats.get().spreadProcs++;
		}
		spreadThisBreak = true;
		dirty = true;
	}

	/** Gemstones that just disappeared (yours, Gemstone Spread, other players'): position -> when. */
	private static final java.util.Map<Long, Long> GONE = new java.util.HashMap<>();
	private static final long GONE_MS = 1000;

	private static void gone(BlockPos pos) {
		long now = System.currentTimeMillis();
		if (GONE.size() > 256) GONE.values().removeIf(t -> now - t > GONE_MS);
		GONE.put(pos.asLong(), now);
	}

	/** Is there a gemstone at this spot, or was there one a moment ago? (The sound can come before or after the break.) */
	static boolean gemAt(BlockPos pos) {
		Long at = GONE.get(pos.asLong());
		if (at != null && System.currentTimeMillis() - at <= GONE_MS) return true;
		Minecraft mc = Minecraft.getInstance();
		return mc.level != null && isGem(mc.level.getBlockState(pos));
	}

	/** You broke a block yourself (client side): gemstones (stained glass / panes) count toward "no proc". */
	public static void onBlockBroken(BlockPos pos, BlockState state) {
		if (!isGem(state)) return;
		gone(pos);
		count(pos);
	}

	/**
	 * A block changed. On servers that break blocks for you (like Hypixel's mining), the client never "breaks"
	 * anything itself: the gemstone you were hitting just turns into something else. Count that too.
	 */
	public static void onBlockChanged(BlockPos pos, BlockState oldState, BlockState newState) {
		if (!FxConfig.get().on() || oldState == null || !isGem(oldState) || isGem(newState)) return;
		long now = System.currentTimeMillis();
		Long before = GONE.get(pos.asLong());
		gone(pos);
		if (pos.asLong() == targetPos && now - targetAt <= 1500) {
			count(pos);
			return;
		}
		if (pos.asLong() == countedPos && now - countedAt < 1000) return; // your own break, seen again
		if (before != null && now - before < GONE_MS) return; // counted a moment ago
		if (countedPos != Long.MIN_VALUE && now - countedAt < 600 && near(BlockPos.of(countedPos), pos)) {
			spread(pos);
		} else {
			if (EARLY.size() > 256) EARLY.clear();
			EARLY.put(pos.asLong(), now);
		}
	}

	/** Remembers which block you're mining. */
	private static void trackTarget(Minecraft mc) {
		if (mc.options.keyAttack.isDown()
				&& mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult bhr
				&& bhr.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
			targetPos = bhr.getBlockPos().asLong();
			targetAt = System.currentTimeMillis();
			if (mc.level != null && isGem(mc.level.getBlockState(bhr.getBlockPos()))) minedGemAt = targetAt;
		}
	}

	public static int totalProcs() {
		int n = 0;
		for (int i = 1; i <= 5; i++) n += FxStats.get().procCounts[i];
		return n;
	}

	/** Gemstone blocks broken that didn't proc. */
	public static int noProcs() {
		return Math.max(0, FxStats.get().gemBreaks - totalProcs());
	}

	public static void reset() {
		FxConfig cfg = FxConfig.get();
		FxStats.get().procCounts = new int[6];
		FxStats.get().gemBreaks = 0;
		FxStats.get().procCoins = 0;
		FxStats.get().spreadGems = 0;
		FxStats.get().spreadProcs = 0;
		FxStats.get().spreadBreaks = 0;
		FxStats.save();
	}

	/** Every client tick: save new counts now and then (not on every block). */
	public static void tick() {
		trackTarget(Minecraft.getInstance());
		if (dirty && ++saveTicks >= 200) {
			saveTicks = 0;
			dirty = false;
			FxStats.save();
		}
	}

	// ---------------------------------------------------------------- drawing

	/** All gemstones you mined: your own breaks plus the ones Gemstone Spread broke. */
	public static int totalMined() {
		return FxStats.get().gemBreaks + FxStats.get().spreadGems;
	}

	/** " (3.2%)", or nothing without breaks. Two decimals for rare ones. */
	private static String percent(int n, int of) {
		if (of <= 0) return "";
		double p = 100.0 * n / of;
		return String.format(java.util.Locale.ROOT, n > 0 && p < 1 ? " (%.2f%%)" : " (%.1f%%)", p);
	}

	/** For tests: the box as text. */
	public static String text() {
		StringBuilder sb = new StringBuilder();
		for (Line l : lines(false)) sb.append(l.text()).append('|');
		return sb.toString();
	}

	private record Line(String text, int color) {}

	private static List<Line> lines(boolean sample) {
		FxConfig cfg = FxConfig.get();
		int[] c = sample ? new int[] {0, 31, 5, 2, 1, 0} : FxStats.get().procCounts;
		int procs = 0;
		for (int i = 1; i <= 5; i++) procs += c[i];
		int breaks = sample ? 300 : FxStats.get().gemBreaks;
		long coins = sample ? 1_234_560 : FxStats.get().procCoins;
		int none = Math.max(0, breaks - procs);
		int spreadGems = sample ? 74 : FxStats.get().spreadGems, spreadProcs = sample ? 51 : FxStats.get().spreadProcs;
		int spreadOf = sample ? breaks : FxStats.get().spreadBreaks;
		int of = Math.max(breaks, procs); // chance per gemstone you break

		List<Line> out = new ArrayList<>();
		out.add(new Line("Pristine Tracker", GOLD));
		out.add(new Line(String.format(java.util.Locale.ROOT, "Gems mined: %,d", breaks + spreadGems), WHITE));
		out.add(new Line("Procs: " + procs + percent(procs, of), WHITE));
		out.add(new Line("No proc: " + none + percent(none, of), GRAY));
		for (int i = 1; i <= 5; i++) {
			out.add(new Line((i == 5 ? "5x+" : i + "x") + ": " + c[i] + percent(c[i], of), TIER_COLORS[i]));
		}
		out.add(new Line("Spread: " + spreadProcs + percent(spreadProcs, spreadOf), SPREAD));
		out.add(new Line(String.format(java.util.Locale.ROOT, "Spread gems: +%,d", spreadGems), SPREAD));
		out.add(new Line("Coins: " + PristineFx.formatCoins(coins), GOLD));
		return out;
	}

	/** Box size in unscaled GUI pixels. */
	public static int[] size(boolean sample) {
		Font font = Minecraft.getInstance().font;
		int w = 0;
		List<Line> ls = lines(sample);
		for (Line l : ls) w = Math.max(w, font.width(l.text()));
		return new int[] {w + PAD * 2, ls.size() * (font.lineHeight + 1) + PAD * 2 - 1};
	}

	/** HUD callback. */
	public static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
		FxConfig cfg = FxConfig.get();
		Minecraft mc = Minecraft.getInstance();
		if (!cfg.trackerHud) return;
		if (HudLayout.editorOpen()) {
			boolean sample = FxStats.get().gemBreaks == 0 && totalProcs() == 0;
			HudLayout.apply(g, mc.font, HudLayout.Id.PROC_TRACKER, () -> draw(g, sample));
			return;
		}
		if (!cfg.on()) return;
		if (FxStats.get().gemBreaks == 0 && totalProcs() == 0 && !cfg.trackerAlways) return;
		HudLayout.apply(g, mc.font, HudLayout.Id.PROC_TRACKER, () -> draw(g, false));
	}

	public static void draw(GuiGraphicsExtractor g, boolean sample) {
		FxConfig cfg = FxConfig.get();
		Font font = Minecraft.getInstance().font;
		int[] s = size(sample);
		g.pose().pushMatrix();
		if (HudLayout.background(HudLayout.Id.PROC_TRACKER)) {
			g.fill(0, 0, s[0], s[1], 0x90000000);
			g.fill(0, 0, s[0], 1, 0xC0FFD700);
		}
		int y = PAD;
		for (Line l : lines(sample)) {
			g.text(font, l.text(), PAD, y, l.color(), true);
			y += font.lineHeight + 1;
		}
		g.pose().popMatrix();
	}
}
