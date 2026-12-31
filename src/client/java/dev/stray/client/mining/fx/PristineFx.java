package dev.stray.client.mining.fx;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Ported from Kamie's GlassAddons (MIT, see assets/stray/mining_fx/LICENSE-GlassAddons.txt).
 *
 * "Fun": when a PRISTINE! gemstone message arrives, coins pop out of the block you were mining with the coin value
 * floating above it, plus sounds. Bigger procs (2x, 3x, ... the normal amount) get more coins, bigger text and
 * fancier sounds. Everything here is client side: it only reads chat and draws / plays sounds locally.
 */
public final class PristineFx {
	private static final Pattern PRISTINE = Pattern.compile(
			"^\\s*PRISTINE! You found .*?(Rough|Flawed|Fine|Flawless|Perfect) (\\w+) Gemstone x([\\d,]+)");
	private static final Pattern FORMATTING = Pattern.compile("§.");

	/** NPC sell price of one Rough gemstone (hypixelskyblock.minecraft.wiki). Each tier up is 80 of the one below. */
	private static int roughPrice(String type) {
		return switch (type.toLowerCase(Locale.ROOT)) {
			case "ruby" -> 3;
			case "amber", "sapphire", "jade", "amethyst", "opal" -> 4;
			case "topaz" -> 5;
			default -> 6; // jasper, onyx, aquamarine, citrine, peridot
		};
	}

	private static long tierFactor(String tier) {
		return switch (tier) {
			case "Rough" -> 1L;
			case "Flawed" -> 80L;
			case "Fine" -> 6_400L;
			case "Flawless" -> 512_000L;
			default -> 40_960_000L; // Perfect
		};
	}

	/** Coin value of one gemstone. */
	public static long price(String tier, String type) {
		return roughPrice(type) * tierFactor(tier);
	}

	// ---------------------------------------------------------------- proc size

	/** Recent proc amounts, to learn what a normal (1x) proc looks like. */
	private static final ArrayDeque<Integer> RECENT = new ArrayDeque<>();
	private static final int WINDOW = 40;

	/** Average amount of a normal (1x) proc, or 0 if unknown. */
	public static double normalAmount() {
		int min = Integer.MAX_VALUE;
		for (int c : RECENT) min = Math.min(min, c);
		int saved = FxStats.get().pristineBase;
		if (saved > 0) min = Math.min(min, saved);
		if (min == Integer.MAX_VALUE) return 0;
		// Normal procs vary a little (e.g. 10-12): everything below 1.5x the smallest counts as normal.
		double sum = 0;
		int n = 0;
		for (int c : RECENT) {
			if (c < min * 1.5) { sum += c; n++; }
		}
		return n == 0 ? min : sum / n;
	}

	public static void forgetNormal() {
		RECENT.clear();
		FxStats.get().pristineBase = 0;
	}

	/**
	 * This many procs in a row all well above the learned normal size means your procs got bigger (e.g. after a
	 * buff or a different spot): relearn from them. Smaller procs are picked up right away anyway.
	 */
	private static final int STALE = 10;

	/** How many times the normal amount this proc is (1 = normal). */
	public static int multiplierFor(int amount) {
		RECENT.addLast(amount);
		while (RECENT.size() > WINDOW) RECENT.removeFirst();
		FxConfig cfg = FxConfig.get();
		if (FxStats.get().pristineBase <= 0 || amount < FxStats.get().pristineBase) {
			FxStats.get().pristineBase = amount;
		} else if (RECENT.size() >= STALE) {
			int lastMin = Integer.MAX_VALUE;
			java.util.Iterator<Integer> it = RECENT.descendingIterator();
			for (int i = 0; i < STALE; i++) lastMin = Math.min(lastMin, it.next());
			if (lastMin >= FxStats.get().pristineBase * 1.5) {
				// Keep only the recent procs and take the smallest of them as the new normal.
				while (RECENT.size() > STALE) RECENT.removeFirst();
				FxStats.get().pristineBase = lastMin;
			}
		}
		double normal = normalAmount();
		return Math.max(1, (int) Math.round(amount / normal));
	}

	// ---------------------------------------------------------------- state for tests
	private static int lastMultiplier;
	private static long lastCoins;

	public static int lastMultiplier() {
		return lastMultiplier;
	}

	public static long lastCoins() {
		return lastCoins;
	}

	// ---------------------------------------------------------------- where the block was

	private static BlockPos lastMined;
	private static long lastMinedAt;

	/** Called when you break a block (client side). */
	public static void onBlockBroken(BlockPos pos) {
		lastMined = pos.immutable();
		lastMinedAt = System.currentTimeMillis();
		// The proc message can come just before its gem's break shows up: don't count that break as a miss.
		if (lastMinedAt - lastProcAt > 250) gemsSinceProc++;
	}

	/** The block you just broke, else the one you're looking at, else a spot in front of you. */
	static Vec3 effectOrigin(Minecraft mc) {
		Vec3 eye = mc.player.getEyePosition();
		Vec3 o = null;
		if (lastMined != null && System.currentTimeMillis() - lastMinedAt < 3000) {
			o = Vec3.atCenterOf(lastMined);
		} else if (mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
			o = Vec3.atCenterOf(bhr.getBlockPos());
		}
		// Too close (or nothing found): put it in front of you, so it isn't hidden inside the camera.
		if (o == null || o.distanceToSqr(eye) < 1.5 * 1.5 || o.distanceToSqr(eye) > 12 * 12) {
			o = eye.add(mc.player.getLookAngle().scale(2.5));
		}
		return o;
	}

	// ---------------------------------------------------------------- chat

	/** Chat / system message hook. */
	public static void onMessage(Component message) {
		FxConfig cfg = FxConfig.get();
		if (!cfg.on()) return;
		String text = FORMATTING.matcher(message.getString()).replaceAll("");
		if (!cfg.funPristine && !cfg.trackerHud) return;
		Matcher m = PRISTINE.matcher(text);
		if (!m.find()) return;
		int amount;
		try {
			amount = Integer.parseInt(m.group(3).replace(",", ""));
		} catch (NumberFormatException e) {
			return;
		}
		// Proc sizes are only learned from Flawed (what Pristine gives); other tiers count as normal procs.
		int mult = m.group(1).equals("Flawed") ? multiplierFor(amount) : 1;
		long coins = amount * price(m.group(1), m.group(2));
		ProcTracker.onProc(mult, coins);
		if (cfg.funPristine) {
			trigger(mult, coins, m.group(2));
		} else {
			lastMultiplier = mult;
			lastCoins = coins;
		}
	}

	/** Play the effect (also used by the menu's preview buttons). */
	public static void trigger(int mult, long coins) {
		// Menu previews: a random gemstone each time, so you see the colors.
		trigger(mult, coins, GemModels.GEM_TYPES[RANDOM.nextInt(GemModels.GEM_TYPES.length)]);
	}

