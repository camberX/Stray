package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.hud.PlayerStats;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import java.util.Arrays;
import java.util.Locale;

/**
 * Player HUD: each SkyBlock stat as its own small element (an icon, the number and a bar under
 * it), placed and scaled on its own in the HUD editor. The bar is the game's own boss bar in the
 * stat's colour; what a hit took stays on it in another colour for a moment.
 */
public final class PlayerHud {
	public enum Stat {
		HEALTH("Health", "\uE87D", "playerHudHealthColor", HudLayout.Id.PLAYER_HEALTH),
		DEFENSE("Defense", "\uE9E0", "playerHudDefenseColor", HudLayout.Id.PLAYER_DEFENSE),
		MANA("Mana", "\uE798", "playerHudManaColor", HudLayout.Id.PLAYER_MANA),
		OVERFLOW("Overflow mana", "\uE91C", "playerHudOverflowColor", HudLayout.Id.PLAYER_OVERFLOW),
		VITALITY("Vitality", "\uEB4C", "playerHudVitalityColor", HudLayout.Id.PLAYER_VITALITY),
		EFFECTIVE("Effective HP", "\uE1D5", "playerHudEffectiveColor", HudLayout.Id.PLAYER_EFFECTIVE),
		SPEED("Speed", "\uE566", "playerHudSpeedColor", HudLayout.Id.PLAYER_SPEED),
		STACKS("Armor stacks", "\uE53B", "playerHudStacksColor", HudLayout.Id.PLAYER_STACKS),
		SKILL("Skill XP", "\uE8E5", "playerHudSkillColor", HudLayout.Id.PLAYER_SKILL);

		public final String label;
		private final String icon;
		/** Its colour's field in the config. */
		public final String color;
		private final HudLayout.Id id;

		Stat(String label, String icon, String color, HudLayout.Id id) {
			this.label = label;
			this.icon = icon;
			this.color = color;
			this.id = id;
		}

		public int bit() {
			return 1 << ordinal();
		}

		public boolean on() {
			return (StrayConfig.get().playerHudStats & bit()) != 0;
		}
	}

	private static final Stat[] STATS = Stat.values();
	/** Beside the hotbar, from the bottom up. */
	private static final Stat[] LEFT = {Stat.HEALTH, Stat.DEFENSE, Stat.EFFECTIVE, Stat.VITALITY};
	private static final Stat[] RIGHT = {Stat.MANA, Stat.OVERFLOW, Stat.SPEED, Stat.STACKS};
	public static final String[] LABELS = Arrays.stream(STATS).map(stat -> stat.label).toArray(String[]::new);

	/** What the player HUD can hide, in the bit order of {@code playerHudHide}. */
	public static final String[] HIDE = {"Stats in the action bar", "Hearts", "Absorption hearts", "Armor", "Food", "Air bubbles"};
	public static final int HIDE_ACTION_BAR = 1;
	public static final int HIDE_HEARTS = 1 << 1;
	public static final int HIDE_ABSORPTION = 1 << 2;
	public static final int HIDE_ARMOR = 1 << 3;
	public static final int HIDE_FOOD = 1 << 4;
	public static final int HIDE_AIR = 1 << 5;

	private static final float ICON_W = 12f;
	private static final float TEXT_H = 10f;
	/** The game's boss bar sprites: 182 by 5, in white so they take any colour. */
	private static final Identifier BAR = Identifier.withDefaultNamespace("boss_bar/white_progress");
	private static final Identifier BAR_BACK = Identifier.withDefaultNamespace("boss_bar/white_background");
	private static final int BAR_W = 182;
	private static final int BAR_H = 5;
	private static final float PAD = 4f;
	private static final float LOW = 0.3f;

	/** A gauge as drawn: it glides to its value, and the pale part follows later. */
	private static final class Gauge {
		private float shown;
		private float trail;
		private long dropAt;
		private long drawnAt;
	}

	private static final Gauge[] GAUGES = new Gauge[STATS.length];
	private static long lastFrame;

