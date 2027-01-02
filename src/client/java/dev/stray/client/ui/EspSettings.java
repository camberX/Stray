package dev.stray.client.ui;

import dev.stray.Edition;
import dev.stray.client.config.EntityKind;
import dev.stray.client.config.EntityVisuals;
import dev.stray.client.config.SlayerSettings;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.SecretWaypoints;
import dev.stray.client.mining.GemstoneTracker;
import dev.stray.client.render.GlowBlurRadius;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.MiningWorldRenderer;
import dev.stray.client.slayer.SlayerWorld;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;

/**
 * The settings of every ESP, all in the same order: how it looks, its colours, through walls, what
 * it shows, and the fine tuning folded away under "More settings". A panel is a list of rows, so its height
 * always matches what is drawn.
 */
final class EspSettings {
	private static final String[] STYLE_NAMES = {"Glow", "Haze fill", "Pattern fill", "Box"};
	private static final String[] PATTERNS = {"Smoke", "Stars", "Portal", "Galaxy"};
	private static final String[] MINING_STYLES = {MiningWorldRenderer.styleLabel(3), MiningWorldRenderer.styleLabel(0), MiningWorldRenderer.styleLabel(1), MiningWorldRenderer.styleLabel(2)};
	private static final String[] GEMS = Arrays.stream(GemstoneTracker.Gem.values()).map(gem -> gem.label).toArray(String[]::new);
	private static final Set<String> UNFOLDED = new HashSet<>();

	private record Row(int rows, Consumer<StrayScreen> draw) {
	}

	private final List<Row> rows = new ArrayList<>();
	/** The menu search reads every label from here, also those not shown right now. */
	private final boolean all = GuiDraw.recorder != null;

	private EspSettings() {
	}

	/** How many rows a feature takes, or -1 when its settings are not made here. */
	static int rows(StrayScreen.Feature feature) {
		EspSettings settings = of(feature);
		int count = 0;
		for (Row row : settings == null ? List.<Row>of() : settings.rows) {
			count += row.rows;
		}
		return settings == null ? -1 : count;
	}

	/** Draws a feature's settings; false when they are not made here. */
	static boolean draw(StrayScreen.Feature feature, StrayScreen screen) {
		EspSettings settings = of(feature);
		if (settings == null) {
			return false;
		}
		settings.rows.forEach(row -> row.draw.accept(screen));
		return true;
	}

	private static EspSettings of(StrayScreen.Feature feature) {
		EspSettings s = new EspSettings();
		StrayConfig config = StrayConfig.get();
		switch (feature) {
			case PLAYER_ESP -> s.entity(EntityKind.PLAYER, config);
			case MOB_ESP -> s.entity(EntityKind.MOB, config);
			case STAR_ESP -> s.entity(EntityKind.STAR, config);
			case WITHER_ESP -> s.entity(EntityKind.WITHER, config);
			case DOOR_ESP -> s.doors(config);
			case SECRET_WAYPOINTS -> s.secrets(config);
			case TITANIUM -> s.commissions(config);
			case GEMSTONE -> s.gemstones(config);
			case SLAYER_ESP -> s.slayer(config.slayer);
			default -> {
				return null;
			}
		}
		return s;
	}

