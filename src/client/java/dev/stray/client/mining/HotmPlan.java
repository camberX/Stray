package dev.stray.client.mining;

import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.farming.PestCooldown;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mining.HotmOptimizer.Activity;
import dev.stray.client.mining.HotmOptimizer.Gem;
import dev.stray.client.mining.HotmOptimizer.Perk;
import dev.stray.client.mining.HotmOptimizer.Plan;
import dev.stray.client.mining.HotmOptimizer.Stats;
import dev.stray.client.mining.HotmOptimizer.Step;
import dev.stray.client.mixin.AbstractContainerScreenAccessor;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.ui.ContainerChrome;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * HotM optimizer (look only, it never clicks): writes the level to go for on the perks in the Heart
 * of the Mountain menu, worked out by {@link HotmOptimizer} for the picked activity. The tree is read
 * while it is scrolled through; what a reset would give back tells whether it was read right.
 */
public final class HotmPlan {
	private static final String TITLE = "Heart of the Mountain";
	private static final Perk[] PERKS = Perk.values();
	private static final Map<String, Perk> BY_NAME = new HashMap<>();
	private static final Pattern LEVEL = Pattern.compile("^Level ([\\d,]+)");
	private static final Pattern TIER = Pattern.compile("^Tier (\\d+)$");
	private static final Pattern TOKENS = Pattern.compile("^Token of the Mountain: ([\\d,]+)");
	private static final Pattern POWDER = Pattern.compile("^(Mithril|Gemstone|Glacite) Powder: ([\\d,]+)");
	private static final Pattern REFUND = Pattern.compile("^- ([\\d,]+) (Token|Mithril|Gemstone|Glacite)");
	private static final String[] STAT_NAMES = {"Mining Speed", "Mining Fortune", "Mining Spread", "Pristine", "Gemstone Fortune", "Ore Fortune", "Dwarven Metal Fortune"};
	/** The whole line is one stat: "Mining Speed: ⸕1,234" in the tab list, "⸕ Mining Speed 1,234" in a menu. */
	private static final Pattern STAT = Pattern.compile("^[^\\p{L}\\d]*(" + String.join("|", STAT_NAMES) + "):?[^\\p{L}\\d+%-]*([\\d,]+(?:\\.\\d+)?)$");
	private static final Pattern TOOL = Pattern.compile("\\b(DRILL|PICKAXE|GAUNTLET)\\b");
	/** Only until the real ones were read; the panel says so. */
	private static final double[] TYPICAL = {2000, 300, 0, 3, 0, 0, 0};
	private static final String[] MODES = {"Keep my tree", "Rebuild from scratch"};
	private static final int DONE = 0xFF4ADE80;
	private static final int WIDTH = 176;
	private static final int MIN_WIDTH = 120;
	private static final int PAD = 6;
	private static final int STEPS = 12;
	private static final ExecutorService POOL = Executors.newSingleThreadExecutor(run -> {
		Thread thread = new Thread(run, "Stray HotM optimizer");
		thread.setDaemon(true);
		return thread;
	});

	static {
		for (Perk perk : PERKS) {
			BY_NAME.put(key(perk.title), perk);
		}
	}

	private HotmPlan() {
	}

	private static String key(String name) {
		return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
	}

	public static boolean handles(AbstractContainerScreen<?> screen) {
		return StrayConfig.get().hotmOptimizer && SkyblockLocation.inSkyblock && screen != null
			&& Text.strip(screen.getTitle().getString()).trim().equals(TITLE);
	}

	// ------------------------------------------------------------------ the tree

