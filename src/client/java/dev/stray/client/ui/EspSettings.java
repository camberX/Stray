package dev.stray.client.ui;

import dev.stray.Edition;
import dev.stray.client.config.EntityKind;
import dev.stray.client.config.EntityVisuals;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.GlowBlurRadius;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.MiningWorldRenderer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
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
	private static final Set<String> UNFOLDED = new HashSet<>();

	/** Where and how a row is drawn. */
	record Pen(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, float x, float w, int mouseX, int mouseY) {
	}

	private interface Draw {
		float at(Pen pen, float y);
	}

	private record Row(int rows, Draw draw) {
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
	static boolean draw(StrayScreen.Feature feature, Pen pen, float y) {
		EspSettings settings = of(feature);
		if (settings == null) {
			return false;
		}
		for (Row row : settings.rows) {
			y = row.draw.at(pen, y);
		}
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
		style(kind, v);
		String field = kind.name() + ".";
		if ((on & EntityVisuals.GLOW) != 0) {
			color("Glow color", field + "glow");
		}
		if ((on & EntityVisuals.HAZE) != 0 && !Edition.LEGIT) {
			color("Haze color", field + "haze");
			color("Haze outline", field + "hazeOutline");
			slider("Outline width", String.format(Locale.ROOT, "%.1f", v.hazeWidth), (v.hazeWidth - 1f) / 7f, t -> v.hazeWidth = Math.round((1f + t * 7f) * 2f) / 2f);
		}
		if ((on & EntityVisuals.PATTERN) != 0) {
			choice("pattern-" + kind, "Pattern", PATTERNS, Math.round(v.shaderStyleIndex()), i -> v.shaderStyle = PATTERNS[i].toLowerCase(Locale.ROOT));
			color("Pattern color", field + "pattern");
			color("Pattern outline", field + "patternOutline");
		}
		if ((on & EntityVisuals.BOX) != 0) {
			color("Box color", field + "box");
		}
		throughWalls(v.throughWalls(), v::setThroughWalls);
		if (kind == EntityKind.STAR) {
			toggle("Bats too", config.starMobBats, b -> config.starMobBats = b);
			toggle("Fels too", config.starMobFels, b -> config.starMobFels = b);
		}
		more(kind.name(), () -> {
			if ((on & EntityVisuals.GLOW) != 0) {
				float span = GlowBlurRadius.MAX - GlowBlurRadius.MIN;
				slider("Glow size", String.format(Locale.ROOT, "%.0f", v.glowRadius), (v.glowRadius - GlowBlurRadius.MIN) / span, t -> v.glowRadius = GlowBlurRadius.MIN + t * span);
			}
			if ((on & EntityVisuals.HAZE) != 0 && !Edition.LEGIT) {
				percent("Blur", v.hazeBlur, t -> v.hazeBlur = t);
				percent("Haze strength", v.hazeAmount, t -> v.hazeAmount = t);
			}
			if ((on & EntityVisuals.PATTERN) != 0) {
				slider("Pattern strength", whole(v.shaderSmoke), (v.shaderSmoke - 0.10f) / 1.40f, t -> v.shaderSmoke = 0.10f + t * 1.40f);
				slider("Pattern line width", whole(v.shaderOutline), (v.shaderOutline - 0.15f) / 1.35f, t -> v.shaderOutline = 0.15f + t * 1.35f);
				toggle("Pattern silhouette", v.shaderSilhouette, b -> v.shaderSilhouette = b);
			}
			if ((on & EntityVisuals.BOX) != 0) {
				slider("Box range", v.boxRange + "m", (v.boxRange - 16) / 80f, t -> v.boxRange = 16 + Math.round(t * 80f));
				slider("Box line width", String.format(Locale.ROOT, "%.1f", v.boxWidth), (v.boxWidth - 1f) / 5f, t -> v.boxWidth = 1f + t * 5f);
				slider("Box fill", whole(v.boxFill), v.boxFill / 0.55f, t -> v.boxFill = t * 0.55f);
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
		dev.stray.client.dungeon.SecretWaypoints.Type[] types = dev.stray.client.dungeon.SecretWaypoints.Type.values();
		String[] names = new String[types.length];
		for (int i = 0; i < types.length; i++) {
			names[i] = types[i].label;
		}
		pick("secrettypes", "Secrets to show", names, i -> types[i].on(), i -> config.secretWaypointTypes ^= 1 << i);
		throughWalls(config.secretWaypointThroughWalls, b -> config.secretWaypointThroughWalls = b);
		more("secrets", () -> {
			for (dev.stray.client.dungeon.SecretWaypoints.Type type : types) {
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
		slider("Outline width", width == 0f ? "Off" : String.format(Locale.ROOT, "%.1f", width), width / 8f, t -> setWidth.accept(Math.round(t * 16f) / 2f));
		percent("Blur", blur, setBlur);
		percent("Haze strength", haze, setHaze);
		percent("Edge glow", glow, setGlow);
	}

	private void commissions(StrayConfig config) {
		choice("commissionstyle", "Style", MINING_STYLES, Math.floorMod(config.titaniumEspStyle + 1, 4), i -> config.titaniumEspStyle = Math.floorMod(i - 1, 4));
		throughWalls(config.titaniumEspThroughWalls, b -> config.titaniumEspThroughWalls = b);
		toggle("Gemstones too", config.commissionEspGems, b -> config.commissionEspGems = b);
		toggle("Titanium without a commission", config.titaniumEspAll, b -> config.titaniumEspAll = b);
		more("commissions", () -> {
			color("Titanium in range", "commissionEspReachColor");
			row(pen -> pen.screen.colorRow(pen.graphics, pen.font, pen.x, pen.y0, pen.w, pen.mouseX, pen.mouseY, "Titanium out of range", config.titaniumEspRgb, StrayScreen.PickerTarget.TITANIUM));
			if (!Edition.LEGIT) {
				color("Titanium behind walls", "commissionEspHiddenColor");
			}
			slider("Range", config.titaniumEspRange + "m", (config.titaniumEspRange - 24) / 56f, t -> config.titaniumEspRange = 24 + Math.round(t * 56f));
		});
	}

	private void gemstones(StrayConfig config) {
		dev.stray.client.mining.GemstoneTracker.Gem[] gems = dev.stray.client.mining.GemstoneTracker.Gem.values();
		String[] names = new String[gems.length];
		for (int i = 0; i < gems.length; i++) {
			names[i] = gems[i].label;
		}
		choice("gemstonestyle", "Style", MINING_STYLES, Math.floorMod(config.gemstoneEspStyle + 1, 4), i -> config.gemstoneEspStyle = Math.floorMod(i - 1, 4));
		throughWalls(config.gemstoneEspThroughWalls, b -> config.gemstoneEspThroughWalls = b);
		toggle("Only for my commission", config.gemstoneEspCommission, b -> config.gemstoneEspCommission = b);
		if (!config.gemstoneEspCommission || all) {
			pick("gems", "Gemstones to show", names, i -> (config.gemstoneEspGems & gems[i].bit()) != 0, i -> config.gemstoneEspGems ^= gems[i].bit());
		}
		more("gemstones", () -> {
			slider("Opacity", whole(config.gemstoneEspOpacity), (config.gemstoneEspOpacity - 0.05f) / 0.85f, t -> config.gemstoneEspOpacity = 0.05f + Math.round(t * 85f) / 100f);
			slider("Range", config.gemstoneEspRange + "m", (config.gemstoneEspRange - 8) / 56f, t -> config.gemstoneEspRange = 8 + Math.round(t * 56f));
		});
	}

	private void slayer(dev.stray.client.config.SlayerSettings s) {
		choice("slayerstyle", "Style", new String[] {"Outline", "Box", "Both"}, Math.clamp(s.espStyle, 0, 2), i -> s.espStyle = i);
		toggle("Boss", s.bossGlow, b -> s.bossGlow = b);
		slayerColor("Boss color", "boss", s.bossGlow);
		toggle("Mini-bosses", s.miniHighlight, b -> s.miniHighlight = b);
		slayerColor("Mini-boss color", "mini", s.miniHighlight || s.miniLine);
		toggle("Egg sacs", s.eggSacs, b -> s.eggSacs = b);
		slayerColor("Egg sac color", "eggSac", s.eggSacs);
		toggle("Drops on ground", s.itemsOnGround, b -> s.itemsOnGround = b);
		if (s.itemsOnGround || all) {
			slider("Drops worth at least", StrayScreen.coinsLabel(s.itemsMinPrice), s.itemsMinPrice / 1_000_000f, t -> s.itemsMinPrice = StrayScreen.snapInt(t * 1_000_000f, 0, 1_000_000, 5_000));
		}
		more("slayer", () -> {
			toggle("Line to boss", s.bossLine, b -> s.bossLine = b);
			slayerColor("Boss line color", "bossLine", s.bossLine);
			toggle("Line to mini-boss", s.miniLine, b -> s.miniLine = b);
			slider("Line width", String.valueOf(s.lineWidth), (s.lineWidth - 1) / 9f, t -> s.lineWidth = StrayScreen.snapInt(1 + t * 9f, 1, 10, 1));
			toggle("Invincible Tarantula", s.invincible, b -> s.invincible = b);
			slayerColor("Invincible color", "invincible", s.invincible);
			toggle("Outline fill", s.outlineFill, b -> s.outlineFill = b);
			int level = dev.stray.client.slayer.SlayerWorld.fillLevel(s.fillOpacity);
			slider("Outline fill opacity", 20 + 15 * level + "%", level / 3f, t -> s.fillOpacity = 0.2f + 0.15f * Math.round(t * 3f));
			slider("Box opacity", whole(s.boxOpacity), (s.boxOpacity - 0.05f) / 0.85f, t -> s.boxOpacity = 0.05f + t * 0.85f);
		});
	}

	// ------------------------------------------------------------------ rows

	private interface One {
		float draw(At pen);
	}

	/** A pen at the height of a row. */
	private record At(StrayScreen screen, GuiGraphicsExtractor graphics, Font font, float x, float y0, float w, int mouseX, int mouseY) {
	}

	private void row(One one) {
		rows(1, one);
	}

	private void rows(int count, One one) {
		rows.add(new Row(count, (pen, y) -> one.draw(new At(pen.screen, pen.graphics, pen.font, pen.x, y, pen.w, pen.mouseX, pen.mouseY))));
	}

	private void toggle(String label, boolean on, Consumer<Boolean> set) {
		row(p -> p.screen.toggle(p.graphics, p.font, p.x, p.y0, p.w, p.mouseX, p.mouseY, label, on, set));
	}

	/** Stray Legit only draws what you could see anyway, so it has no such switch. */
	private void throughWalls(boolean on, Consumer<Boolean> set) {
		if (!Edition.LEGIT) {
			toggle("Through walls", on, set);
		}
	}

	private void color(String label, String field) {
		row(p -> p.screen.argbColor(p.graphics, p.font, p.x, p.y0, p.w, p.mouseX, p.mouseY, label, field));
	}

	private void slayerColor(String label, String key, boolean shown) {
		if (shown || all) {
			row(p -> p.screen.slayerColor(p.graphics, p.font, p.x, p.y0, p.w, p.mouseX, p.mouseY, label, key));
		}
	}

	private void slider(String label, String value, float at, Consumer<Float> set) {
		row(p -> p.screen.slider(p.graphics, p.font, p.x, p.y0, p.w, label, value, at, set));
	}

	/** 0 to 100% in steps of 5, with 0 as off. */
	private void percent(String label, float value, Consumer<Float> set) {
		slider(label, value == 0f ? "Off" : whole(value), value, t -> set.accept(Math.round(t * 20f) / 20f));
	}

	private static String whole(float value) {
		return Math.round(value * 100f) + "%";
	}

	private void choice(String key, String label, String[] options, int selected, IntConsumer pick) {
		rows(StrayScreen.dropdownOpen(key) ? 1 + options.length : 1,
			p -> p.screen.dropdown(p.graphics, p.font, p.x, p.y0, p.w, p.mouseX, p.mouseY, key, label, options, selected, pick));
	}

	private void pick(String key, String label, String[] options, IntPredicate on, IntConsumer flip) {
		rows(StrayScreen.folded(key) ? 1 : 1 + options.length,
			p -> p.screen.pickGroup(p.graphics, p.font, p.x, p.y0, p.w, p.mouseX, p.mouseY, key, label, options, on, flip));
	}

	/** The fine tuning: folded until it is asked for. */
	private void more(String key, Runnable inside) {
		boolean open = UNFOLDED.contains(key);
		row(p -> p.screen.foldRow(p.graphics, p.font, p.x, p.y0, p.w, p.mouseX, p.mouseY, "More settings", open, () -> {
			if (!UNFOLDED.remove(key)) {
				UNFOLDED.add(key);
			}
		}));
		if (open || all) {
			inside.run();
		}
	}
}