	private void entity(EntityKind kind, StrayConfig config) {
		EntityVisuals v = config.visuals(kind);
		int on = all ? -1 : v.styles();
		boolean glow = (on & EntityVisuals.GLOW) != 0;
		boolean haze = (on & EntityVisuals.HAZE) != 0 && !Edition.LEGIT;
		boolean pattern = (on & EntityVisuals.PATTERN) != 0;
		boolean box = (on & EntityVisuals.BOX) != 0;
		style(kind, v);
		String field = kind.name() + ".";
		if (glow) {
			color("Glow color", field + "glow");
		}
		if (haze) {
			color("Haze color", field + "haze");
			color("Haze outline", field + "hazeOutline");
			row(screen -> screen.slider("Outline width", one(v.hazeWidth), (v.hazeWidth - 1f) / 7f, t -> v.hazeWidth = Math.round((1f + t * 7f) * 2f) / 2f));
		}
		if (pattern) {
			choice("pattern-" + kind, "Pattern", PATTERNS, Math.round(v.shaderStyleIndex()), i -> v.shaderStyle = PATTERNS[i].toLowerCase(Locale.ROOT));
			color("Pattern color", field + "pattern");
			color("Pattern outline", field + "patternOutline");
		}
		if (box) {
			color("Box color", field + "box");
		}
		throughWalls(v.throughWalls(), v::setThroughWalls);
		if (kind == EntityKind.STAR) {
			toggle("Bats too", config.starMobBats, b -> config.starMobBats = b);
			toggle("Fels too", config.starMobFels, b -> config.starMobFels = b);
		}
		more(kind.name(), () -> {
			if (glow) {
				range("Glow size", String.format(Locale.ROOT, "%.0f", v.glowRadius), v.glowRadius, GlowBlurRadius.MIN, GlowBlurRadius.MAX, r -> v.glowRadius = r);
			}
			if (haze) {
				amount("Blur", v.hazeBlur, t -> v.hazeBlur = t);
				amount("Haze strength", v.hazeAmount, t -> v.hazeAmount = t);
			}
			if (pattern) {
				range("Pattern strength", StrayScreen.percent(v.shaderSmoke), v.shaderSmoke, 0.10f, 1.50f, t -> v.shaderSmoke = t);
				range("Pattern line width", StrayScreen.percent(v.shaderOutline), v.shaderOutline, 0.15f, 1.50f, t -> v.shaderOutline = t);
				toggle("Pattern silhouette", v.shaderSilhouette, b -> v.shaderSilhouette = b);
			}
			if (box) {
				steps("Box range", v.boxRange + "m", v.boxRange, 16, 96, r -> v.boxRange = r);
				range("Box line width", one(v.boxWidth), v.boxWidth, 1f, 6f, t -> v.boxWidth = t);
				range("Box fill", StrayScreen.percent(v.boxFill), v.boxFill, 0f, 0.55f, t -> v.boxFill = t);
				if (kind == EntityKind.STAR && !Edition.LEGIT) {
					toggle("Streamproof box", v.boxStreamproof, b -> v.boxStreamproof = b);
					if (v.boxStreamproof || all) {
						toggle("Corners only", v.boxStyle == 1, b -> v.boxStyle = b ? 1 : 0);
						toggle("Dark outline", v.boxOutline, b -> v.boxOutline = b);
						toggle("Name and health", v.boxName, b -> v.boxName = b);
						toggle("Distance", v.boxDistance, b -> v.boxDistance = b);
						toggle("Tracer", v.boxTracer, b -> v.boxTracer = b);
					}
				}
			}
		});
	}

	/** One look at a time. Several from an older config stay on, as an entry of their own, until one is picked. */
	private void style(EntityKind kind, EntityVisuals v) {
		List<String> names = new ArrayList<>();
		List<Integer> masks = new ArrayList<>();
		StringBuilder mix = new StringBuilder();
		int on = v.styles();
		for (int i = 0; i < STYLE_NAMES.length; i++) {
			int style = EntityVisuals.STYLES[i];
			// Patterns share one look between all entities, so only the ones that always had them offer it.
			boolean pattern = kind == EntityKind.PLAYER || kind == EntityKind.MOB || (on & EntityVisuals.PATTERN) != 0;
			if (style == EntityVisuals.HAZE && Edition.LEGIT || style == EntityVisuals.PATTERN && !pattern) {
				continue;
			}
			names.add(STYLE_NAMES[i]);
			masks.add(style);
			if ((on & style) != 0) {
				mix.append(mix.isEmpty() ? "" : " + ").append(STYLE_NAMES[i].replace(" fill", ""));
			}
		}
		if (Integer.bitCount(on) > 1) {
			names.add(mix.toString());
			masks.add(on);
		}
		choice("espstyle-" + kind, "Style", names.toArray(String[]::new), masks.indexOf(on), i -> {
			boolean through = v.throughWalls();
			v.setStyles(masks.get(i));
			if (masks.get(i) != on) {
				v.setThroughWalls(through);
			}
		});
	}