	static {
		for (int i = 0; i < GAUGES.length; i++) {
			GAUGES[i] = new Gauge();
		}
	}

	private PlayerHud() {
	}

	// ------------------------------------------------------------------ action bar and vanilla bars

	/** An action bar message about to show: reads it, and returns what should show. */
	public static Component onActionBar(Component message) {
		StrayConfig config = StrayConfig.get();
		if (!config.playerHudEnabled) {
			return message;
		}
		PlayerStats.Hide hide = (config.playerHudHide & HIDE_ACTION_BAR) == 0 ? PlayerStats.Hide.NOTHING : new PlayerStats.Hide(
			Stat.HEALTH.on(), Stat.DEFENSE.on(), Stat.MANA.on(), Stat.OVERFLOW.on(), Stat.VITALITY.on(), Stat.STACKS.on(), Stat.SKILL.on());
		return PlayerStats.read(message, hide);
	}

	/** Whether one of the game's own bars is hidden, in SkyBlock only. */
	public static boolean hides(int what) {
		StrayConfig config = StrayConfig.get();
		return config.playerHudEnabled && (config.playerHudHide & what) != 0 && SkyblockLocation.inSkyblock;
	}

	// ------------------------------------------------------------------ layout

	/** The stat an element shows, or null when it is another element. */
	static Stat stat(HudLayout.Id id) {
		for (Stat stat : STATS) {
			if (stat.id == id) {
				return stat;
			}
		}
		return null;
	}

	static StrayConfig.HudSlot slot(HudLayout.Id id) {
		return StrayConfig.get().playerHudSlots.computeIfAbsent(stat(id).name(), key -> new StrayConfig.HudSlot());
	}

	static boolean enabled(HudLayout.Id id) {
		return StrayConfig.get().playerHudEnabled && stat(id).on();
	}

	static boolean background(Stat stat) {
		return (StrayConfig.get().playerHudBackground & stat.bit()) != 0;
	}

	static void setBackground(Stat stat, boolean on) {
		StrayConfig config = StrayConfig.get();
		config.playerHudBackground = on ? config.playerHudBackground | stat.bit() : config.playerHudBackground & ~stat.bit();
	}

	static float width(HudLayout.Id id, Font font) {
		Stat stat = stat(id);
		// Every digit as wide as a 0, so the element doesn't jitter as the number changes.
		float w = font.width(MenuFont.hudText(Text.zeroDigits(value(stat) + max(stat))));
		return w + (StrayConfig.get().playerHudIcons ? ICON_W : 0f) + (background(stat) ? PAD * 2f : 0f);
	}

	static float height(HudLayout.Id id) {
		return TEXT_H + (StrayConfig.get().playerHudBar ? BAR_H + 1f : 0f) + (background(stat(id)) ? PAD * 2f - 1f : 0f);
	}

	/** Left of the hotbar what keeps you alive, right of it the rest, the skill over the middle. */
	static float defaultX(HudLayout.Id id, int guiW, float w) {
		return switch (stat(id)) {
			case HEALTH, DEFENSE, EFFECTIVE, VITALITY -> guiW * 0.5f - 126f - w;
			case SKILL -> (guiW - w) * 0.5f;
			default -> guiW * 0.5f + 126f;
		};
	}

	static float defaultY(HudLayout.Id id, int guiH, float h) {
		if (id == HudLayout.Id.PLAYER_SKILL) {
			return guiH - 86f - h;
		}
		Stat[] column = switch (stat(id)) {
			case HEALTH, DEFENSE, EFFECTIVE, VITALITY -> LEFT;
			default -> RIGHT;
		};
		float y = guiH - 6f - h;
		for (Stat other : column) {
			if (other.id == id) {
				break;
			}
			if (other.on()) {
				y -= height(other.id) * HudLayout.scale(other.id) + 5f;
			}
		}
		return y;
	}

	// ------------------------------------------------------------------ values

	private static boolean sample() {
		return HudLayout.editorOpen() && !PlayerStats.fresh();
	}