	/** Level of each perk, 0 for a locked one, -1 for one not seen yet. */
	private static final int[] levels = new int[PERKS.length];
	private static final boolean[] off = new boolean[PERKS.length];
	/** Per tier: 0 not seen, 1 unlocked, 2 locked. */
	private static final int[] tiers = new int[12];
	private static final Map<Perk, Slot> onPage = new HashMap<>();
	private static int core = -1;
	private static final long[] powder = new long[3];
	private static int tokensLeft = -1;
	/** Tokens, then the three powders a reset gives back; null when the menu doesn't say. */
	private static long[] refund;
	/** A difference to Hypixel's own totals that stayed after reading everything again. */
	private static long[] accepted;
	private static boolean reread;
	private static long wrongSince;
	private static long drawnAt;

	static {
		forget();
	}

	private static void forget() {
		Arrays.fill(levels, -1);
		Arrays.fill(off, false);
		Arrays.fill(tiers, 0);
		onPage.clear();
		core = -1;
		tokensLeft = -1;
		refund = null;
		accepted = null;
		reread = false;
		wrongSince = 0L;
		plan = null;
		started = null;
		job++;
	}

	private static List<String> lore(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		List<String> lines = new ArrayList<>();
		if (lore != null) {
			for (Component line : lore.lines()) {
				lines.add(Text.strip(line.getString()).trim());
			}
		}
		return lines;
	}

	private static long number(String text) {
		return Long.parseLong(text.replace(",", ""));
	}

	private static int powderOf(String name) {
		return name.equals("Mithril") ? HotmOptimizer.MITHRIL : name.equals("Gemstone") ? HotmOptimizer.GEMSTONE : HotmOptimizer.GLACITE;
	}