	public static void trigger(int mult, long coins, String gemType) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		lastMultiplier = mult;
		lastCoins = coins;
		// Only the newest proc shows its text, older ones fade out quickly (no stacked, overlapping texts).
		long now = System.nanoTime();
		for (Burst old : BURSTS) old.textEnd = Math.min(old.textEnd, now + 150_000_000L);
		BURSTS.add(new Burst(effectOrigin(mc), mult, "+" + formatCoins(coins) + " coins", gemType));
		while (BURSTS.size() > 8) BURSTS.removeFirst();
		bumpStreak();
		pitchUp = lastPitch;
		queueSounds(mult);
		pitchUp = 1f; // only this proc's sounds
	}

	/** Volume of the sounds being started right now, 0-1. */
	static float master() {
		return FxConfig.get().funVolume / 100f;
	}

	// ---------------------------------------------------------------- pitch streak

	/** Procs in a row (each within the window of the last); 0 = first. */
	private static int streak;
	private static long lastProcAt;
	/** Pitch multiplier for the sounds being queued right now. */
	private static float pitchUp = 1f;
	/** Pitch of the last proc. */
	private static float lastPitch = 1f;

	/** Your gemstone breaks since the last proc (the proc's own gem included). */
	private static int gemsSinceProc;

	private static void bumpStreak() {
		FxConfig cfg = FxConfig.get();
		long now = System.currentTimeMillis();
		boolean inRow = cfg.procPitchMode == 1
				// Back-to-back: the proc's own gem is 1 break; every other one since the last proc is a miss.
				? lastProcAt > 0 && gemsSinceProc - 1 <= cfg.procPitchMisses
				: lastProcAt > 0 && now - lastProcAt <= cfg.procPitchWindow * 1000L;
		streak = inRow ? streak + 1 : 0;
		gemsSinceProc = 0;
		lastProcAt = now;
		lastPitch = streakPitch(streak);
	}

	/** Pitch multiplier for the n-th proc in a row (0 = first). */
	public static float streakPitch(int n) {
		FxConfig cfg = FxConfig.get();
		if (!cfg.procPitch) return 1f;
		return 1f + Math.min(n * cfg.procPitchStep, cfg.procPitchMax) / 100f;
	}

	public static int streak() {
		return streak;
	}

	public static float pitchUp() {
		return lastPitch;
	}

	// ---------------------------------------------------------------- visuals

	private static final RandomSource RANDOM = RandomSource.create();
	private static final ArrayDeque<Burst> BURSTS = new ArrayDeque<>();
	private static long lastFrame;
	/** Settings of the burst being drawn. */
	private static FxConfig fx;
	/** Camera position this frame (custom sprites face it). */
	private static Vec3 camPos = Vec3.ZERO;

	/** Look presets. Gems &amp; Coins / Coin Rain / Crystals use 3D models, Blocky is the original box style. */
	public static final String[] LOOKS = {"Gems & Coins", "Coin Rain", "Crystals", "Blocky"};
	public static final int LOOK_GEMS_COINS = 0, LOOK_COIN_RAIN = 1, LOOK_CRYSTALS = 2, BLOCKY = 3;
	public static final String[] COIN_STYLES = {"Classic", "Round 3D"};

	private static final class Coin {
		double x, y, z, vx, vy, vz;
		final double spin, phase;
		boolean gem;
		/** 0 = normal gold coin / tier-colored gem, else a confetti color. */
		int color;
		/** 3D gem cut (GemModels tier), or -1 for a coin. */
		int tier = -1;
		/** Size multiplier (big coins, the 5x hero gem). */
		double scale = 1;
		/** The 5x Perfect gem: rises up center stage and floats there. */
		boolean hero;
		/** Random tumble axis tilt. */
		final double tipPhase = RANDOM.nextDouble() * Math.PI * 2;

		Coin(Vec3 o, int mult) {
			x = o.x;
			y = o.y;
			z = o.z;
			double angle = RANDOM.nextDouble() * Math.PI * 2;
			double speed = 0.8 + RANDOM.nextDouble() * (1.0 + 0.25 * Math.min(mult, 5));
			vx = Math.cos(angle) * speed;
			vz = Math.sin(angle) * speed;
			vy = 3.8 + RANDOM.nextDouble() * (1.6 + 0.4 * Math.min(mult, 5));
			spin = 8 + RANDOM.nextDouble() * 8;
			phase = RANDOM.nextDouble() * Math.PI;
		}
	}

	private static final class Burst {
		final Vec3 origin;
		final BlockPos originBlock;
		final int mult;
		final String coinsText;
		final List<Coin> coins = new ArrayList<>();
		final long start = System.nanoTime();
		final double life;
		long textEnd = Long.MAX_VALUE;
		/** Random tilt of the text, radians. */
		final double tilt;
		/** Coin fountain (5x): coins emitted so far after the first pop. */
		int fountainEmitted;
		/** Sparkles around the text (3x+): fixed offsets + phases. */
		final double[][] sparkles;

		/** Look preset (see LOOKS). */
		final int look;
		/** Gemstone type of the proc (Ruby, Jade, ...): the gems are this color. */
		final String gemType;
		final int gemRgb;

		Burst(Vec3 origin, int mult, String text, String gemType) {
			FxConfig style = FxConfig.get();
			this.look = style.funLook;
			this.gemType = gemType;
			this.gemRgb = GemModels.gemColor(gemType);
			this.origin = origin;
			this.originBlock = BlockPos.containing(origin);
			this.mult = mult;
			this.coinsText = text;
			int m = Math.min(mult, 5);
			double maxTilt = Math.toRadians(m >= 3 ? 13 : 9);
			double tl = (0.35 + 0.65 * RANDOM.nextDouble()) * maxTilt;
			this.tilt = RANDOM.nextBoolean() ? tl : -tl;
			int ns = m >= 5 ? 16 : m >= 3 ? 9 : 0;
			sparkles = new double[ns][];
			for (int i = 0; i < ns; i++) {
				sparkles[i] = new double[] {RANDOM.nextDouble() * 2 - 1, RANDOM.nextDouble() * 1.4 - 0.4,
						RANDOM.nextDouble() * 2 - 1, RANDOM.nextDouble() * Math.PI * 2, 5 + RANDOM.nextDouble() * 6};
			}
			if (look == BLOCKY) {
				int n = switch (m) {
					case 1 -> 7;
					case 2 -> 14;
					case 3 -> 22;
					case 4 -> 32;
					default -> 46;
				};
				for (int i = 0; i < n; i++) {
					Coin c = new Coin(origin, mult);
					c.gem = mult >= 3 && i % 5 == 0; // big procs throw out some gems too
					if (m >= 4 && i % 4 == 1) { // and confetti
						c.gem = true;
						c.color = hsv(RANDOM.nextFloat(), 0.7f, 1f);
					}
					this.coins.add(c);
				}
			} else {
				addModels(m);
			}
			life = (switch (m) {
				case 1 -> 2.2;
				case 2 -> 2.5;
				case 3 -> 2.9;
				case 4 -> 3.4;
				default -> 4.2;
			}) * style.funTextDuration / 100.0;
		}

		/**
		 * 3D looks. Bigger procs throw out better cuts:
		 * 1x rough shards (lucky: a Flawed), 2x + Flawed, 3x + Fine, 4x + Flawless (lucky: a Perfect),
		 * 5x a big Perfect gem rising up center stage.
		 */
		private void addModels(int m) {
			int coinN = look == LOOK_CRYSTALS ? 0 : new int[] {7, 12, 18, 24, 30}[m - 1];
			if (look == LOOK_COIN_RAIN) coinN *= 2;
			for (int i = 0; i < coinN; i++) {
				Coin c = new Coin(origin, mult);
				// Coin Rain: bigger procs throw some big coins too.
				if (look == LOOK_COIN_RAIN && m >= 3 && i % (m >= 5 ? 4 : 6) == 0) c.scale = 1.7;
				coins.add(c);
			}
			if (look == LOOK_COIN_RAIN) return;
			// gem counts per tier: rough, flawed, fine, flawless
			int[] g = switch (m) {
				case 1 -> new int[] {2, RANDOM.nextFloat() < 0.05f ? 1 : 0, 0, 0};
				case 2 -> new int[] {3, 2, 0, 0};
				case 3 -> new int[] {2, 3, 2, 0};
				case 4 -> new int[] {0, 4, 3, 2};
				default -> new int[] {0, 0, 3, 3};
			};
			int k = look == LOOK_CRYSTALS ? 2 : 1;
			for (int tier = 0; tier < g.length; tier++) {
				for (int i = 0; i < g[tier] * k; i++) addGem(tier);
			}
			if (m == 4 && RANDOM.nextFloat() < 0.15f) addGem(GemModels.PERFECT);
			if (m >= 5) {
				Coin hero = addGem(GemModels.PERFECT);
				hero.hero = true;
				hero.scale = 1.6;
			}
		}

		private Coin addGem(int tier) {
			Coin c = new Coin(origin, mult);
			c.gem = true;
			c.tier = tier;
			c.vy *= 0.9 + 0.08 * tier; // better gems fly a bit higher
			coins.add(c);
			return c;
		}
	}

	/** Gem size per cut, blocks. */
	private static final double[] GEM_SIZE = {0.085, 0.1, 0.12, 0.145, 0.18};

	private static int hsv(float h, float s, float v) {
		return java.awt.Color.HSBtoRGB(h - (float) Math.floor(h), s, v) & 0xFFFFFF;
	}

	private static int lerpColor(int a, int b, double f) {
		f = Math.clamp(f, 0, 1);
		int r = (int) (((a >> 16) & 0xFF) * (1 - f) + ((b >> 16) & 0xFF) * f);
		int g = (int) (((a >> 8) & 0xFF) * (1 - f) + ((b >> 8) & 0xFF) * f);
		int bl = (int) ((a & 0xFF) * (1 - f) + (b & 0xFF) * f);
		return (r << 16) | (g << 8) | bl;
	}

	/** Tier colors: 1x gold, 2x green, 3x aqua, 4x purple, 5x+ rainbow. */
	private static int multColor(int mult, double t) {
		return switch (Math.min(mult, 5)) {
			case 1 -> 0xFFD700;
			case 2 -> 0x55FF55;
			case 3 -> 0x55FFFF;
			case 4 -> 0xD070FF;
			default -> hsv((float) (t * 0.6), 0.75f, 1f);
		};
	}

	public static boolean hasActive() {
		return !BURSTS.isEmpty();
	}

	/** Call inside a gizmo collection, every frame. */
	public static void draw(net.minecraft.client.Camera camera) {
		long now = System.nanoTime();
		double dt = lastFrame == 0 ? 0 : Math.min(0.05, (now - lastFrame) / 1e9);
		lastFrame = now;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			BURSTS.clear();
			return;
		}
		Vec3 cam = camera.position();
		camPos = cam;
		Vec3 collectTo = mc.player == null ? null : mc.player.position().add(0, 1.0, 0);
		for (Iterator<Burst> it = BURSTS.iterator(); it.hasNext(); ) {
			Burst b = it.next();
			fx = FxConfig.get();
			double t = (now - b.start) / 1e9;
			if (t > b.life) {
				it.remove();
				continue;
			}
			double fade = Math.clamp((b.life - t) / 0.5, 0, 1);
			int m = Math.min(b.mult, 5);
			// 5x: a coin fountain keeps going for a while after the first pop.
			if (m >= 5 && t < 1.4) {
				boolean blocky = b.look == BLOCKY;
				int want = (int) (t * (blocky ? 45 : 30));
				while (b.fountainEmitted < want && b.coins.size() < 160) {
					Coin c = new Coin(b.origin, b.mult);
					c.vy += 1.5;
					if (blocky && b.fountainEmitted % 3 == 0) {
						c.gem = true;
						c.color = hsv(RANDOM.nextFloat(), 0.7f, 1f);
					} else if (!blocky && (b.look == LOOK_CRYSTALS || b.fountainEmitted % 4 == 0)
							&& b.look != LOOK_COIN_RAIN) {
						c.gem = true;
						c.tier = b.fountainEmitted % 8 == 0 ? GemModels.FINE : GemModels.FLAWED;
					}
					b.coins.add(c);
					b.fountainEmitted++;
				}
			}
			if (m >= 4) drawRingsAndBeam(b, t, fade, m);
			if (b.sparkles.length > 0) drawSparkles(b, t, fade);
			// At the end everything flies into you, shrinking (except the old Blocky look, which fades).
			double collect = b.look == BLOCKY || collectTo == null ? 0 : Math.clamp((t - (b.life - 0.55)) / 0.55, 0, 1);
			for (Coin c : b.coins) {
				if (c.hero) heroStep(b, c, t);
				else step(mc, b, c, dt);
				if (b.look == BLOCKY) {
					drawBlocky(b, c, t, fade);
				} else {
					drawModel(b, c, t, collect, collectTo, cam);
				}
			}
			if (fx.funText && now < b.textEnd && !b.coinsText.isEmpty()) {
				double textFade = b.textEnd == Long.MAX_VALUE ? fade : Math.min(fade, (b.textEnd - now) / 150e6);
				drawText(b, t, textFade, camera);
			}
		}
	}

	/** Blocky look: a round-ish spinning coin (two crossed boxes), or a cut-gem shape. */
	private static void drawBlocky(Burst b, Coin c, double t, double fade) {
		double size = 0.17 * fade(fade);
		int a = (int) (255 * fade);
		int fill = c.color != 0 ? c.color : c.gem ? multColor(b.mult, t) : 0xFFD21E;
		int edge = c.gem ? 0xFFFFFF : 0xB8860B;
		GizmoStyle style = GizmoStyle.strokeAndFill((a << 24) | edge, 1.2f, (a << 24) | fill);
		if (c.gem) {
			// Gem: wide middle, narrower crown on top, small point below. Spins by swapping x/z width.
			double sw = Math.abs(Math.cos(t * c.spin * 0.5 + c.phase));
			double wx = size * (0.55 + 0.45 * sw), wz = size * (1.0 - 0.45 * sw);
			box(c.x, c.y, c.z, wx, size * 0.35, wz, style);
			box(c.x, c.y + size * 0.3, c.z, wx * 0.6, size * 0.25, wz * 0.6, style);
			box(c.x, c.y - size * 0.32, c.z, wx * 0.3, size * 0.3, wz * 0.3, style);
			return;
		}
		if (spriteCoin(new Vec3(c.x, c.y, c.z), 1.15 * fade(fade), t * c.spin * 0.5 + c.phase, fade)) return;
		classicCoin(new Vec3(c.x, c.y, c.z), 0.17 * fade(fade), t * c.spin + c.phase, 1, fade);
	}

	/** Custom coin picture (Packs tab), if one is picked. size 1 = normal. */
	private static boolean spriteCoin(Vec3 p, double size, double spin, double fade) {
		CustomTextures.Sprite s = CustomTextures.coin();
		if (s == null) return false;
		int a = (int) (255 * fade * fx.funCoinOpacity / 100.0);
		CustomTextures.draw(s, p, 0.24 * size * fx.funCoinSize / 100.0, spin, camPos, fx.funCoinHue, 0xFFFFFF, a);
		return true;
	}

	private static double fade(double fade) {
		return 0.4 + 0.6 * fade;
	}

	/** Coin colors after the Hue setting. */
	private static int coinFace() {
		return GemModels.hueShift(0xFFD21E, fx.funCoinHue);
	}

	private static int coinRim() {
		return GemModels.hueShift(0xB8860B, fx.funCoinHue);
	}

	/** Classic coin: face spins around the vertical axis; two crossed boxes give it rounded corners. */
	private static void classicCoin(Vec3 p, double size, double ang, double scale, double fade) {
		size *= scale * fx.funCoinSize / 100.0;
		int a = (int) (255 * fade * fx.funCoinOpacity / 100.0);
		if (a <= 4) return;
		GizmoStyle style = GizmoStyle.strokeAndFill((a << 24) | coinRim(), 1.2f, (a << 24) | coinFace());
		double thin = size * 0.12;
		double wx = Math.max(thin, size * Math.abs(Math.cos(ang)));
		double wz = Math.max(thin, size * Math.abs(Math.sin(ang)) * 0.999);
		if (wx > wz) wz = thin; else wx = thin;
		box(p.x, p.y, p.z, wx, size * 0.62, wz, style);
		box(p.x, p.y, p.z, wx > thin ? wx * 0.62 : thin, size, wz > thin ? wz * 0.62 : thin, style);
	}

	/** 3D looks: coins (classic or round) and cut gems in the proc's gemstone color. */
	private static void drawModel(Burst b, Coin c, double t, double collect, Vec3 collectTo, Vec3 cam) {
		Vec3 p = new Vec3(c.x, c.y, c.z);
		double shrink = 1;
		if (collect > 0) {
			double e = collect * collect; // ease in: slow start, then zip into you
			p = p.lerp(collectTo, e);
			shrink = 1 - 0.85 * e;
		}
		if (c.tier < 0) {
			if (spriteCoin(p, c.scale * shrink, t * c.spin * 0.5 + c.phase, 1)) return;
			if (fx.funCoinStyle == 1) {
				double size = 0.075 * c.scale * shrink * fx.funCoinSize / 100.0;
				int a = (int) (255 * fx.funCoinOpacity / 100.0);
				GemModels.drawCoin(p, size, t * c.spin * 0.8 + c.phase, 0.25 * Math.sin(c.tipPhase), coinFace(),
						coinRim(), a, cam);
			} else {
				classicCoin(p, 0.17 * shrink, t * c.spin + c.phase, c.scale, 1);
			}
			return;
		}
		double size = GEM_SIZE[c.tier] * c.scale * shrink;
		double yaw = t * (c.hero ? 1.6 : c.spin * 0.35) + c.phase;
		double tip = c.hero ? 0.12 * Math.sin(t * 2) : 0.35 * Math.sin(t * 2.2 + c.tipPhase);
		int a = (int) (255 * fx.funGemOpacity / 100.0);
		CustomTextures.Sprite gs = CustomTextures.gem(b.gemType);
		if (gs != null) {
			int tint = CustomTextures.gemTinted(b.gemType) ? b.gemRgb : 0xFFFFFF;
			CustomTextures.draw(gs, p, size * 2.3, yaw, cam, 0, tint, a);
		} else {
			GemModels.drawGem(c.tier, p, size, yaw, tip, b.gemRgb, a, cam);
		}
		// Flawless / Perfect twinkle now and then.
		if (c.tier >= GemModels.FLAWLESS && collect < 0.5) {
			double tw = Math.sin(t * 7 + c.phase * 5);
			if (tw > 0.75) {
				double s = size * 0.35 * (tw - 0.75) * 4;
				Vec3 q = p.add(size * 0.5 * Math.cos(c.phase * 3), size * 0.6, size * 0.5 * Math.sin(c.phase * 3));
				Gizmos.cuboid(new AABB(q.x - s, q.y - s * 0.15, q.z - s * 0.15, q.x + s, q.y + s * 0.15, q.z + s * 0.15),
						GizmoStyle.fill(0xE0FFFFFF));
				Gizmos.cuboid(new AABB(q.x - s * 0.15, q.y - s, q.z - s * 0.15, q.x + s * 0.15, q.y + s, q.z + s * 0.15),
						GizmoStyle.fill(0xE0FFFFFF));
			}
		}
	}

	/** The 5x Perfect gem: shoots up above the block, then floats there, bobbing. */
	private static void heroStep(Burst b, Coin c, double t) {
		double rise = Math.min(1, t / 0.6);
		rise = 1 - (1 - rise) * (1 - rise) * (1 - rise);
		c.x = b.origin.x;
		c.z = b.origin.z;
		// Floats just under the text.
		c.y = b.origin.y + 0.65 * rise + 0.06 * Math.sin(t * 2.5);
	}

	private static void box(double x, double y, double z, double w, double h, double d, GizmoStyle style) {
		Gizmos.cuboid(new AABB(x - w / 2, y - h / 2, z - d / 2, x + w / 2, y + h / 2, z + d / 2), style);
	}

	/** 4x/5x: rings sweeping out along the ground and a beam of light shooting up. */
	private static void drawRingsAndBeam(Burst b, double t, double fade, int m) {
		int rings = m >= 5 ? 3 : 1;
		for (int i = 0; i < rings; i++) {
			double rt = t - i * 0.25;
			if (rt < 0 || rt > 1.0) continue;
			double radius = 0.3 + rt * (m >= 5 ? 4.5 : 3.0);
			int a = (int) (220 * (1 - rt));
			int col = m >= 5 ? hsv((float) (t * 0.8 + i * 0.33), 0.7f, 1f) : lerpColor(0xD070FF, 0xFF70D0, rt);
			Gizmos.circle(new Vec3(b.origin.x, b.origin.y - 0.45, b.origin.z), (float) radius,
					GizmoStyle.stroke((a << 24) | col, 3f));
		}
		double beamT = Math.min(1, t / 0.25);
		double height = (m >= 5 ? 14 : 8) * beamT;
		double beamFade = Math.clamp(1.6 - t / 1.2, 0, 1) * fade;
		if (beamFade <= 0) return;
		int lines = m >= 5 ? 6 : 3;
		for (int i = 0; i < lines; i++) {
			double ang = t * 2.5 + i * Math.PI * 2 / lines;
			double r = 0.12 + 0.05 * Math.sin(t * 9 + i);
			Vec3 base = b.origin.add(Math.cos(ang) * r, -0.3, Math.sin(ang) * r);
			int col = m >= 5 ? hsv((float) (t * 0.7 + (double) i / lines), 0.65f, 1f) : (i % 2 == 0 ? 0xD070FF : 0xFFFFFF);
			int a = (int) (200 * beamFade);
			Gizmos.line(base, base.add(0, height, 0), (a << 24) | col, m >= 5 ? 4f : 3f);
		}
	}

	/** 3x+: little twinkling stars around the text. */
	private static void drawSparkles(Burst b, double t, double fade) {
		for (double[] s : b.sparkles) {
			double tw = Math.sin(t * s[4] + s[3]);
			if (tw < 0.2) continue;
			Vec3 p = b.origin.add(s[0] * 0.9, 0.9 + s[1], s[2] * 0.9);
			double size = 0.03 + 0.05 * tw;
			int col = Math.min(b.mult, 5) >= 5 ? hsv((float) (s[3] + t), 0.5f, 1f) : 0xFFFFFF;
			int a = (int) (255 * fade * tw);
			Gizmos.cuboid(new AABB(p.x - size, p.y - size, p.z - size, p.x + size, p.y + size, p.z + size),
					GizmoStyle.fill((a << 24) | col)).setAlwaysOnTop();
		}
	}

	/** Per-character color: given character index and count. */
	interface CharColor {
		int at(int index, int count);
	}

	/** Per-character extra offset perpendicular to the baseline (font pixels). */
	interface CharWave {
		double at(int index);
	}

	/**
	 * Draws text as separate characters along a tilted baseline (text gizmos can't be rotated), so it can
	 * tilt, wave and be colored per letter. Always faces the camera.
	 */
	static void drawTilted(String s, Vec3 center, float scale, double tilt, net.minecraft.client.Camera camera,
			int alpha, CharColor color, CharWave wave) {
		net.minecraft.client.gui.Font font = Minecraft.getInstance().font;
		org.joml.Vector3fc l = camera.leftVector();
		org.joml.Vector3fc u = camera.upVector();
		Vec3 right = new Vec3(-l.x(), -l.y(), -l.z());
		Vec3 up = new Vec3(u.x(), u.y(), u.z());
		double px = scale / 16.0; // one font pixel in blocks
		double cos = Math.cos(tilt), sin = Math.sin(tilt);
		Vec3 along = right.scale(cos).add(up.scale(sin));
		Vec3 perp = right.scale(-sin).add(up.scale(cos));
		// Text hangs down from its anchor: lift by half a line so it's centered.
		Vec3 start = center.add(up.scale(3.5 * px));
		int total = font.width(s);
		int adv = 0;
		int n = s.length();
		TextGizmo.Style base = TextGizmo.Style.forColorAndCentered(0xFFFFFFFF).withScale(scale);
		for (int i = 0; i < n; i++) {
			String ch = String.valueOf(s.charAt(i));
			int w = font.width(ch);
			if (!Character.isWhitespace(s.charAt(i))) {
				double x = (adv + w / 2.0 - total / 2.0) * px;
				double y = wave == null ? 0 : wave.at(i) * px;
				Vec3 p = start.add(along.scale(x)).add(perp.scale(y));
				int col = (alpha << 24) | (color.at(i, n) & 0xFFFFFF);
				Gizmos.billboardText(ch, p, TextGizmo.Style.forColorAndCentered(col).withScale(base.scale()))
						.setAlwaysOnTop();
			}
			adv += w;
		}
	}

	public static final String[] RAINBOW_MODES = {"Off", "Flowing", "Cycling", "Sparkle"};

	/** Rainbow color (ARGB) for letter i in a rainbow mode (0 = off: returns 0). */
	private static int rainbowColor(int mode, int speedPct, int spreadPct, int i, double t) {
		if (mode == 0) return 0;
		double speed = speedPct / 100.0;
		double spread = spreadPct / 100.0;
		double h = switch (mode) {
			case 2 -> t * 0.5 * speed + i * 0.015 * spread; // whole text shifts color together
			case 3 -> { // sparkle: every letter jumps to a new color now and then, with white glints
				long step = (long) Math.floor(t * 7 * speed + i * 0.37);
				long hash = (step * 0x9E3779B97F4A7C15L + i * 0xC2B2AE3D27D4EB4FL);
				hash ^= hash >>> 29;
				if ((hash & 7) == 0) yield -1.0;
				yield (hash >>> 11) % 1000 / 1000.0;
			}
			default -> t * 0.6 * speed + i * 0.07 * spread; // colors flow across the letters
		};
		return h < 0 ? 0xFFFFFFFF : 0xFF000000 | hsv((float) (h - Math.floor(h)), 0.75f, 1f);
	}
	/**
	 * Applies the text color settings: rainbow (per letter), or a custom hue that keeps the original's brightness
	 * and white shines/flashes. Automatic = the original colors.
	 */
	private static CharColor styled(CharColor original, double t) {
		if (fx.funRainbow > 0) {
			return (i, n) -> rainbowColor(fx.funRainbow, fx.funRainbowSpeed, fx.funRainbowSpread, i, t) & 0xFFFFFF;
		}
		if (fx.funTextHue > 0) {
			float hue = fx.funTextHue / 360f;
			return (i, n) -> {
				int rgb = original.at(i, n);
				float[] hsb = java.awt.Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, null);
				return java.awt.Color.HSBtoRGB(hue, hsb[1] < 0.15f ? hsb[1] : 0.75f, hsb[2]) & 0xFFFFFF;
			};
		}
		return original;
	}

	private static void drawText(Burst b, double t, double fade, net.minecraft.client.Camera camera) {
		Vec3 cam = camera.position();
		int m = Math.min(b.mult, 5);
		double rise = Math.min(1.0, t / 0.6);
		rise = 1 - (1 - rise) * (1 - rise); // ease out
		Vec3 pos = b.origin.add(0, 0.6 + 0.45 * rise, 0);
		double dist = Math.sqrt(pos.distanceToSqr(cam));
		// Pop in bigger, then settle (bouncier for big procs).
		double pop = t < 0.18 ? 1.0 + (0.18 - t) * (m >= 4 ? 5 : 3) : 1.0 + (m >= 3 ? 0.04 * Math.sin(t * 7) : 0);
		float scale = (float) (TextGizmo.Style.DEFAULT_SCALE * Math.max(0.6, dist / 7.0) * (1.0 + 0.2 * (m - 1)) * pop
				* fx.funTextSize / 100.0);
		int a = Math.max(8, (int) (255 * fade));
		double tilt = b.tilt;
		// 4x: a little shake at the start; 5x: tilt rocks back and forth.
		Vec3 shake = Vec3.ZERO;
		if (m == 4 && t < 0.6) {
			double k = (0.6 - t) * 0.04;
			shake = new Vec3((RANDOM.nextDouble() - 0.5) * k, (RANDOM.nextDouble() - 0.5) * k, (RANDOM.nextDouble() - 0.5) * k);
		}
		if (m >= 5) tilt = b.tilt * Math.cos(t * 3.0);
		pos = pos.add(shake);

		// Coin line
		CharColor coinColor = m >= 5
				? (i, n) -> hsv((float) (t * 0.5 + i * 0.06), 0.45f, 1f)
				: (i, n) -> 0xFFD700;
		drawTilted(b.coinsText, pos, scale, tilt, camera, a, styled(coinColor, t), null);
		if (m < 2) return;

		// Title line: "Nx PRISTINE!"
		double lineH = scale * 11 / 16.0;
		Vec3 titlePos = pos.add(0, lineH * 1.05, 0);
		float titleScale = scale * 1.15f;
		String title = m + "x PRISTINE" + (m >= 5 ? "!!!" : m == 4 ? "!!" : "!");
		CharColor titleColor = switch (m) {
			case 2 -> (i, n) -> 0x55FF55;
			// 3x: aqua with a white shine sweeping across.
			case 3 -> (i, n) -> {
				double sweep = (t * 1.6 % 1.6) * n - i;
				return lerpColor(0x55FFFF, 0xFFFFFF, 1 - Math.abs(sweep) / 2.0);
			};
			// 4x: purple to pink gradient, pulsing.
			case 4 -> (i, n) -> lerpColor(0xB050FF, 0xFF60C0, (double) i / Math.max(1, n - 1) * 0.7 + 0.3 * Math.sin(t * 6));
			default -> (i, n) -> hsv((float) (t * 0.8 + i * 0.07), 0.8f, 1f);
		};
		CharWave titleWave = switch (m) {
			case 2 -> null;
			case 3 -> i -> 1.2 * Math.sin(t * 8 - i * 0.6);
			case 4 -> i -> 1.8 * Math.sin(t * 10 - i * 0.7);
			default -> i -> 2.6 * Math.sin(t * 11 - i * 0.65);
		};
		drawTilted(title, titlePos, titleScale, tilt, camera, a, styled(titleColor, t), titleWave);

		// 4x/5x: a banner line on top.
		if (m >= 4) {
			String banner = m >= 5 ? "★ JACKPOT ★" : "✦ RARE DROP ✦";
			Vec3 bannerPos = titlePos.add(0, lineH * 1.25, 0);
			boolean flash = (int) (t * 6) % 2 == 0;
			CharColor bannerColor = m >= 5
					? (i, n) -> flash ? 0xFFFFFF : 0xFFD700
					: (i, n) -> flash ? 0xFFFFFF : 0xFF80E0;
			drawTilted(banner, bannerPos, scale * (m >= 5 ? 1.3f : 1.05f), -tilt * 0.6, camera, a, styled(bannerColor, t),
					i -> (m >= 5 ? 1.5 : 0.8) * Math.sin(t * 9 + i * 0.8));
		}
	}

	private static final double GRAVITY = 18;

	private static void step(Minecraft mc, Burst b, Coin c, double dt) {
		if (dt <= 0) return;
		c.vy -= GRAVITY * dt;
		double nx = c.x + c.vx * dt, ny = c.y + c.vy * dt, nz = c.z + c.vz * dt;
		if (solid(mc, b, nx, ny, nz)) {
			if (!solid(mc, b, c.x, ny, c.z)) {
				// hit a wall sideways: bounce off it
				c.vx *= -0.4;
				c.vz *= -0.4;
				nx = c.x;
				nz = c.z;
			} else {
				// hit the floor / ceiling: bounce, lose speed
				c.vy = c.vy < 0 ? -c.vy * 0.35 : 0;
				if (Math.abs(c.vy) < 0.8) c.vy = 0;
				c.vx *= 0.6;
				c.vz *= 0.6;
				ny = c.y;
			}
		}
		c.x = nx;
		c.y = ny;
		c.z = nz;
	}

	/** Solid block at that point (ignoring the block the coins came out of). */
	private static boolean solid(Minecraft mc, Burst b, double x, double y, double z) {
		BlockPos p = BlockPos.containing(x, y, z);
		if (p.equals(b.originBlock)) return false;
		BlockState s = mc.level.getBlockState(p);
		return !s.getCollisionShape(mc.level, p).isEmpty();
	}

	public static String formatCoins(long coins) {
		if (coins >= 1_000_000_000L) return String.format(Locale.ROOT, "%.2fB", coins / 1e9);
		if (coins >= 1_000_000L) return String.format(Locale.ROOT, "%.2fM", coins / 1e6);
		if (coins >= 100_000L) return String.format(Locale.ROOT, "%.1fk", coins / 1e3);
		return String.format(Locale.ROOT, "%,d", coins);
	}

	// ---------------------------------------------------------------- sounds

	private record QueuedSound(int tick, SoundEvent event, float pitch, float volume) {}

	private static final List<QueuedSound> SOUNDS = new ArrayList<>();
	private static int soundTick;

	private static void queue(int delay, SoundEvent e, float pitch, float volume) {
		// Consecutive procs: everything a proc queues is pitched up together (Minecraft caps pitch at 2).
		SOUNDS.add(new QueuedSound(soundTick + delay, e, Math.min(2f, pitch * pitchUp), volume * master()));
	}

	public static final String[] SOUND_PROFILES = {"Classic", "Arcade", "Chimes", "Casino", "Bricks", "Winter"};
	/** Winter is played from recordings (icicles, frost, sleigh bells); the other styles are made of game sounds. */
	private static final int WINTER = 5;

	/** Plays from your own pack, or from the Winter recordings if that's the style. False = neither has this sound. */
	private static boolean playPack(String pack, int profile, float volume, float pitch, String... chain) {
		return CustomSounds.play(pack, volume, pitch, chain)
				|| profile == WINTER && CustomSounds.play(CustomSounds.WINTER, volume, pitch, chain);
	}

	private static final net.minecraft.resources.Identifier GLASS_BREAK = SoundEvents.GLASS_BREAK.location();
	/** What Hypixel plays when you break a gemstone: not at the gemstone, but in the block you're standing in. */
	private static final net.minecraft.resources.Identifier HYPIXEL_GEM_BREAK = SoundEvents.AMETHYST_BLOCK_BREAK.location();
	private static final double AT_YOU_RANGE = 2;
	/** Gemstones breaking further than this from you keep their normal sound. */
	private static final double BREAK_SOUND_RANGE = 8;

	/**
	 * Called for every sound about to play. If it's a gemstone breaking near you and the custom break sound is on,
	 * plays the profile's break sound instead and returns true (so the normal sound is skipped). Gemstones are told
	 * by the block, not by the sound: any "block.(something).break" where a gemstone is or just was. Other glass keeps
	 * its own sound. Hypixel's own gemstone sound plays at your feet, so that one counts while you're mining gemstones.
	 * With "Mute glass" on, neither glass nor gemstones breaking are ever heard.
	 */
	public static boolean replaceBreakSound(net.minecraft.client.resources.sounds.SoundInstance sound) {
		FxConfig cfg = FxConfig.get();
		if (!cfg.on() || !cfg.funPristine || playingBreak || !isBreakSound(sound)) return false;
		BlockPos pos = BlockPos.containing(sound.getX(), sound.getY(), sound.getZ());
		if (!isHypixelGemBreak(sound) && !ProcTracker.gemAt(pos)) return cfg.muteGlassBreak && GLASS_BREAK.equals(sound.getIdentifier());
		if (!cfg.funBreakSound || !cfg.funSounds) return cfg.muteGlassBreak;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return cfg.muteGlassBreak;
		if (mc.player.position().distanceToSqr(sound.getX(), sound.getY(), sound.getZ()) > BREAK_SOUND_RANGE * BREAK_SOUND_RANGE) {
			return cfg.muteGlassBreak;
		}
		// One break can make two sounds (yours and the server's): replace both, but play ours once.
		long now = System.currentTimeMillis();
		if (pos.asLong() == lastBreakPos && now - lastBreakAt < 100) return true;
		lastBreakPos = pos.asLong();
		lastBreakAt = now;
		playingBreak = true;
		try {
			playBreak(mc, sound.getX(), sound.getY(), sound.getZ(), cfg.funSoundPack, cfg.funSoundProfile);
		} finally {
			playingBreak = false;
		}
		return true;
	}

	/** The mod's own break sound is being started: leave it alone. */
	private static boolean playingBreak;
	private static long lastBreakPos = Long.MIN_VALUE;
	private static long lastBreakAt;
	private static boolean isHypixelGemBreak(net.minecraft.client.resources.sounds.SoundInstance sound) {
		if (!HYPIXEL_GEM_BREAK.equals(sound.getIdentifier()) || !ProcTracker.minedGemLately()) return false;
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null
				&& mc.player.position().distanceToSqr(sound.getX(), sound.getY(), sound.getZ()) <= AT_YOU_RANGE * AT_YOU_RANGE;
	}

	private static boolean isBreakSound(net.minecraft.client.resources.sounds.SoundInstance sound) {
		if (HYPIXEL_GEM_BREAK.equals(sound.getIdentifier())) return true; // whatever volume slider the server picks
		if (sound.getSource() != net.minecraft.sounds.SoundSource.BLOCKS) return GLASS_BREAK.equals(sound.getIdentifier());
		String path = sound.getIdentifier().getPath();
		return path.startsWith("block.") && path.endsWith(".break");
	}

	/** Pentatonic notes, so random break notes always sound nice together. */
	private static final int[] PENTATONIC = {6, 8, 10, 13, 15, 18, 20, 22};

	private static void playBreak(Minecraft mc, double x, double y, double z, String pack, int profile) {
		float vol = master();
		if (vol <= 0) return;
		if (playPack(pack, profile, 0.8f, 1f, "break")) return;
		int n = PENTATONIC[RANDOM.nextInt(PENTATONIC.length)];
		switch (profile) {
			case 1 -> { // Arcade
				at(mc, nb(SoundEvents.NOTE_BLOCK_BIT), note(n), 0.55f * vol, x, y, z);
				at(mc, nb(SoundEvents.NOTE_BLOCK_HAT), 1.4f, 0.35f * vol, x, y, z);
			}
			case 2 -> { // Chimes
				at(mc, SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f + RANDOM.nextFloat() * 0.5f, 0.9f * vol, x, y, z);
				at(mc, nb(SoundEvents.NOTE_BLOCK_CHIME), note(n), 0.35f * vol, x, y, z);
			}
			case 4 -> { // Bricks: a little plastic brick snapping apart
				at(mc, SoundEvents.BAMBOO_WOOD_BREAK, 1.6f + RANDOM.nextFloat() * 0.35f, 0.8f * vol, x, y, z);
				at(mc, SoundEvents.ITEM_FRAME_REMOVE_ITEM, 1.5f + RANDOM.nextFloat() * 0.3f, 0.35f * vol, x, y, z);
				at(mc, SoundEvents.SCAFFOLDING_BREAK, 1.8f, 0.3f * vol, x, y, z);
			}
			case 3 -> { // Casino
				at(mc, SoundEvents.ITEM_PICKUP, 1.1f + RANDOM.nextFloat() * 0.5f, 0.5f * vol, x, y, z);
				at(mc, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.5f + RANDOM.nextFloat() * 0.4f, 0.25f * vol, x, y, z);
			}
			default -> { // Classic: crystal crunch with a tiny shimmer
				at(mc, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.95f + RANDOM.nextFloat() * 0.3f, 0.9f * vol, x, y, z);
				at(mc, SoundEvents.AMETHYST_BLOCK_CHIME, 1.4f + RANDOM.nextFloat() * 0.4f, 0.4f * vol, x, y, z);
			}
		}
	}

	private static void at(Minecraft mc, SoundEvent e, float pitch, float volume, double x, double y, double z) {
		mc.getSoundManager().play(new SimpleSoundInstance(e, net.minecraft.sounds.SoundSource.BLOCKS, volume,
				Math.clamp(pitch, 0.5f, 2f),
				RANDOM, x, y, z));
	}

	/** Note block pitch for note n (0..24, 12 = middle). */
	private static float note(int n) {
		return (float) Math.pow(2, (n - 12) / 12.0);
	}

	private static SoundEvent nb(net.minecraft.core.Holder<SoundEvent> h) {
		return h.value();
	}

	/** Plays notes one after another: notes[i] at delays[i]. */
	private static void melody(SoundEvent e, int[] notes, int[] delays, float volume) {
		for (int i = 0; i < notes.length; i++) queue(delays[i], e, note(notes[i]), volume);
	}

	private static void chord(int delay, SoundEvent e, float volume, int... notes) {
		for (int n : notes) queue(delay, e, note(n), volume);
	}

	private static void clinks(int count, int spread, float volume) {
		for (int i = 0; i < count; i++) {
			int d = spread * i / Math.max(1, count);
			float pitch = 0.9f + 0.9f * i / count + RANDOM.nextFloat() * 0.15f;
			queue(d, i % 3 == 0 ? SoundEvents.ITEM_PICKUP : SoundEvents.EXPERIENCE_ORB_PICKUP, Math.min(2f, pitch), volume);
		}
	}

	private static void queueSounds(int mult) {
		FxConfig s = FxConfig.get();
		if (!s.funSounds || s.funVolume <= 0) return;
		int m = Math.min(mult, 5);
		boolean custom = playPack(s.funSoundPack, s.funSoundProfile, 1f, pitchUp, CustomSounds.procChain(m));
		if (custom) return;
		switch (s.funSoundProfile) {
			case 1 -> arcade(m);
			case 2 -> chimes(m);
			case 3 -> casino(m);
			case 4 -> bricks(m);
			default -> classic(m);
		}
	}

	/** Bricks: little plastic clacks and stud-like tinks. */
	private static void studs(int count, int spread, int startNote, float volume) {
		SoundEvent tink = nb(SoundEvents.NOTE_BLOCK_XYLOPHONE);
		for (int i = 0; i < count; i++) {
			int d = spread * i / Math.max(1, count);
			queue(d, tink, note(Math.min(24, startNote + i * 12 / Math.max(1, count) + RANDOM.nextInt(3))), volume);
			if (i % 2 == 0) queue(d, SoundEvents.ITEM_FRAME_REMOVE_ITEM, 1.6f + RANDOM.nextFloat() * 0.3f, volume * 0.4f);
		}
	}

	/** Bricks tumbling down: clacks at random pitches. */
	private static void tumble(int count, int spread, float volume) {
		for (int i = 0; i < count; i++) {
			queue(RANDOM.nextInt(Math.max(1, spread)), i % 3 == 0 ? SoundEvents.SCAFFOLDING_BREAK : SoundEvents.BAMBOO_WOOD_BREAK,
					1.3f + RANDOM.nextFloat() * 0.6f, volume);
		}
	}

	private static void bricks(int m) {
		SoundEvent iron = nb(SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE);
		queue(0, SoundEvents.BAMBOO_WOOD_BREAK, 1.5f, 0.9f);
		studs(3 + 3 * m, 4 + 4 * m, 12, 0.75f);
		if (m >= 3) chord(4 * m, iron, 0.7f, 12, 16, 19);
		if (m >= 4) {
			tumble(8, 16, 0.6f);
			queue(4 * m + 2, SoundEvents.COPPER_BULB_TURN_ON, 1.4f, 0.8f);
		}
		if (m >= 5) {
			studs(20, 30, 14, 0.7f);
			melody(iron, new int[] {12, 16, 19, 24}, new int[] {30, 32, 34, 36}, 0.85f);
			tumble(12, 30, 0.5f);
		}
	}

	/** Retro 8-bit blips; big procs play a little fanfare. */
	private static void arcade(int m) {
		SoundEvent bit = nb(SoundEvents.NOTE_BLOCK_BIT);
		switch (m) {
			case 1 -> melody(bit, new int[] {17, 22}, new int[] {0, 2}, 0.7f);
			case 2 -> melody(bit, new int[] {17, 22, 24}, new int[] {0, 2, 4}, 0.8f);
			case 3 -> {
				melody(bit, new int[] {12, 16, 19, 24}, new int[] {0, 2, 4, 6}, 0.85f);
				queue(6, nb(SoundEvents.NOTE_BLOCK_PLING), note(24), 0.6f);
			}
			case 4 -> {
				melody(bit, new int[] {12, 16, 19, 24, 19, 24}, new int[] {0, 1, 2, 3, 5, 6}, 0.9f);
				chord(9, nb(SoundEvents.NOTE_BLOCK_PLING), 0.8f, 12, 16, 19, 24);
				queue(9, nb(SoundEvents.NOTE_BLOCK_BASS), note(0), 1f);
				queue(9, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2f, 0.8f);
			}
			default -> {
				// "da-da-da-daaa, da-da-DAAA!"
				melody(bit, new int[] {12, 12, 12, 16, 14, 16, 19, 24}, new int[] {0, 3, 6, 9, 15, 18, 21, 24}, 1f);
				melody(nb(SoundEvents.NOTE_BLOCK_BASS), new int[] {0, 0, 4, 7}, new int[] {0, 9, 15, 24}, 0.9f);
				chord(24, nb(SoundEvents.NOTE_BLOCK_PLING), 0.9f, 12, 16, 19, 24);
				queue(24, SoundEvents.PLAYER_LEVELUP, 1.0f, 0.8f);
				queue(30, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.0f, 0.7f);
				chord(34, nb(SoundEvents.NOTE_BLOCK_BELL), 0.75f, 19, 24);
				queue(34, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.5f, 0.8f);
			}
		}
	}

	/** Soft, sparkly chimes and bells. */
	private static void chimes(int m) {
		SoundEvent chime = nb(SoundEvents.NOTE_BLOCK_CHIME);
		SoundEvent bell = nb(SoundEvents.NOTE_BLOCK_BELL);
		switch (m) {
			case 1 -> {
				queue(0, chime, note(19), 0.7f);
				queue(0, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 0.9f);
			}
			case 2 -> {
				melody(chime, new int[] {19, 23}, new int[] {0, 3}, 0.8f);
				queue(0, SoundEvents.AMETHYST_BLOCK_CHIME, 1.3f, 1f);
			}
			case 3 -> {
				melody(chime, new int[] {12, 16, 19, 24}, new int[] {0, 3, 6, 9}, 0.85f);
				queue(0, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 1f);
				queue(5, SoundEvents.AMETHYST_BLOCK_CHIME, 1.5f, 1f);
			}
			case 4 -> {
				chord(0, bell, 0.8f, 12, 16, 19);
				melody(chime, new int[] {24, 21, 19, 16, 14, 12, 16, 19, 24}, new int[] {4, 6, 8, 10, 12, 14, 18, 20, 22}, 0.75f);
				queue(2, SoundEvents.BELL_RESONATE, 1.2f, 0.6f);
				queue(0, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 1f);
			}
			default -> {
				queue(0, SoundEvents.BEACON_ACTIVATE, 1.4f, 0.9f);
				chord(0, bell, 0.9f, 12, 16, 19, 24);
				int[] up = {12, 14, 16, 19, 21, 24, 21, 19, 16, 19, 21, 24};
				int[] when = new int[up.length];
				for (int i = 0; i < up.length; i++) when[i] = 3 + i * 2;
				melody(chime, up, when, 0.8f);
				chord(28, bell, 1f, 12, 16, 19, 24);
				queue(28, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.4f, 1f);
				queue(30, SoundEvents.ENCHANTMENT_TABLE_USE, 1.2f, 0.8f);
				queue(34, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.2f, 0.6f);
			}
		}
	}

	/** Slot machine: lots of coins; 5x is a coin waterfall + jackpot. */
	private static void casino(int m) {
		SoundEvent pling = nb(SoundEvents.NOTE_BLOCK_PLING);
		SoundEvent cow = nb(SoundEvents.NOTE_BLOCK_COW_BELL);
		switch (m) {
			case 1 -> clinks(4, 6, 0.6f);
			case 2 -> {
				clinks(8, 12, 0.6f);
				queue(10, pling, note(19), 0.7f);
			}
			case 3 -> {
				clinks(12, 18, 0.6f);
				melody(pling, new int[] {12, 16, 19}, new int[] {12, 15, 18}, 0.75f);
			}
			case 4 -> {
				clinks(20, 30, 0.6f);
				melody(cow, new int[] {19, 19, 24}, new int[] {0, 4, 8}, 0.9f);
				melody(pling, new int[] {12, 16, 19, 24, 24}, new int[] {16, 18, 20, 22, 26}, 0.85f);
				queue(26, SoundEvents.PLAYER_LEVELUP, 1.4f, 0.6f);
			}
			default -> {
				clinks(40, 50, 0.55f);
				melody(cow, new int[] {19, 19, 19, 24}, new int[] {0, 3, 6, 9}, 1f);
				melody(pling, new int[] {12, 16, 19, 24, 19, 24}, new int[] {14, 16, 18, 20, 24, 26}, 0.9f);
				queue(10, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1f, 0.8f);
				queue(26, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1f, 0.8f);
				queue(30, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1f, 0.8f);
				chord(32, nb(SoundEvents.NOTE_BLOCK_BELL), 0.75f, 19, 24);
				queue(32, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.5f, 0.8f);
			}
		}
	}

	/** The original sound set, with extra flair for 4x / 5x. */
	private static void classic(int m) {
		// Coin clinks, climbing in pitch; more of them for bigger procs.
		int clinks = 3 + 2 * m;
		for (int i = 0; i < clinks; i++) {
			float pitch = 0.9f + 0.9f * i / clinks + RANDOM.nextFloat() * 0.1f;
			queue(i * 2, SoundEvents.EXPERIENCE_ORB_PICKUP, Math.min(2f, pitch), 0.6f);
		}
		queue(0, SoundEvents.TRIAL_SPAWNER_EJECT_ITEM, 1.2f, 0.8f);
		if (m >= 2) {
			queue(1, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0f, 0.9f);
			queue(4, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.33f, 0.9f);
		}
		if (m >= 3) {
			queue(7, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.6f, 0.9f);
			queue(2, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 1.0f);
		}
		if (m >= 4) {
			queue(10, SoundEvents.NOTE_BLOCK_BELL.value(), 1.5f, 0.9f);
			queue(3, SoundEvents.VAULT_EJECT_ITEM, 1.0f, 1.0f);
			queue(0, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.1f, 1.0f);
			chord(12, nb(SoundEvents.NOTE_BLOCK_BELL), 0.8f, 12, 16, 19);
		}
		if (m >= 5) {
			queue(6, SoundEvents.PLAYER_LEVELUP, 1.2f, 0.8f);
			chord(12, nb(SoundEvents.NOTE_BLOCK_BELL), 0.75f, 19, 24);
				queue(12, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.5f, 0.8f);
			queue(0, SoundEvents.TOTEM_USE, 1.3f, 0.35f);
			queue(16, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.0f, 0.7f);
		}
	}

	/** Every client tick: play queued sounds. */
	public static void tick(Minecraft mc) {
		soundTick++;
		if (SOUNDS.isEmpty()) return;
		for (Iterator<QueuedSound> it = SOUNDS.iterator(); it.hasNext(); ) {
			QueuedSound s = it.next();
			if (s.tick() > soundTick) continue;
			it.remove();
			mc.getSoundManager().play(SimpleSoundInstance.forUI(s.event(), s.pitch(), s.volume()));
		}
	}

	public static void clear() {
		BURSTS.clear();
		SOUNDS.clear();
	}
}