	/** Whether there is anything to show; the HUD editor always shows all of them. */
	private static boolean shown(Stat stat) {
		if (HudLayout.editorOpen()) {
			return true;
		}
		return PlayerStats.fresh() && switch (stat) {
			case OVERFLOW -> PlayerStats.overflow > 0;
			case VITALITY -> PlayerStats.maxVitality > 0;
			case STACKS -> PlayerStats.stacks > 0;
			case SKILL -> !PlayerStats.skill.isEmpty();
			default -> true;
		};
	}

	private static String value(Stat stat) {
		boolean sample = sample();
		return switch (stat) {
			case HEALTH -> number(sample ? 3452 : PlayerStats.health);
			case DEFENSE -> number(sample ? 5001 : PlayerStats.defense);
			case MANA -> number(sample ? 2452 : PlayerStats.mana);
			case OVERFLOW -> number(sample || PlayerStats.overflow == 0 ? 600 : PlayerStats.overflow);
			case VITALITY -> number(sample || PlayerStats.maxVitality == 0 && HudLayout.editorOpen() ? 82 : PlayerStats.vitality);
			case EFFECTIVE -> compact(sample ? 176_000 : PlayerStats.effectiveHealth());
			case SPEED -> number(sample ? 400 : PlayerStats.speed());
			case STACKS -> number(sample || PlayerStats.stacks == 0 ? 10 : PlayerStats.stacks);
			case SKILL -> sample || PlayerStats.skill.isEmpty() ? "+12.5 Combat (1,234/5,000)" : PlayerStats.skill;
		};
	}

	/** "/max" after the value, or nothing. */
	private static String max(Stat stat) {
		if (!StrayConfig.get().playerHudMax) {
			return "";
		}
		boolean sample = sample();
		return switch (stat) {
			case HEALTH -> "/" + number(sample ? 3452 : PlayerStats.maxHealth);
			case MANA -> "/" + number(sample ? 2452 : PlayerStats.maxMana);
			case VITALITY -> "/" + number(PlayerStats.maxVitality == 0 ? 122 : PlayerStats.maxVitality);
			default -> "";
		};
	}

	/** How full the bar is; stats without a maximum have a full one. */
	private static float part(Stat stat) {
		if (sample()) {
			return stat == Stat.SKILL ? 0.25f : stat == Stat.VITALITY ? 0.67f : 1f;
		}
		return switch (stat) {
			case HEALTH -> ratio(PlayerStats.health, PlayerStats.maxHealth);
			case MANA -> ratio(PlayerStats.mana, PlayerStats.maxMana);
			case VITALITY -> ratio(PlayerStats.vitality, PlayerStats.maxVitality);
			case SKILL -> PlayerStats.skillPart;
			default -> 1f;
		};
	}

	private static float ratio(int value, int max) {
		return max <= 0 ? 1f : Mth.clamp(value / (float) max, 0f, 1f);
	}

	private static String number(int value) {
		return String.format(Locale.ROOT, "%,d", value);
	}

	private static String compact(int value) {
		if (value >= 1_000_000) {
			return String.format(Locale.ROOT, "%.2fM", value / 1_000_000f);
		}
		return value >= 10_000 ? String.format(Locale.ROOT, "%.1fk", value / 1_000f) : number(value);
	}

	// ------------------------------------------------------------------ drawing