	private void doors(StrayConfig config) {
		color("Color without key", "doorEspColor");
		color("Color with key", "doorEspKeyColor");
		throughWalls(config.doorEspThroughWalls, b -> config.doorEspThroughWalls = b);
		toggle("Blood door too", config.doorEspBlood, b -> config.doorEspBlood = b);
		more("doors", () -> {
			color("Haze without key", "doorEspBlurColor");
			color("Haze with key", "doorEspKeyBlurColor");
			box(config.doorEspWidth, t -> config.doorEspWidth = t, config.doorEspBlur, t -> config.doorEspBlur = t,
				config.doorEspHaze, t -> config.doorEspHaze = t, config.doorEspTint, t -> config.doorEspTint = t);
			toggle("Doors not on the map yet", config.doorEspAll, b -> config.doorEspAll = b);
		});
	}

	private void secrets(StrayConfig config) {
		if (Edition.LEGIT) {
			return;
		}
		SecretWaypoints.Type[] types = SecretWaypoints.Type.values();
		String[] names = new String[types.length];
		for (int i = 0; i < types.length; i++) {
			names[i] = types[i].label;
		}
		pick("secrettypes", "Secrets to show", names, i -> types[i].on(), i -> config.secretWaypointTypes ^= 1 << i);
		throughWalls(config.secretWaypointThroughWalls, b -> config.secretWaypointThroughWalls = b);
		more("secrets", () -> {
			for (SecretWaypoints.Type type : types) {
				if (type.on() || all) {
					color(type.label + " outline", type.color);
					color(type.label + " haze", type.blur);
				}
			}
			box(config.secretWaypointWidth, t -> config.secretWaypointWidth = t, config.secretWaypointBlur, t -> config.secretWaypointBlur = t,
				config.secretWaypointHaze, t -> config.secretWaypointHaze = t, config.secretWaypointTint, t -> config.secretWaypointTint = t);
		});
	}

	/** What the boxes with a haze inside have in common. */
	private void box(float width, Consumer<Float> setWidth, float blur, Consumer<Float> setBlur, float haze, Consumer<Float> setHaze, float glow, Consumer<Float> setGlow) {
		row(screen -> screen.widthSlider(width, setWidth));
		amount("Blur", blur, setBlur);
		amount("Haze strength", haze, setHaze);
		amount("Edge glow", glow, setGlow);
	}

	private void commissions(StrayConfig config) {
		choice("commissionstyle", "Style", MINING_STYLES, Math.floorMod(config.titaniumEspStyle + 1, 4), i -> config.titaniumEspStyle = Math.floorMod(i - 1, 4));
		throughWalls(config.titaniumEspThroughWalls, b -> config.titaniumEspThroughWalls = b);
		toggle("Gemstones too", config.commissionEspGems, b -> config.commissionEspGems = b);
		toggle("Titanium without a commission", config.titaniumEspAll, b -> config.titaniumEspAll = b);
		more("commissions", () -> {
			color("Titanium in range", "commissionEspReachColor");
			row(screen -> screen.colorRow("Titanium out of range", config.titaniumEspRgb, StrayScreen.PickerTarget.TITANIUM));
			if (!Edition.LEGIT) {
				color("Titanium behind walls", "commissionEspHiddenColor");
			}
			steps("Range", config.titaniumEspRange + "m", config.titaniumEspRange, 24, 80, r -> config.titaniumEspRange = r);
		});
	}

	private void gemstones(StrayConfig config) {
		choice("gemstonestyle", "Style", MINING_STYLES, Math.floorMod(config.gemstoneEspStyle + 1, 4), i -> config.gemstoneEspStyle = Math.floorMod(i - 1, 4));
		throughWalls(config.gemstoneEspThroughWalls, b -> config.gemstoneEspThroughWalls = b);
		toggle("Only for my commission", config.gemstoneEspCommission, b -> config.gemstoneEspCommission = b);
		if (!config.gemstoneEspCommission || all) {
			pick("gems", "Gemstones to show", GEMS, i -> (config.gemstoneEspGems & 1 << i) != 0, i -> config.gemstoneEspGems ^= 1 << i);
		}
		more("gemstones", () -> {
			row(screen -> screen.slider("Opacity", StrayScreen.percent(config.gemstoneEspOpacity), (config.gemstoneEspOpacity - 0.05f) / 0.85f, t -> config.gemstoneEspOpacity = 0.05f + Math.round(t * 85f) / 100f));
			steps("Range", config.gemstoneEspRange + "m", config.gemstoneEspRange, 8, 64, r -> config.gemstoneEspRange = r);
		});
	}

