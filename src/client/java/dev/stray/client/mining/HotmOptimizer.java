package dev.stray.client.mining;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * Works out which Heart of the Mountain perks to level for one activity with the powder and tokens
 * at hand. Costs, effects, block strengths, ticks and commission amounts are the ones on the
 * Hypixel SkyBlock Wiki (SkyBlock 0.28). Plain arithmetic without any game classes; {@link #solve}
 * takes a moment, so call it off the game thread.
 */
public final class HotmOptimizer {
	public static final int MITHRIL = 0;
	public static final int GEMSTONE = 1;
	public static final int GLACITE = 2;

	/** Tier and column are the place in the tree; one level up costs {@code floor((next + pad) ^ power)}. */
	public enum Perk {
		MINING_SPEED("Mining Speed", 1, 3, 50, MITHRIL, 1, 3),
		MINING_SPEED_BOOST("Mining Speed Boost", 2, 1),
		PRECISION_MINING("Precision Mining", 2, 2),
		MINING_FORTUNE("Mining Fortune", 2, 3, 50, MITHRIL, 1, 3.05),
		TITANIUM_INSANIUM("Titanium Insanium", 2, 4, 50, MITHRIL, 1, 3.1),
		PICKOBULUS("Pickobulus", 2, 5),
		LUCK_OF_THE_CAVE("Luck of the Cave", 3, 1, 45, MITHRIL, 1, 3.07),
		EFFICIENT_MINER("Efficient Miner", 3, 3, 100, MITHRIL, 1, 2.6),
		QUICK_FORGE("Quick Forge", 3, 5, 20, MITHRIL, 1, 3.2),
		SKY_MALL("Sky Mall", 4, 0),
		OLD_SCHOOL("Old-School", 4, 1, 20, GEMSTONE, 1, 4),
		PROFESSIONAL("Professional", 4, 2, 140, GEMSTONE, 1, 2.3),
		MOLE("Mole", 4, 3, 200, GEMSTONE, 1, 2.17883),
		GEM_LOVER("Gem Lover", 4, 4, 20, GEMSTONE, 1, 4),
		SEASONED_MINEMAN("Seasoned Mineman", 4, 5, 100, GEMSTONE, 1, 2.3),
		FRONT_LOADED("Front Loaded", 4, 6),
		DAILY_GRIND("Daily Grind", 5, 1),
		DAILY_POWDER("Daily Powder", 5, 5),
		TUNNEL_VISION("Tunnel Vision", 6, 0),
		BLOCKHEAD("Blockhead", 6, 1, 20, GEMSTONE, 1, 4),
		SUBTERRANEAN_FISHER("Subterranean Fisher", 6, 2, 40, GEMSTONE, 1, 3.07),
		KEEP_IT_COOL("Keep It Cool", 6, 3, 50, GEMSTONE, 1, 3.07),
		LONESOME_MINER("Lonesome Miner", 6, 4, 45, GEMSTONE, 1, 3.07),
		GREAT_EXPLORER("Great Explorer", 6, 5, 20, GEMSTONE, 1, 4),
		MANIAC_MINER("Maniac Miner", 6, 6),
		SPEEDY_MINEMAN("Speedy Mineman", 7, 1, 50, GEMSTONE, 1, 3.2),
		POWDER_BUFF("Powder Buff", 7, 3, 50, GEMSTONE, 1, 3.2),
		FORTUNATE_MINEMAN("Fortunate Mineman", 7, 5, 50, GEMSTONE, 1, 3.2),
		MINERS_BLESSING("Miner's Blessing", 8, 0),
		NO_STONE_UNTURNED("No Stone Unturned", 8, 1, 50, GLACITE, 1, 3.05),
		STRONG_ARM("Strong Arm", 8, 2, 100, GLACITE, 1, 2.3),
		STEADY_HAND("Steady Hand", 8, 3, 100, GLACITE, 1, 2.6),
		WARM_HEART("Warm Heart", 8, 4, 50, GLACITE, 1, 3.1),
		SURVEYOR("Surveyor", 8, 5, 20, GLACITE, 1, 4),
		MINESHAFT_MAYHEM("Mineshaft Mayhem", 8, 6),
		METAL_HEAD("Metal Head", 9, 1, 20, GLACITE, 1, 4),
		RAGS_TO_RICHES("Rags to Riches", 9, 3, 50, GLACITE, 1, 3.05),
		EAGER_ADVENTURER("Eager Adventurer", 9, 5, 100, GLACITE, 1, 2.3),
		GEMSTONE_INFUSION("Gemstone Infusion", 10, 0),
		CRYSTALLINE("Crystalline", 10, 1, 50, GLACITE, 1, 3.3),
		GIFTS_FROM_THE_DEPARTED("Gifts from the Departed", 10, 2, 100, GLACITE, 1, 2.45),
		MINING_MASTER("Mining Master", 10, 3, 10, GLACITE, 7, 5),
		DEAD_MANS_CHEST("Dead Man's Chest", 10, 4, 50, GLACITE, 1, 3.2),
		VANGUARD_SEEKER("Vanguard Seeker", 10, 5, 50, GLACITE, 1, 3.1),
		SHEER_FORCE("Sheer Force", 10, 6);

		public final String title;
		public final int tier;
		public final int column;
		public final int max;
		/** Which powder it takes, or -1 for a perk without levels. */
		public final int powder;
		/** Powder for level 1 up to each level. */
		private final long[] total;

		Perk(String title, int tier, int column) {
			this(title, tier, column, 1, -1, 0, 0);
		}

		Perk(String title, int tier, int column, int max, int powder, int pad, double power) {
			this.title = title;
			this.tier = tier;
			this.column = column;
			this.max = max;
			this.powder = powder;
			total = new long[max + 1];
			for (int next = 2; next <= max; next++) {
				total[next] = total[next - 1] + (long) Math.floor(Math.pow(next + pad, power) + 1e-6);
			}
		}

		/** Powder to go from one level to another; unlocking (level 1) takes a token and no powder. */
		public long cost(int from, int to) {
			return total[Math.max(1, to)] - total[Math.max(1, from)];
		}
	}

	private static final Perk[] PERKS = Perk.values();
	private static final int COUNT = PERKS.length;
	private static final int[][] NEXT_TO = new int[COUNT][];

	static {
		for (Perk a : PERKS) {
			NEXT_TO[a.ordinal()] = Arrays.stream(PERKS)
				.filter(b -> Math.abs(a.tier - b.tier) + Math.abs(a.column - b.column) == 1)
				.mapToInt(Perk::ordinal).toArray();
		}
	}

	/** Tokens by tier, then by Core of the Mountain level, both added up. */
	private static final int[] TIER_TOKENS = {0, 1, 3, 5, 7, 9, 11, 14, 16, 18, 20};
	private static final int[] CORE_TOKENS = {0, 1, 1, 1, 1, 2, 2, 3, 3, 3, 5};
	private static final long[] CORE_COST = {0, 0, 50_000, 100_000, 200_000, 300_000, 400_000, 500_000, 750_000, 1_000_000, 1_250_000};

	public static int tokens(int hotm, int core) {
		return TIER_TOKENS[Math.clamp(hotm, 0, 10)] + CORE_TOKENS[Math.clamp(core, 0, 10)];
	}

	public static long coreCost(int level) {
		return CORE_COST[level];
	}

	public static int corePowder(int level) {
		return level <= 3 ? MITHRIL : level <= 7 ? GEMSTONE : GLACITE;
	}

	/** What the player has without the tree, for the tool and armor used for the activity. */
	public record Stats(double speed, double fortune, double spread, double pristine,
						double gemFortune, double oreFortune, double metalFortune) {
	}

	public enum Activity {
		DWARVEN_COMMISSIONS("Dwarven commissions", "commissions"),
		MITHRIL_POWDER("Mithril powder", "powder"),
		CHEST_POWDER("Powder from chests", "powder"),
		GEMSTONES("Gemstone mining", "gemstones"),
		PURE_ORES("Gold and other pure ores", "ore"),
		GLACITE_COMMISSIONS("Glacite Tunnels commissions", "commissions"),
		METALS("Umber and Tungsten", "drops"),
		MINESHAFTS("Finding Mineshafts", "Mineshafts");

		public final String title;
		/** What there is more of per hour. */
		public final String unit;

		Activity(String title, String unit) {
			this.title = title;
			this.unit = unit;
		}
	}

	/** Gemstones by how hard their block is. */
	public enum Gem {
		RUBY("Ruby", 2500),
		CRYSTAL_HOLLOWS("Amber, Amethyst, Jade, Sapphire", 3000),
		TOPAZ("Topaz", 3500),
		JASPER("Jasper", 4000),
		GLACITE_TUNNELS("Aquamarine, Citrine, Onyx, Peridot", 4000);

		public final String title;
		final int strength;

		Gem(String title, int strength) {
			this.title = title;
			this.strength = strength;
		}
	}

	/** {@code powder} is everything there is to spend: in rebuild mode with what the tree gives back. */
	public record Input(Activity activity, Gem gem, Stats stats, int hotm, int core, int[] levels, long[] powder, boolean rebuild) {
	}

	/** One perk to change. {@code gain} is its share of the improvement, 0.05 for 5%. */
	public record Step(Perk perk, int from, int to, long cost, double gain) {
	}

	/** {@code save} is the best upgrade that is still too expensive, or null; {@code core} a Core of the Mountain level worth buying first, or 0. */
	public record Plan(int[] levels, List<Step> steps, double gain, long[] left, int tokensLeft, Perk ability, Step save, int core, double coreGain) {
	}

	// ------------------------------------------------------------------ how good a tree is

	/** The share of the time an ability is up, at its best: 120 seconds of cooldown. */
	private static final double COOLDOWN = 120d;

	private final Activity activity;
	private final Gem gem;
	private final Stats stats;
	private final int hotm;
	private final int abilityLevel;
	private final boolean corePowder;

	private HotmOptimizer(Input input, int core) {
		activity = input.activity();
		gem = input.gem();
		stats = input.stats();
		hotm = input.hotm();
		abilityLevel = core >= 2 ? 2 : 1;
		corePowder = core >= 4;
	}

	private static int at(int[] levels, Perk perk) {
		return levels[perk.ordinal()];
	}

	private static boolean has(int[] levels, Perk perk) {
		return levels[perk.ordinal()] > 0;
	}

	/** Ticks for one block. {@code smooth} leaves out the rounding, which the search needs to see where more speed leads. */
	static double ticks(double strength, double speed, boolean stone, boolean smooth) {
		if (speed > strength * (stone ? 30 : 60)) {
			return 1d;
		}
		double ticks = strength * 30d / Math.max(1d, speed);
		// Exactly half counts as the lower tick.
		return Math.max(4d, smooth ? ticks : Math.ceil(ticks - 0.5d - 1e-9));
	}

	private double speed(int[] levels) {
		return stats.speed() + 20d * at(levels, Perk.MINING_SPEED) + 40d * at(levels, Perk.SPEEDY_MINEMAN);
	}

	private double fortune(int[] levels) {
		return stats.fortune() + 2d * at(levels, Perk.MINING_FORTUNE) + 3d * at(levels, Perk.FORTUNATE_MINEMAN);
	}

	private double spread(int[] levels) {
		return stats.spread() + 3d * at(levels, Perk.EFFICIENT_MINER);
	}

	/** Speed only for some blocks, which Mining Speed Boost does not multiply. */
	private static double metalSpeed(int[] levels) {
		return 5d * at(levels, Perk.STRONG_ARM);
	}

	private static double gemSpeed(int[] levels) {
		return has(levels, Perk.PROFESSIONAL) ? 50d + 5d * at(levels, Perk.PROFESSIONAL) : 0d;
	}

	/** What one tree gives per tick with one ability in use, or none. */
	private double rate(int[] levels, Perk ability, boolean smooth) {
		double up = ability == null ? 0d : (ability == Perk.MANIAC_MINER ? 20d + 5d * abilityLevel
			: ability == Perk.SHEER_FORCE ? 15d + 5d * abilityLevel : 5d + 5d * abilityLevel) / COOLDOWN;
		if (activity == Activity.DWARVEN_COMMISSIONS || activity == Activity.GLACITE_COMMISSIONS) {
			// Several jobs that come up equally often: the time for one of each.
			return commissions(levels, ability, up, smooth);
		}
		double rate = (1d - up) * work(levels, null, smooth);
		return up == 0d ? rate : rate + up * work(levels, ability, smooth);
	}

	private double work(int[] levels, Perk active, boolean smooth) {
		double boost = active == Perk.MINING_SPEED_BOOST ? 2.5d + 0.5d * abilityLevel : 1d;
		double speed = speed(levels) * boost;
		double spread = 1d + (spread(levels) + (active == Perk.SHEER_FORCE ? 200d : 0d)) / 100d;
		double aimed = has(levels, Perk.PRECISION_MINING) ? 1.3d : 1d;
		double buff = 1d + at(levels, Perk.POWDER_BUFF) / 100d;
		return switch (activity) {
			case MITHRIL_POWDER -> (corePowder ? 6d : 5d) * spread * buff / ticks(1500, (speed + metalSpeed(levels)) * aimed, false, smooth);
			case CHEST_POWDER -> {
				double chests = 0.002d + (has(levels, Perk.GREAT_EXPLORER) ? 0.002d + 0.0004d * (at(levels, Perk.GREAT_EXPLORER) - 1) : 0d);
				double mole = has(levels, Perk.MOLE) ? 0.5d + (at(levels, Perk.MOLE) - 1) * 3.5d / 199d : 0d;
				yield (spread + mole) * chests * buff / ticks(50, speed, true, smooth);
			}
			case GEMSTONES -> gem(levels, speed, gem.strength, active, smooth)
				* (1d + 0.79d * (stats.pristine() + 0.1d * at(levels, Perk.MINING_MASTER)));
			case PURE_ORES -> spread * more(levels, stats.oreFortune() + 5d * at(levels, Perk.OLD_SCHOOL), active, speed, 600)
				/ ticks(600, (speed + 5d * at(levels, Perk.STRONG_ARM)) * aimed, false, smooth);
			case METALS -> metal(levels, speed, spread, aimed, 5600, active, smooth);
			case MINESHAFTS -> {
				double chance = 1d + 0.0075d * at(levels, Perk.SURVEYOR) + (active == Perk.TUNNEL_VISION ? 0.2d + 0.1d * abilityLevel : 0d);
				double glacite = (4d * (1d + spread) / 2d + spread * chance) / ticks(6000, (speed + metalSpeed(levels)) * aimed, false, smooth);
				double gems = (10d + chance) / ticks(4000, speed + gemSpeed(levels), false, smooth);
				yield Math.max(glacite, gems);
			}
			default -> throw new IllegalStateException();
		};
	}

	/** Drops for each one without any fortune. */
	private double more(int[] levels, double extra, Perk active, double speed, double strength) {
		double maniac = 0d;
		if (active == Perk.MANIAC_MINER) {
			// 5 or 10 more for every block broken, up to 500: the average over the time it is up.
			double blocks = (20d + 5d * abilityLevel) * 20d / ticks(strength, speed, false, true);
			double full = 100d / abilityLevel;
			maniac = blocks <= full ? 500d * blocks / full / 2d : 500d * (1d - full / blocks / 2d);
		}
		return 1d + (fortune(levels) + extra + maniac) / 100d;
	}

	private double gem(int[] levels, double speed, double strength, Perk active, boolean smooth) {
		double lover = has(levels, Perk.GEM_LOVER) ? 20d + 4d * at(levels, Perk.GEM_LOVER) : 0d;
		double all = speed + gemSpeed(levels);
		return more(levels, stats.gemFortune() + lover, active, all, strength) / ticks(strength, all, false, smooth);
	}

	private double metal(int[] levels, double speed, double spread, double aimed, double strength, Perk active, boolean smooth) {
		double all = (speed + metalSpeed(levels)) * aimed;
		return spread * more(levels, stats.metalFortune() + 5d * at(levels, Perk.METAL_HEAD), active, all, strength) / ticks(strength, all, false, smooth);
	}

	private double commissions(int[] levels, Perk ability, double up, boolean smooth) {
		if (activity == Activity.DWARVEN_COMMISSIONS) {
			// 350 mithril or 250 in one of five areas; 15 titanium or 10 in one of five areas. Blocks count, not drops.
			double chance = has(levels, Perk.TITANIUM_INSANIUM) ? 0.02d + 0.001d * at(levels, Perk.TITANIUM_INSANIUM) : 0.005d;
			double mithril = 0d;
			double titanium = 0d;
			for (int on = 0; on < 2; on++) {
				double share = on == 0 ? 1d - up : up;
				if (share == 0d) {
					continue;
				}
				double speed = (speed(levels) * (on == 1 && ability == Perk.MINING_SPEED_BOOST ? 2.5d + 0.5d * abilityLevel : 1d) + metalSpeed(levels))
					* (has(levels, Perk.PRECISION_MINING) ? 1.3d : 1d);
				double spread = 1d + (spread(levels) + (on == 1 && ability == Perk.SHEER_FORCE ? 200d : 0d)) / 100d;
				mithril += share * spread / ticks(800, speed, false, smooth);
				titanium += share / ticks(2000, speed, false, smooth);
			}
			double blocks = 1600d / 6d;
			double wanted = 65d / 6d;
			return 1000d / (blocks / mithril + wanted / chance / mithril + wanted / titanium);
		}
		// 1,500 of one of seven materials: four gemstones (4 each), Umber and Tungsten (2) and Glacite (1).
		double gems = 0d;
		double metals = 0d;
		double glacite = 0d;
		for (int on = 0; on < 2; on++) {
			double share = on == 0 ? 1d - up : up;
			if (share == 0d) {
				continue;
			}
			Perk active = on == 1 ? ability : null;
			double speed = speed(levels) * (active == Perk.MINING_SPEED_BOOST ? 2.5d + 0.5d * abilityLevel : 1d);
			double spread = 1d + (spread(levels) + (active == Perk.SHEER_FORCE ? 200d : 0d)) / 100d;
			double aimed = has(levels, Perk.PRECISION_MINING) ? 1.3d : 1d;
			gems += share * 4d * gem(levels, speed, 4000, active, smooth);
			metals += share * 2d * metal(levels, speed, spread, aimed, 5600, active, smooth);
			glacite += share * metal(levels, speed, spread, aimed, 6000, active, smooth);
		}
		return 1000d / (4d / gems + 2d / metals + 1d / glacite);
	}

	private static final Perk[] ABILITIES = {Perk.MINING_SPEED_BOOST, Perk.MANIAC_MINER, Perk.SHEER_FORCE, Perk.TUNNEL_VISION};

	private boolean fits(Perk ability) {
		return ability != Perk.TUNNEL_VISION || activity == Activity.MINESHAFTS;
	}

	private Perk ability(int[] levels, boolean smooth) {
		Perk best = null;
		double most = rate(levels, null, smooth);
		for (Perk ability : ABILITIES) {
			if (has(levels, ability) && fits(ability)) {
				double rate = rate(levels, ability, smooth);
				if (rate > most * 1.000001d) {
					most = rate;
					best = ability;
				}
			}
		}
		return best;
	}

	private double score(int[] levels, boolean smooth) {
		double most = rate(levels, null, smooth);
		for (Perk ability : ABILITIES) {
			if (has(levels, ability) && fits(ability)) {
				most = Math.max(most, rate(levels, ability, smooth));
			}
		}
		return Math.log(most);
	}

	/** Perks that help without speeding the activity up: only taken with tokens nothing else needs. */
	private double extra(int perk) {
		return switch (PERKS[perk]) {
			case DAILY_POWDER, DAILY_GRIND -> 0.003d;
			case SKY_MALL -> 0.004d;
			case FRONT_LOADED -> activity == Activity.GEMSTONES ? 0.02d : 0d;
			case SEASONED_MINEMAN -> 0.0005d;
			case GEMSTONE_INFUSION, PICKOBULUS -> 0.0002d;
			default -> 0d;
		};
	}

	// ------------------------------------------------------------------ spending the powder

	private boolean[] useful;
	private int[] speedPerks;
	private double[] targets;

	private void prepare() {
		useful = new boolean[COUNT];
		int[] all = new int[COUNT];
		for (Perk perk : PERKS) {
			all[perk.ordinal()] = perk.tier <= hotm ? perk.max : 0;
		}
		// Counted from a bare tree as well: at the soft cap more speed does nothing.
		int[] bare = new int[COUNT];
		for (Perk perk : PERKS) {
			if (perk.tier > hotm) {
				continue;
			}
			int[] one = bare.clone();
			one[perk.ordinal()] = perk.max;
			int[] without = all.clone();
			without[perk.ordinal()] = 0;
			useful[perk.ordinal()] = score(one, true) > score(bare, true) + 1e-9 || score(all, true) > score(without, true) + 1e-9;
		}
		List<Integer> speed = new ArrayList<>();
		for (Perk perk : new Perk[] {Perk.MINING_SPEED, Perk.SPEEDY_MINEMAN, Perk.PROFESSIONAL, Perk.STRONG_ARM}) {
			if (useful[perk.ordinal()]) {
				speed.add(perk.ordinal());
			}
		}
		speedPerks = speed.stream().mapToInt(Integer::intValue).toArray();
		targets = thresholds();
	}

	/** Every speed (from the tree alone) at which a block takes a tick less, with and without the ability. */
	private double[] thresholds() {
		int[] strengths = switch (activity) {
			case DWARVEN_COMMISSIONS -> new int[] {800, 2000};
			case MITHRIL_POWDER -> new int[] {1500};
			case CHEST_POWDER -> new int[] {50};
			case GEMSTONES -> new int[] {gem.strength};
			case PURE_ORES -> new int[] {600};
			case GLACITE_COMMISSIONS -> new int[] {4000, 5600, 6000};
			case METALS -> new int[] {5600};
			case MINESHAFTS -> new int[] {4000, 6000};
		};
		java.util.TreeSet<Double> out = new java.util.TreeSet<>();
		for (int strength : strengths) {
			for (double boost : new double[] {1d, 2.5d + 0.5d * abilityLevel}) {
				for (double aimed : new double[] {1d, 1.3d}) {
					for (double ticks = 4d; ticks < 40d; ticks++) {
						add(out, strength * 30d / (ticks + 0.5d) / boost / aimed);
					}
					add(out, strength * (activity == Activity.CHEST_POWDER ? 30d : 60d) / boost / aimed + 1d);
				}
			}
		}
		return out.stream().mapToDouble(Double::doubleValue).toArray();
	}

	private void add(java.util.TreeSet<Double> out, double speed) {
		double tree = speed - stats.speed();
		if (tree > 20d && tree < 4_800d) {
			out.add(Math.ceil(tree));
		}
	}

	private static double given(int perk, int level) {
		if (level <= 0) {
			return 0d;
		}
		return switch (PERKS[perk]) {
			case MINING_SPEED -> 20d * level;
			case SPEEDY_MINEMAN -> 40d * level;
			case PROFESSIONAL -> 50d + 5d * level;
			case STRONG_ARM -> 5d * level;
			default -> 0d;
		};
	}

	/** Buys one level at a time, always the one that gives most for its share of that powder. */
	private void greedy(int[] levels, long[] left, long[] budget, boolean withSpeed) {
		double now = score(levels, true);
		while (true) {
			int best = -1;
			double most = 0d;
			for (int perk = 0; perk < COUNT; perk++) {
				Perk what = PERKS[perk];
				if (!useful[perk] || what.powder < 0 || levels[perk] <= 0 || levels[perk] >= what.max || !withSpeed && given(perk, 1) > 0d) {
					continue;
				}
				long cost = what.cost(levels[perk], levels[perk] + 1);
				if (cost > left[what.powder]) {
					continue;
				}
				levels[perk]++;
				double value = (score(levels, true) - now) * budget[what.powder] / cost;
				levels[perk]--;
				if (value > most) {
					most = value;
					best = perk;
				}
			}
			if (best < 0) {
				return;
			}
			left[PERKS[best].powder] -= PERKS[best].cost(levels[best], levels[best] + 1);
			levels[best]++;
			now = score(levels, true);
		}
	}

	/** Buys just enough speed for one step, the levels that are cheapest for their share of that powder first. */
	private boolean reach(int[] levels, long[] left, long[] budget, double target) {
		double have = 0d;
		for (int perk : speedPerks) {
			have += given(perk, levels[perk]);
		}
		while (have < target) {
			int best = -1;
			double least = Double.MAX_VALUE;
			for (int perk : speedPerks) {
				Perk what = PERKS[perk];
				if (levels[perk] <= 0 || levels[perk] >= what.max) {
					continue;
				}
				long cost = what.cost(levels[perk], levels[perk] + 1);
				double price = (double) cost / budget[what.powder] / (given(perk, levels[perk] + 1) - given(perk, levels[perk]));
				if (cost <= left[what.powder] && price < least) {
					least = price;
					best = perk;
				}
			}
			if (best < 0) {
				return false;
			}
			left[PERKS[best].powder] -= PERKS[best].cost(levels[best], levels[best] + 1);
			have += given(best, levels[best] + 1) - given(best, levels[best]);
			levels[best]++;
		}
		return true;
	}

	/** Spends what is left on real improvements, looking as far ahead as it takes to reach the next one. */
	private void finish(int[] levels, long[] left) {
		double now = score(levels, false);
		while (true) {
			int best = -1;
			int to = 0;
			double most = 0d;
			for (int perk = 0; perk < COUNT; perk++) {
				Perk what = PERKS[perk];
				if (!useful[perk] || what.powder < 0 || levels[perk] <= 0) {
					continue;
				}
				int from = levels[perk];
				for (int level = from + 1; level <= what.max && what.cost(from, level) <= left[what.powder]; level++) {
					levels[perk] = level;
					double value = (score(levels, false) - now) / what.cost(from, level);
					if (value > most * 1.0000001d && value > 1e-18) {
						most = value;
						best = perk;
						to = level;
					}
				}
				levels[perk] = from;
			}
			if (best < 0) {
				return;
			}
			left[PERKS[best].powder] -= PERKS[best].cost(levels[best], to);
			levels[best] = to;
			now = score(levels, false);
		}
	}

	/** Takes back speed that does not save a tick. */
	private void trim(int[] levels, long[] left, int[] floor) {
		for (int perk : speedPerks) {
			double now = score(levels, false);
			while (levels[perk] > Math.max(1, floor[perk])) {
				levels[perk]--;
				if (score(levels, false) < now - 1e-12) {
					levels[perk]++;
					break;
				}
				left[PERKS[perk].powder] += PERKS[perk].cost(levels[perk], levels[perk] + 1);
			}
		}
	}

	private record Spent(int[] levels, long[] left, double score) {
	}

	private static long[] budget(long[] powder) {
		return new long[] {Math.max(1L, powder[0]), Math.max(1L, powder[1]), Math.max(1L, powder[2])};
	}

	/** Good enough to compare trees with. */
	private double quick(int[] start, long[] powder) {
		int[] levels = start.clone();
		greedy(levels, powder.clone(), budget(powder), true);
		double score = score(levels, true);
		for (int perk = 0; perk < COUNT; perk++) {
			score += levels[perk] > 0 ? extra(perk) : 0d;
		}
		return score;
	}

	/** The best levels for the perks unlocked in {@code floor}, which none goes below. */
	private Spent spend(int[] floor, long[] powder) {
		long[] budget = budget(powder);
		Spent best = null;
		for (int i = -1; i < targets.length; i++) {
			int[] levels = floor.clone();
			long[] left = powder.clone();
			if (i >= 0 && !reach(levels, left, budget, targets[i])) {
				break;
			}
			greedy(levels, left, budget, i < 0);
			trim(levels, left, floor);
			finish(levels, left);
			best = better(best, new Spent(levels, left, score(levels, false)));
		}
		return polish(best, floor);
	}

	private static Spent better(Spent a, Spent b) {
		if (a == null || b.score() > a.score() + 1e-10) {
			return b;
		}
		// The same result for less powder is better too.
		return b.score() > a.score() - 1e-10 && sum(b.left()) > sum(a.left()) ? b : a;
	}

	private static long sum(long[] values) {
		return values[0] + values[1] + values[2];
	}

	/** Gives back some levels of one perk and spends the powder again, while that helps. */
	private Spent polish(Spent best, int[] floor) {
		boolean again = true;
		for (int round = 0; again && round < 12; round++) {
			again = false;
			for (int perk = 0; perk < COUNT; perk++) {
				Perk what = PERKS[perk];
				if (what.powder < 0 || !useful[perk]) {
					continue;
				}
				for (int back : new int[] {1, 2, 3, 5, 8, 13, 21, 34, 55}) {
					int[] levels = best.levels().clone();
					if (levels[perk] - back < Math.max(1, floor[perk])) {
						break;
					}
					long[] left = best.left().clone();
					left[what.powder] += what.cost(levels[perk] - back, levels[perk]);
					levels[perk] -= back;
					finish(levels, left);
					Spent other = new Spent(levels, left, score(levels, false));
					if (other.score() > best.score() + 1e-9) {
						best = other;
						again = true;
					}
				}
			}
		}
		return best;
	}

	// ------------------------------------------------------------------ picking the perks

	/** The shortest way from the unlocked perks to one more, over the most useful ones. */
	private List<Integer> path(int[] levels, int target, double[] worth) {
		double[] cost = new double[COUNT];
		int[] from = new int[COUNT];
		Arrays.fill(cost, Double.MAX_VALUE);
		Arrays.fill(from, -1);
		ArrayDeque<Integer> open = new ArrayDeque<>();
		boolean empty = true;
		for (int perk = 0; perk < COUNT; perk++) {
			if (levels[perk] > 0) {
				cost[perk] = 0d;
				open.add(perk);
				empty = false;
			}
		}
		if (empty) {
			cost[0] = 1d;
			open.add(0);
		}
		while (!open.isEmpty()) {
			int at = open.poll();
			for (int next : NEXT_TO[at]) {
				double through = cost[at] + 1d - worth[next];
				if (PERKS[next].tier <= hotm && levels[next] <= 0 && through < cost[next] - 1e-9) {
					cost[next] = through;
					from[next] = at;
					open.add(next);
				}
			}
		}
		if (cost[target] == Double.MAX_VALUE) {
			return List.of();
		}
		List<Integer> out = new ArrayList<>();
		for (int at = target; at >= 0 && levels[at] <= 0; at = from[at]) {
			out.add(at);
		}
		return out;
	}

	/** Spends the tokens: over and over the way that brings most for each token. */
	private void grow(int[] levels, int tokens, long[] powder, double[] worth) {
		double now = quick(levels, powder);
		while (tokens > 0) {
			List<Integer> best = null;
			double most = 1e-9;
			for (int perk = 0; perk < COUNT; perk++) {
				if (levels[perk] > 0 || PERKS[perk].tier > hotm || !useful[perk] && extra(perk) == 0d) {
					continue;
				}
				List<Integer> way = path(levels, perk, worth);
				if (way.isEmpty() || way.size() > tokens) {
					continue;
				}
				int[] with = levels.clone();
				way.forEach(step -> with[step] = 1);
				double value = (quick(with, powder) - now) / way.size();
				if (value > most) {
					most = value;
					best = way;
				}
			}
			if (best == null) {
				return;
			}
			best.forEach(step -> levels[step] = 1);
			tokens -= best.size();
			now = quick(levels, powder);
		}
	}

	private static int count(int[] levels) {
		return (int) Arrays.stream(levels).filter(level -> level > 0).count();
	}

	/** Whether every unlocked perk can be reached from Mining Speed. */
	static boolean connected(int[] levels) {
		if (count(levels) == 0) {
			return true;
		}
		if (levels[0] <= 0) {
			return false;
		}
		boolean[] seen = new boolean[COUNT];
		ArrayDeque<Integer> open = new ArrayDeque<>(List.of(0));
		seen[0] = true;
		int found = 0;
		while (!open.isEmpty()) {
			int at = open.poll();
			found++;
			for (int next : NEXT_TO[at]) {
				if (levels[next] > 0 && !seen[next]) {
					seen[next] = true;
					open.add(next);
				}
			}
		}
		return found == count(levels);
	}

	private int[] tree(int[] fixed, int tokens, long[] powder) {
		double[] worth = new double[COUNT];
		int[] all = fixed.clone();
		for (Perk perk : PERKS) {
			if (perk.tier <= hotm && useful[perk.ordinal()]) {
				all[perk.ordinal()] = Math.max(1, all[perk.ordinal()]);
			}
		}
		double full = quick(all, powder);
		for (int perk = 0; perk < COUNT; perk++) {
			if (all[perk] > 0 && fixed[perk] <= 0) {
				int[] without = all.clone();
				without[perk] = 0;
				worth[perk] = Math.clamp(full - quick(without, powder), 0d, 0.9d);
			}
			worth[perk] += extra(perk);
		}
		int[] best = fixed.clone();
		grow(best, tokens, powder, worth);
		double score = quick(best, powder);
		// Take a perk (and what hangs on it) out and spend its tokens again.
		boolean again = true;
		for (int round = 0; again && round < 8; round++) {
			again = false;
			for (int perk = 1; perk < COUNT; perk++) {
				if (best[perk] <= 0 || fixed[perk] > 0) {
					continue;
				}
				int[] other = best.clone();
				other[perk] = 0;
				boolean loose = false;
				if (!connected(other)) {
					cut(other);
					for (int i = 0; i < COUNT; i++) {
						loose |= fixed[i] > 0 && other[i] <= 0;
					}
				}
				if (loose) {
					continue;
				}
				double[] shy = worth.clone();
				shy[perk] = -1d;
				grow(other, tokens - count(other) + count(fixed), powder, shy);
				double value = quick(other, powder);
				if (value > score + 1e-9) {
					best = other;
					score = value;
					again = true;
				}
			}
		}
		return best;
	}

	/** Drops what can't be reached any more. */
	private static void cut(int[] levels) {
		boolean[] seen = new boolean[COUNT];
		ArrayDeque<Integer> open = new ArrayDeque<>(List.of(0));
		seen[0] = true;
		while (!open.isEmpty()) {
			for (int next : NEXT_TO[open.poll()]) {
				if (levels[next] > 0 && !seen[next]) {
					seen[next] = true;
					open.add(next);
				}
			}
		}
		for (int perk = 0; perk < COUNT; perk++) {
			if (!seen[perk]) {
				levels[perk] = 0;
			}
		}
	}

	// ------------------------------------------------------------------ the plan

	public static Plan solve(Input input) {
		Plan plan = plan(input, input.core(), input.powder());
		// A Core of the Mountain level can't be refunded, so it is only named when it pays off right away.
		long[] left = input.powder().clone();
		int best = 0;
		double most = 0d;
		for (int core = input.core() + 1; core <= 10 && input.hotm() >= 5; core++) {
			left[corePowder(core)] -= CORE_COST[core];
			if (left[corePowder(core)] < 0) {
				break;
			}
			double gain = (1d + plan(input, core, left).gain()) / (1d + plan.gain()) - 1d;
			if (gain > most + 0.002d) {
				most = gain;
				best = core;
			}
		}
		return new Plan(plan.levels(), plan.steps(), plan.gain(), plan.left(), plan.tokensLeft(), plan.ability(), plan.save(), best, most);
	}

	/** Whether a perk does anything for the activity. */
	public static boolean helps(Input input, Perk perk) {
		HotmOptimizer optimizer = new HotmOptimizer(input, input.core());
		optimizer.prepare();
		return optimizer.useful[perk.ordinal()];
	}

	private static Plan plan(Input input, int core, long[] powder) {
		HotmOptimizer optimizer = new HotmOptimizer(input, core);
		optimizer.prepare();
		int[] now = input.levels().clone();
		int[] fixed = input.rebuild() ? new int[COUNT] : now.clone();
		int tokens = Math.max(0, tokens(input.hotm(), core) - count(fixed));
		int[] tree = optimizer.tree(fixed, tokens, powder);
		Spent spent = optimizer.spend(tree, powder);
		// Compared with the tree in use, before any Core of the Mountain level.
		HotmOptimizer before = core == input.core() ? optimizer : new HotmOptimizer(input, input.core());
		double gain = Math.exp(spent.score() - before.score(now, false)) - 1d;
		return new Plan(spent.levels(), optimizer.steps(now, spent.levels(), gain, input.rebuild()), gain, spent.left(),
			tokens - count(spent.levels()) + count(fixed), optimizer.ability(spent.levels(), false), optimizer.save(spent), 0, 0d);
	}

	/** What to change, best value first. The gains add up to the whole improvement. */
	private List<Step> steps(int[] from, int[] to, double gain, boolean rebuild) {
		int[] levels = from.clone();
		if (rebuild) {
			levels = new int[COUNT];
			levels[0] = Math.min(1, to[0]);
		}
		double start = score(levels, true);
		double whole = score(to, true) - start;
		List<Step> out = new ArrayList<>();
		if (rebuild && to[0] > 0) {
			out.add(new Step(PERKS[0], 0, 1, 0L, 0d));
		}
		boolean[] done = new boolean[COUNT];
		while (true) {
			int best = -1;
			double most = -1d;
			double now = score(levels, true);
			for (int perk = 0; perk < COUNT; perk++) {
				if (done[perk] || levels[perk] == to[perk] || levels[perk] <= 0 && !reachable(levels, perk)) {
					continue;
				}
				int[] with = levels.clone();
				with[perk] = to[perk];
				// A share of the powder that goes into the plan, so the three kinds can be compared.
				double price = PERKS[perk].powder < 0 ? 0.001d : 0.001d + (double) PERKS[perk].cost(levels[perk], to[perk]) / spentOn(PERKS[perk].powder, from, to, rebuild);
				double value = (score(with, true) - now + extra(perk) * 0.01d) / price;
				if (value > most) {
					most = value;
					best = perk;
				}
			}
			if (best < 0) {
				return out;
			}
			int had = levels[best];
			levels[best] = to[best];
			double share = Math.abs(whole) < 1e-9 ? 0d : (score(levels, true) - now) / whole * gain;
			done[best] = true;
			if (best == 0 && rebuild) {
				out.set(0, new Step(PERKS[0], 0, to[0], PERKS[0].cost(1, to[0]), share));
			} else {
				out.add(new Step(PERKS[best], had, to[best], PERKS[best].cost(had, to[best]), share));
			}
		}
	}

	private static long spentOn(int powder, int[] from, int[] to, boolean rebuild) {
		long out = 1L;
		for (int perk = 0; perk < COUNT; perk++) {
			if (PERKS[perk].powder == powder) {
				out += PERKS[perk].cost(rebuild ? 0 : from[perk], to[perk]);
			}
		}
		return out;
	}

	private static boolean reachable(int[] levels, int perk) {
		for (int next : NEXT_TO[perk]) {
			if (levels[next] > 0) {
				return true;
			}
		}
		return perk == 0;
	}

	/** The upgrade to save up for: most improvement for the powder that is still missing. */
	private Step save(Spent spent) {
		Step best = null;
		double most = 0d;
		int[] levels = spent.levels().clone();
		for (int perk = 0; perk < COUNT; perk++) {
			Perk what = PERKS[perk];
			if (!useful[perk] || what.powder < 0 || levels[perk] <= 0) {
				continue;
			}
			int from = levels[perk];
			for (int level = from + 1; level <= what.max; level++) {
				long cost = what.cost(from, level);
				levels[perk] = level;
				double gain = score(levels, false) - spent.score();
				if (gain / cost > most && cost > spent.left()[what.powder]) {
					most = gain / cost;
					best = new Step(what, from, level, cost, Math.exp(gain) - 1d);
				}
			}
			levels[perk] = from;
		}
		return best;
	}
}