	private static void readPage(AbstractContainerMenu menu) {
		onPage.clear();
		int end = Math.max(0, menu.slots.size() - 36);
		for (int i = 0; i < end; i++) {
			Slot slot = menu.slots.get(i);
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) {
				continue;
			}
			String name = Text.strip(stack.getHoverName().getString()).trim();
			Perk perk = BY_NAME.get(key(name));
			if (perk != null) {
				readPerk(perk, slot, stack);
				continue;
			}
			Matcher tier = TIER.matcher(name);
			if (tier.find()) {
				int at = Integer.parseInt(tier.group(1));
				if (at >= 1 && at < tiers.length) {
					tiers[at] = lore(stack).stream().anyMatch(line -> line.startsWith("You have unlocked this tier") || line.equals("UNLOCKED")) ? 1 : 2;
				}
			} else if (name.equals("Core of the Mountain")) {
				core = locked(stack, lore(stack)) ? 0 : Math.clamp(level(lore(stack)), 0, 10);
			} else if (name.equals(TITLE)) {
				readTotals(lore(stack));
			} else if (name.equals("Reset Heart of the Mountain")) {
				readRefund(lore(stack));
			}
		}
	}

	private static int level(List<String> lore) {
		for (String line : lore) {
			Matcher m = LEVEL.matcher(line);
			if (m.find()) {
				return (int) number(m.group(1));
			}
		}
		return 1;
	}

	/** Hypixel shows a locked perk as coal, with "Level 1/50" all the same. */
	private static boolean locked(ItemStack stack, List<String> lore) {
		return stack.is(Items.COAL) || stack.is(Items.COAL_BLOCK) || lore.contains("Click to unlock!") || lore.stream().anyMatch(line -> line.startsWith("Requires "));
	}

	private static void readPerk(Perk perk, Slot slot, ItemStack stack) {
		List<String> lore = lore(stack);
		if (lore.isEmpty()) {
			return;
		}
		int at = perk.ordinal();
		levels[at] = locked(stack, lore) ? 0 : Math.clamp(level(lore), 1, perk.max);
		off[at] = levels[at] > 0 && perk.powder >= 0 && lore.contains("DISABLED");
		onPage.put(perk, slot);
	}

	private static void readTotals(List<String> lore) {
		boolean found = false;
		long[] have = new long[3];
		for (String line : lore) {
			Matcher m = TOKENS.matcher(line);
			if (m.find()) {
				tokensLeft = (int) number(m.group(1));
				found = true;
			}
			m = POWDER.matcher(line);
			if (m.find()) {
				have[powderOf(m.group(1))] = number(m.group(2));
			}
		}
		if (found) {
			System.arraycopy(have, 0, powder, 0, 3);
		}
	}

	private static void readRefund(List<String> lore) {
		long[] back = new long[4];
		boolean found = false;
		for (String line : lore) {
			Matcher m = REFUND.matcher(line);
			if (m.find()) {
				back[m.group(2).equals("Token") ? 0 : 1 + powderOf(m.group(2))] = number(m.group(1));
				found = true;
			}
		}
		refund = found ? back : null;
	}

	private static int hotm() {
		int most = 0;
		for (int tier = 1; tier < tiers.length; tier++) {
			most = tiers[tier] == 1 ? tier : most;
		}
		return Math.min(10, most);
	}

	/** Every perk that could be unlocked was seen, and how far the tree goes. */
	private static boolean complete() {
		int hotm = hotm();
		if (hotm == 0 || hotm < 10 && tiers[hotm + 1] == 0 || tokensLeft < 0 || hotm >= 5 && core < 0) {
			return false;
		}
		for (Perk perk : PERKS) {
			if (perk.tier <= hotm && levels[perk.ordinal()] < 0) {
				return false;
			}
		}
		return true;
	}

	private static long[] spentPowder() {
		long[] out = new long[3];
		for (Perk perk : PERKS) {
			if (perk.powder >= 0 && levels[perk.ordinal()] > 0) {
				out[perk.powder] += perk.cost(0, levels[perk.ordinal()]);
			}
		}
		return out;
	}

	/** What was read against what Hypixel says is in the tree; all 0 when it fits. */
	private static long[] difference() {
		long[] out = new long[5];
		long unlocked = Arrays.stream(levels).filter(level -> level > 0).count();
		if (refund != null) {
			long[] spent = spentPowder();
			out[0] = refund[0] - unlocked;
			for (int i = 0; i < 3; i++) {
				out[1 + i] = refund[1 + i] - spent[i];
			}
		}
		out[4] = tokensLeft + unlocked - HotmOptimizer.tokens(hotm(), Math.max(0, core));
		return out;
	}

	private static boolean fits(long[] difference) {
		return Arrays.stream(difference).allMatch(value -> value == 0L);
	}

	/** Drops the pages out of sight when the totals don't fit: another saved tree, or an old reading. */
	private static void check(long now) {
		if (!complete()) {
			wrongSince = 0L;
			return;
		}
		long[] difference = difference();
		if (fits(difference)) {
			accepted = null;
			reread = false;
			wrongSince = 0L;
			return;
		}
		if (Arrays.equals(difference, accepted)) {
			return;
		}
		if (wrongSince == 0L) {
			wrongSince = now; // the items of one click arrive one after the other
			return;
		}
		if (now - wrongSince < 700L) {
			return;
		}
		wrongSince = 0L;
		if (reread) {
			accepted = difference;
			reread = false;
			return;
		}
		reread = true;
		for (Perk perk : PERKS) {
			if (!onPage.containsKey(perk)) {
				levels[perk.ordinal()] = -1;
			}
		}
	}

	// ------------------------------------------------------------------ the stats

	/** Read with a mining tool in hand, the tree included; -1 for one not seen. */
	private static final double[] shown = {-1, -1, -1, -1, -1, -1, -1};
	private static final boolean[] fresh = new boolean[STAT_NAMES.length];

	public static void tick(Minecraft client) {
		if (!StrayConfig.get().hotmOptimizer || client.player == null || !SkyblockLocation.inSkyblock || client.player.tickCount % 20 != 0
			|| !miningTool(client.player.getMainHandItem())) {
			return;
		}
		PestCooldown.tabLines(client).forEach(HotmPlan::readStat);
		if (client.gui.screen() instanceof AbstractContainerScreen<?> screen) {
			String title = Text.strip(screen.getTitle().getString());
			if (title.contains("Stats") || title.contains("SkyBlock Menu")) {
				for (int i = 0; i < screen.getMenu().slots.size() - 36; i++) {
					ItemStack stack = screen.getMenu().slots.get(i).getItem();
					if (!stack.isEmpty()) {
						readStat(Text.strip(stack.getHoverName().getString()).trim());
						lore(stack).forEach(HotmPlan::readStat);
					}
				}
			}
		}
	}

	private static boolean miningTool(ItemStack stack) {
		List<String> lore = stack.isEmpty() ? List.of() : lore(stack);
		// The rarity line: "LEGENDARY DRILL".
		return lore.stream().anyMatch(line -> line.equals(line.toUpperCase(Locale.ROOT)) && TOOL.matcher(line).find());
	}

	private static void readStat(String line) {
		Matcher m = STAT.matcher(line);
		if (!m.matches()) {
			return;
		}
		int at = Arrays.asList(STAT_NAMES).indexOf(m.group(1));
		double value = Double.parseDouble(m.group(2).replace(",", ""));
		if (value != shown[at]) {
			shown[at] = value;
			fresh[at] = true;
		}
	}

	private static int on(Perk perk) {
		return off[perk.ordinal()] ? 0 : Math.max(0, levels[perk.ordinal()]);
	}

	/** What the tree adds to each stat. */
	private static double[] fromTree() {
		int lover = on(Perk.GEM_LOVER);
		return new double[] {
			20d * on(Perk.MINING_SPEED) + 40d * on(Perk.SPEEDY_MINEMAN),
			2d * on(Perk.MINING_FORTUNE) + 3d * on(Perk.FORTUNATE_MINEMAN),
			3d * on(Perk.EFFICIENT_MINER),
			0.1d * on(Perk.MINING_MASTER),
			lover > 0 ? 20d + 4d * lover : 0d,
			5d * on(Perk.OLD_SCHOOL),
			5d * on(Perk.METAL_HEAD)
		};
	}

	/** Takes the tree out of the stats read last. The saved ones stay until Hypixel shows a new number. */
	private static void settleStats() {
		StrayConfig config = StrayConfig.get();
		double[] tree = fromTree();
		boolean changed = false;
		for (int i = 0; i < shown.length; i++) {
			if (fresh[i]) {
				fresh[i] = false;
				double base = Math.max(0d, Math.round((shown[i] - tree[i]) * 10d) / 10d);
				changed |= config.hotmStats[i] != base;
				config.hotmStats[i] = base;
			}
		}
		if (changed) {
			config.save();
		}
	}

	private static double[] stats() {
		double[] out = StrayConfig.get().hotmStats.clone();
		for (int i = 0; i < out.length; i++) {
			out[i] = out[i] < 0d ? TYPICAL[i] : out[i];
		}
		return out;
	}

	// ------------------------------------------------------------------ the plan

	/** What a plan was worked out for. */
	private record Start(Activity activity, Gem gem, boolean rebuild, int hotm, int core, double[] stats, int[] levels) {
		private boolean still(Start now) {
			if (activity != now.activity || gem != now.gem || rebuild != now.rebuild || hotm != now.hotm || core != now.core) {
				return false;
			}
			for (int i = 0; i < stats.length; i++) {
				// A little up and down (a buff, a pet level) doesn't change the plan under the mouse.
				if (Math.abs(stats[i] - now.stats[i]) > 1d + stats[i] * 0.02d) {
					return false;
				}
			}
			return true;
		}
	}

	private record Result(Start start, Plan plan, List<Perk> turnOn) {
	}

	private static volatile Result plan;
	private static volatile boolean failed;
	private static Start started;
	private static volatile int job;

	private static <E extends Enum<E>> E pick(E[] values, String name) {
		for (E value : values) {
			if (value.name().equals(name)) {
				return value;
			}
		}
		return values[0];
	}

	private static Activity activity() {
		return pick(Activity.values(), StrayConfig.get().hotmPlanActivity);
	}

	private static Gem gem() {
		return pick(Gem.values(), StrayConfig.get().hotmPlanGem);
	}

	private static boolean onTheWay(Result result) {
		for (int i = 0; i < levels.length; i++) {
			int now = Math.max(0, levels[i]);
			int from = result.start.levels[i];
			int to = result.plan.levels()[i];
			// A reset puts everything back to 0 on the way to a new tree.
			if (now != from && (now > to || now < from && !result.start.rebuild)) {
				return false;
			}
		}
		return true;
	}

	private static void update() {
		settleStats();
		Start now = new Start(activity(), activity() == Activity.GEMSTONES ? gem() : Gem.RUBY, StrayConfig.get().hotmPlanRebuild,
			hotm(), Math.max(0, core), stats(), Arrays.stream(levels).map(level -> Math.max(0, level)).toArray());
		Result result = plan;
		if (started != null && started.still(now) && (result == null || onTheWay(result))) {
			return;
		}
		started = now;
		plan = null;
		failed = false;
		int mine = ++job;
		long[] spend = powder.clone();
		if (now.rebuild) {
			long[] back = spentPowder();
			for (int i = 0; i < 3; i++) {
				spend[i] += back[i];
			}
		}
		List<Perk> disabled = Arrays.stream(PERKS).filter(perk -> off[perk.ordinal()]).toList();
		double[] s = now.stats;
		HotmOptimizer.Input input = new HotmOptimizer.Input(now.activity, now.gem, new Stats(s[0], s[1], s[2], s[3], s[4], s[5], s[6]),
			now.hotm, now.core, now.levels.clone(), spend, now.rebuild);
		POOL.execute(() -> {
			if (mine != job) {
				return; // something else was picked meanwhile
			}
			try {
				Plan solved = HotmOptimizer.solve(input);
				Result done = new Result(now, solved, disabled.stream().filter(perk -> solved.levels()[perk.ordinal()] > 0 && HotmOptimizer.helps(input, perk)).toList());
				Minecraft.getInstance().execute(() -> {
					if (mine == job) {
						plan = done;
					}
				});
			} catch (RuntimeException e) {
				Stray.LOGGER.error("HotM optimizer failed", e);
				failed = mine == job;
			}
		});
	}

	// ------------------------------------------------------------------ drawing

	private record Hit(float x, float y, float w, float h, Runnable run) {
		private boolean at(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private record Line(String text, String right, int color) {
		private Line(String text, int color) {
			this(text, null, color);
		}
	}

	private static final List<Hit> hits = new ArrayList<>();
	/** The open dropdown: 0 none, 1 activity, 2 gemstone, 3 mode. */
	private static int open;
	private static int x, y, w, h;
	private static boolean pressed;

	public static void extract(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		w = 0;
		if (!handles(screen)) {
			open = 0;
			return;
		}
		long time = System.currentTimeMillis();
		if (time - drawnAt > 3000L) {
			plan = null; // opened again: with the powder there is now
			started = null;
		}
		drawnAt = time;
		readPage(screen.getMenu());
		check(time);
		boolean ready = complete();
		if (ready && wrongSince == 0L) {
			update();
		}
		Theme.refresh();
		Font font = Minecraft.getInstance().font;
		Result result = ready ? plan : null;
		if (result != null) {
			marks(screen, graphics, font, result);
		}
		panel(screen, graphics, font, result, ready, mouseX, mouseY);
	}

	private static int target(Result result, Perk perk) {
		int to = result.plan.levels()[perk.ordinal()];
		return result.start.rebuild || to > result.start.levels[perk.ordinal()] ? to : 0;
	}

	/** The perk to level now: the first step that isn't done. */
	private static Perk next(Result result) {
		for (Step step : result.plan.steps()) {
			if (Math.max(0, levels[step.perk().ordinal()]) < step.to()) {
				return step.perk();
			}
		}
		return null;
	}

	private static void marks(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, Font font, Result result) {
		AbstractContainerScreenAccessor box = (AbstractContainerScreenAccessor) screen;
		Perk next = next(result);
		onPage.forEach((perk, slot) -> {
			int to = target(result, perk);
			if (to <= 0) {
				return;
			}
			boolean done = levels[perk.ordinal()] == to;
			int color = done ? DONE : Theme.ACCENT;
			float sx = box.stray$leftPos() + slot.x;
			float sy = box.stray$topPos() + slot.y;
			GuiDraw.fill(graphics, sx, sy, 16, 16, 0xA0000000);
			if (perk == next) {
				GuiDraw.fill(graphics, sx, sy, 16, 16, (color & 0xFFFFFF) | 0x50000000);
			}
			GuiDraw.fill(graphics, sx - 1, sy - 1, 18, 1, color);
			GuiDraw.fill(graphics, sx - 1, sy + 16, 18, 1, color);
			GuiDraw.fill(graphics, sx - 1, sy, 1, 16, color);
			GuiDraw.fill(graphics, sx + 16, sy, 1, 16, color);
			String text = String.valueOf(to);
			float scale = text.length() > 2 ? 0.85f : 1f;
			GuiDraw.text(graphics, font, text, sx + 8.5f - font.width(text) * scale / 2f, sy + 8.5f - 4f * scale, scale, done ? DONE : 0xFFFFFFFF, true);
		});
	}

	private static String amount(long value) {
		return value >= 10_000_000L ? String.format(Locale.ROOT, "%.1fM", value / 1e6) : String.format(Locale.ROOT, "%,d", value);
	}

	private static String percent(double gain) {
		return String.format(Locale.ROOT, "+%.1f%%", gain * 100d);
	}

	private static List<Line> lines(Result result, boolean ready) {
		List<Line> out = new ArrayList<>();
		if (!ready) {
			out.add(new Line("Scroll through the whole tree once", Theme.TEXT));
			out.add(new Line(Arrays.stream(levels).filter(level -> level >= 0).count() + " perks read so far", Theme.MUTED));
			return out;
		}
		if (failed) {
			out.add(new Line("Couldn't work this one out", Theme.WARN));
			return out;
		}
		if (result == null) {
			out.add(new Line("Calculating...", Theme.MUTED));
			return out;
		}
		Plan best = result.plan;
		boolean reset = false;
		for (int i = 0; i < levels.length; i++) {
			reset |= levels[i] > best.levels()[i];
		}
		if (best.steps().isEmpty()) {
			out.add(new Line("Nothing worth buying right now", Theme.TEXT));
		} else {
			out.add(new Line("More " + result.start.activity.unit, percent(best.gain()), DONE));
			if (result.start.rebuild && reset) {
				out.add(new Line("Reset your tree first", Theme.WARN));
			}
			if (best.core() > 0) {
				out.add(new Line("Better first: Core " + best.core() + " (no refund)", percent(best.coreGain()), Theme.WARN));
			}
			Perk next = next(result);
			int row = 0;
			for (Step step : best.steps()) {
				if (Math.max(0, levels[step.perk().ordinal()]) >= step.to()) {
					continue;
				}
				if (row++ == STEPS) {
					out.add(new Line("+" + best.steps().stream().filter(left -> Math.max(0, levels[left.perk().ordinal()]) < left.to()).skip(STEPS).count() + " more, see the tree", Theme.MUTED));
					break;
				}
				out.add(new Line(step.perk().title, step.perk().max == 1 ? "unlock" : "to " + step.to(), step.perk() == next ? Theme.ACCENT : Theme.TEXT));
			}
			if (row == 0 && !(result.start.rebuild && reset)) {
				out.add(new Line("All done", DONE));
			}
		}
		if (best.ability() != null) {
			out.add(new Line("Use " + best.ability().title, Theme.MUTED));
		}
		for (Perk perk : result.turnOn) {
			if (off[perk.ordinal()]) {
				out.add(new Line("Turn on " + perk.title, Theme.WARN));
			}
		}
		if (best.save() != null) {
			out.add(new Line("Save for " + best.save().perk().title + " " + best.save().to(), amount(best.save().cost()), Theme.MUTED));
		}
		Activity what = result.start.activity;
		if ((what == Activity.DWARVEN_COMMISSIONS || what == Activity.GLACITE_COMMISSIONS) && result.start.hotm >= 5 && result.start.core < 3) {
			out.add(new Line("Core 3 gives a 4th commission", Theme.MUTED));
		}
		if (accepted != null) {
			out.add(new Line("Doesn't match Hypixel's totals", Theme.WARN));
		}
		double[] saved = StrayConfig.get().hotmStats;
		double[] tree = fromTree();
		if (saved[0] < 0d || saved[1] < 0d) {
			out.add(new Line("Guessed stats: hold your drill", Theme.WARN));
			out.add(new Line("and open your SkyBlock stats", Theme.WARN));
		} else {
			out.add(new Line(String.format(Locale.ROOT, "%,.0f speed, %,.0f fortune", saved[0] + tree[0], saved[1] + tree[1]), Theme.MUTED));
		}
		return out;
	}

	private static void panel(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, Font font, Result result, boolean ready, int mouseX, int mouseY) {
		AbstractContainerScreenAccessor box = (AbstractContainerScreenAccessor) screen;
		int margin = ContainerChrome.margin(screen);
		int right = box.stray$leftPos() + box.stray$imageWidth() + margin + 4;
		int room = screen.width - right - 4;
		int leftRoom = box.stray$leftPos() - margin - 8;
		boolean left = leftRoom >= MIN_WIDTH && (HotmPresets.handles(screen) ? HotmPresets.onRight(screen) : room < MIN_WIDTH);
		if (room < MIN_WIDTH && !left) {
			return; // no space beside the menu at this GUI scale: only the numbers
		}
		w = Math.min(WIDTH, left ? leftRoom : room);
		x = left ? box.stray$leftPos() - margin - 4 - w : right;
		boolean gems = activity() == Activity.GEMSTONES;
		List<Line> lines = lines(result, ready);
		h = 18 + (gems ? 3 : 2) * 16 + 3 + lines.size() * 10 + 4;
		y = Math.max(4, Math.min(box.stray$topPos(), screen.height - h - 4));
		hits.clear();
		GuiDraw.panel(graphics, x, y, w, h, 5, Theme.HUD_WINDOW, Theme.HUD_LINE, Theme.ACCENT);
		GuiDraw.small(graphics, font, "HotM optimizer", x + PAD, y + 5, Theme.ACCENT);
		int inner = w - PAD * 2;
		int at = y + 18;
		int first = at;
		field(graphics, font, at, inner, activity().title, 1, mouseX, mouseY);
		at += 16;
		int second = at;
		if (gems) {
			field(graphics, font, at, inner, gem().title, 2, mouseX, mouseY);
			at += 16;
		}
		int third = at;
		StrayConfig config = StrayConfig.get();
		field(graphics, font, at, inner, MODES[config.hotmPlanRebuild ? 1 : 0], 3, mouseX, mouseY);
		at += 19;
		for (Line line : lines) {
			int end = line.right == null ? 0 : GuiDraw.smallWidth(font, line.right) + 4;
			GuiDraw.small(graphics, font, dev.stray.client.menu.ContainerValue.fit(font, line.text, inner - end), x + PAD, at, line.color);
			if (line.right != null) {
				GuiDraw.small(graphics, font, line.right, x + PAD + inner - end + 4, at, line.color);
			}
			at += 10;
		}
		if (open == 1) {
			menu(graphics, font, first + 14, inner, Arrays.stream(Activity.values()).map(a -> a.title).toArray(String[]::new), activity().ordinal(), mouseX, mouseY,
				i -> config.hotmPlanActivity = Activity.values()[i].name());
		} else if (open == 2 && gems) {
			menu(graphics, font, second + 14, inner, Arrays.stream(Gem.values()).map(g -> g.title).toArray(String[]::new), gem().ordinal(), mouseX, mouseY,
				i -> config.hotmPlanGem = Gem.values()[i].name());
		} else if (open == 3) {
			menu(graphics, font, third + 14, inner, MODES, config.hotmPlanRebuild ? 1 : 0, mouseX, mouseY, i -> config.hotmPlanRebuild = i == 1);
		}
	}

	private static void field(GuiGraphicsExtractor graphics, Font font, int fieldY, int width, String text, int id, int mouseX, int mouseY) {
		int fieldX = x + PAD;
		boolean over = GuiDraw.hovered(mouseX, mouseY, fieldX, fieldY, width, 13);
		GuiDraw.panel(graphics, fieldX, fieldY, width, 13, 3, over ? Theme.HUD_CARD_HOVER : Theme.HUD_CARD, open == id ? Theme.ACCENT : Theme.HUD_LINE);
		GuiDraw.small(graphics, font, dev.stray.client.menu.ContainerValue.fit(font, text, width - 18), fieldX + 5, fieldY + 3, Theme.TEXT);
		float cx = fieldX + width - 8;
		float cy = fieldY + 6;
		GuiDraw.polyline(graphics, new float[]{cx - 2.5f, cy - 1, cx, cy + 1.5f, cx + 2.5f, cy - 1}, 3, 1, Theme.MUTED);
		hits.add(new Hit(fieldX, fieldY, width, 13, () -> open = open == id ? 0 : id));
	}

	private static void menu(GuiGraphicsExtractor graphics, Font font, int menuY, int width, String[] names, int selected, int mouseX, int mouseY, IntConsumer pick) {
		int menuX = x + PAD;
		int height = names.length * 12 + 4;
		h = Math.max(h, menuY + height - y); // clicks on it belong to the panel
		GuiDraw.panel(graphics, menuX, menuY, width, height, 3, Theme.WINDOW_SOLID | 0xFF000000, Theme.ACCENT);
		List<Hit> items = new ArrayList<>();
		for (int i = 0; i < names.length; i++) {
			int index = i;
			int itemY = menuY + 2 + i * 12;
			boolean over = GuiDraw.hovered(mouseX, mouseY, menuX, itemY, width, 12);
			GuiDraw.small(graphics, font, dev.stray.client.menu.ContainerValue.fit(font, names[i], width - 10), menuX + 5, itemY + 3, i == selected ? Theme.ACCENT : over ? Theme.TEXT : Theme.MUTED);
			items.add(new Hit(menuX, itemY, width, 12, () -> {
				pick.accept(index);
				StrayConfig.get().save();
				open = 0;
			}));
		}
		hits.addAll(0, items); // on top of what it covers
	}

	// ------------------------------------------------------------------ mouse

	/** The panel lies outside the menu: a click that isn't taken here would throw the held item. */
	public static boolean mouseClicked(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
		pressed = w > 0 && handles(screen) && event.x() >= x && event.x() < x + w && event.y() >= y && event.y() < y + h;
		if (pressed && MouseButtons.left(event)) {
			for (Hit hit : List.copyOf(hits)) {
				if (hit.at(event.x(), event.y())) {
					hit.run.run();
					return true;
				}
			}
			open = 0;
		}
		return pressed;
	}

	public static boolean mouseReleased() {
		boolean ours = pressed;
		pressed = false;
		return ours;
	}
}