	private void slayer(SlayerSettings s) {
		choice("slayerstyle", "Style", new String[] {"Outline", "Box", "Both"}, Math.clamp(s.espStyle, 0, 2), i -> s.espStyle = i);
		toggle("Boss", s.bossGlow, b -> s.bossGlow = b);
		slayerColor("Boss color", "boss", s.bossGlow);
		toggle("Mini-bosses", s.miniHighlight, b -> s.miniHighlight = b);
		slayerColor("Mini-boss color", "mini", s.miniHighlight || s.miniLine);
		toggle("Egg sacs", s.eggSacs, b -> s.eggSacs = b);
		slayerColor("Egg sac color", "eggSac", s.eggSacs);
		toggle("Drops on ground", s.itemsOnGround, b -> s.itemsOnGround = b);
		if (s.itemsOnGround || all) {
			row(screen -> screen.slider("Drops worth at least", StrayScreen.coinsLabel(s.itemsMinPrice), s.itemsMinPrice, 0, 1_000_000, 5_000, v -> s.itemsMinPrice = v));
		}
		more("slayer", () -> {
			toggle("Line to boss", s.bossLine, b -> s.bossLine = b);
			slayerColor("Boss line color", "bossLine", s.bossLine);
			toggle("Line to mini-boss", s.miniLine, b -> s.miniLine = b);
			steps("Line width", String.valueOf(s.lineWidth), s.lineWidth, 1, 10, v -> s.lineWidth = v);
			toggle("Invincible Tarantula", s.invincible, b -> s.invincible = b);
			slayerColor("Invincible color", "invincible", s.invincible);
			toggle("Outline fill", s.outlineFill, b -> s.outlineFill = b);
			int level = SlayerWorld.fillLevel(s.fillOpacity);
			row(screen -> screen.slider("Outline fill opacity", 20 + 15 * level + "%", level / 3f, t -> s.fillOpacity = 0.2f + 0.15f * Math.round(t * 3f)));
			range("Box opacity", StrayScreen.percent(s.boxOpacity), s.boxOpacity, 0.05f, 0.9f, t -> s.boxOpacity = t);
		});
	}

	// ------------------------------------------------------------------ rows

	private static String one(float value) {
		return String.format(Locale.ROOT, "%.1f", value);
	}

	private void row(Consumer<StrayScreen> draw) {
		rows.add(new Row(1, draw));
	}

	private void toggle(String label, boolean on, Consumer<Boolean> set) {
		row(screen -> screen.toggle(label, on, set));
	}

	/** Stray Legit only draws what you could see anyway, so it has no such switch. */
	private void throughWalls(boolean on, Consumer<Boolean> set) {
		if (!Edition.LEGIT) {
			toggle("Through walls", on, set);
		}
	}

	private void color(String label, String field) {
		row(screen -> screen.argbColor(label, field));
	}

	private void slayerColor(String label, String key, boolean shown) {
		if (shown || all) {
			row(screen -> screen.slayerColor(label, key));
		}
	}

	private void range(String label, String text, float value, float min, float max, Consumer<Float> set) {
		row(screen -> screen.rangeSlider(label, text, value, min, max, set));
	}

	private void steps(String label, String text, int value, int min, int max, IntConsumer set) {
		row(screen -> screen.stepSlider(label, text, value, min, max, 1, set));
	}

	/** 0 to 100% in steps of 5, with 0 as off. */
	private void amount(String label, float value, Consumer<Float> set) {
		row(screen -> screen.amountSlider(label, value, set));
	}

	private void choice(String key, String label, String[] options, int selected, IntConsumer pick) {
		rows.add(new Row(StrayScreen.dropdownOpen(key) ? 1 + options.length : 1, screen -> screen.dropdown(key, label, options, selected, pick)));
	}

	private void pick(String key, String label, String[] options, IntPredicate on, IntConsumer flip) {
		rows.add(new Row(StrayScreen.folded(key) ? 1 : 1 + options.length, screen -> screen.pickGroup(key, label, options, on, flip)));
	}

	/** The fine tuning: folded until it is asked for. */
	private void more(String key, Runnable inside) {
		boolean open = UNFOLDED.contains(key);
		row(screen -> screen.foldRow("More settings", open, () -> {
			if (!UNFOLDED.remove(key)) {
				UNFOLDED.add(key);
			}
		}));
		if (open || all) {
			inside.run();
		}
	}
}