	public static void extract(GuiGraphicsExtractor graphics) {
		if (!StrayConfig.get().playerHudEnabled || VanillaHud.hidden()) {
			return;
		}
		long now = System.nanoTime();
		float seconds = Math.min(0.1f, (now - lastFrame) / 1_000_000_000f);
		lastFrame = now;
		Font font = Minecraft.getInstance().font;
		for (Stat stat : STATS) {
			if (stat.on() && shown(stat)) {
				HudLayout.apply(graphics, font, stat.id, () -> draw(graphics, font, stat, now, seconds));
			}
		}
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font, Stat stat, long now, float seconds) {
		StrayConfig config = StrayConfig.get();
		float x = 0f;
		float y = 0f;
		float w = width(stat.id, font);
		if (background(stat)) {
			HudChrome.panel(graphics, 0f, 0f, w, height(stat.id));
			x = PAD;
			y = PAD - 0.5f;
			w -= PAD * 2f;
		}
		float part = part(stat);
		int color = config.argbField(stat.color);
		if (stat == Stat.HEALTH && !sample()) {
			if (PlayerStats.health > PlayerStats.maxHealth) {
				color = config.playerHudOverhealColor;
			} else if (config.playerHudPulse && part < LOW) {
				float wave = 0.5f + 0.5f * (float) Math.cos(now / 1_000_000_000.0 * Math.PI * 2.5);
				color = fade(color, 0.45f + 0.55f * wave);
			}
		}

		float tx = x;
		if (config.playerHudIcons) {
			// As dark as the game's own text shadow next to it.
			GuiDraw.icon(graphics, font, stat.icon, x + 1f, y + 1f, color & 0xFF000000 | color >> 2 & 0x3F3F3F);
			GuiDraw.icon(graphics, font, stat.icon, x, y, color);
			tx += ICON_W;
		}
		Component value = MenuFont.hudText(value(stat));
		GuiDraw.text(graphics, font, value, tx, y + 1f, color, true);
		String max = max(stat);
		if (!max.isEmpty()) {
			GuiDraw.text(graphics, font, MenuFont.hudText(max), tx + font.width(value), y + 1f, darker(color), true);
		}
		if (config.playerHudBar) {
			bar(graphics, GAUGES[stat.ordinal()], part, x, y + TEXT_H + 1f, Math.round(w), color, now, seconds);
		}
	}

	private static void bar(GuiGraphicsExtractor graphics, Gauge gauge, float part, float x, float y, int w, int color, long now, float seconds) {
		if (now - gauge.drawnAt > 1_000_000_000L) {
			// Back after a while: start where it is instead of gliding there.
			gauge.shown = part;
			gauge.trail = part;
		}
		gauge.drawnAt = now;
		if (part < gauge.shown - 0.002f && gauge.trail <= gauge.shown + 0.002f) {
			gauge.dropAt = now;
		}
		gauge.shown += (part - gauge.shown) * Math.min(1f, seconds * 18f);
		if (gauge.trail < gauge.shown) {
			gauge.trail = gauge.shown;
		} else if (now - gauge.dropAt > 300_000_000L) {
			gauge.trail += (gauge.shown - gauge.trail) * Math.min(1f, seconds * 6f);
		}
		int full = Math.round(w * gauge.shown);
		int lost = Math.round(w * gauge.trail);
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		strip(graphics, BAR_BACK, 0, w, w, color);
		strip(graphics, BAR, full, lost, w, StrayConfig.get().playerHudLostColor);
		strip(graphics, BAR, 0, full, w, color);
		graphics.pose().popMatrix();
	}

	/**
	 * The part of a bar sprite from {@code from} to {@code to}, for a bar {@code w} wide. A bar is
	 * far shorter than the sprite, so its right half comes from the sprite's right end, cap included.
	 */
	private static void strip(GuiGraphicsExtractor graphics, Identifier sprite, int from, int to, int w, int color) {
		int half = w / 2;
		piece(graphics, sprite, from, Math.min(to, half), 0, color);
		piece(graphics, sprite, Math.max(from, half), to, BAR_W - w, color);
	}

	private static void piece(GuiGraphicsExtractor graphics, Identifier sprite, int from, int to, int shift, int color) {
		if (to > from) {
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, BAR_W, BAR_H, Math.max(0, from + shift), 0, from, 0, to - from, BAR_H, color);
		}
	}

	/** The maximum: the stat's colour, a step back from the value. */
	private static int darker(int argb) {
		return argb & 0xFF000000 | (argb >> 16 & 0xFF) * 3 / 4 << 16 | (argb >> 8 & 0xFF) * 3 / 4 << 8 | (argb & 0xFF) * 3 / 4;
	}

	private static int fade(int argb, float by) {
		return Math.round((argb >>> 24) * by) << 24 | argb & 0xFFFFFF;
	}
}
