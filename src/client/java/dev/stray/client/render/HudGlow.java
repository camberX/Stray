package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.ShadowLook;
import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * A soft glow around the HUD elements, drawn behind each one. Around a panel it only falls
 * outward, so the panel keeps its own look; behind plain text it is a faint cloud. Its look is one
 * setting for all of them, and the HUD editor turns it off for single elements.
 */
public final class HudGlow {
	public static final String[] COLORS = {"Accent", "Custom", "Two colours"};
	public static final int CUSTOM = 1;
	public static final int TWO = 2;
	public static final int MIN_SIZE = 4;
	public static final int MAX_SIZE = 30;
	/** Behind text a glow covers what you read against, so it is fainter there. */
	private static final float BEHIND_TEXT = 0.55f;

	private HudGlow() {
	}

	/** Whether this element glows. */
	public static boolean on(HudLayout.Id id) {
		StrayConfig config = StrayConfig.get();
		return config.hudGlow && !config.hudNoGlow.contains(id.name());
	}

	/** The HUD editor's switch. With the feature off, switching one on makes only that one glow. */
	public static void set(HudLayout.Id id, boolean on) {
		StrayConfig config = StrayConfig.get();
		if (on && !config.hudGlow) {
			config.hudGlow = true;
			List<String> others = new ArrayList<>();
			for (HudLayout.Id other : HudLayout.Id.values()) {
				others.add(other.name());
			}
			config.hudNoGlow = others;
		}
		config.hudNoGlow.remove(id.name());
		if (!on) {
			config.hudNoGlow.add(id.name());
		}
	}

	/** Behind an element about to be drawn at {@code box}, when it is plain text. Panels draw theirs themselves. */
	static void draw(GuiGraphicsExtractor graphics, HudLayout.Box box) {
		if (!on(box.id()) || hasPanel(box.id())) {
			return;
		}
		ShadowLook.glow(graphics, box.x(), box.y(), box.w(), box.h(), SignatureLook.WINDOW_R * HudLayout.scale(box.id()),
			StrayConfig.get().hudGlowSize, shade(box.id(), BEHIND_TEXT));
	}

	/**
	 * Around a panel of the element being drawn. Call it right before the panel, with the panel's
	 * own bounds and corner radius, so the glow follows its outline exactly.
	 */
	public static void around(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, float alpha) {
		HudLayout.Id id = HudChrome.element();
		if (id == null || !on(id)) {
			return;
		}
		float[] s = GuiDraw.snap(graphics, x, y, w, h);
		float scale = GuiDraw.poseScale(graphics);
		// It starts under the one-pixel outline, so no gap shows between the two on the curves.
		float under = GuiDraw.pixel() / scale;
		float r = Math.min(radius, Math.min(s[2], s[3]) * 0.5f);
		ShadowLook.halo(graphics, s[0] + under, s[1] + under, s[2] - under * 2f, s[3] - under * 2f, Math.max(0f, r - under),
			StrayConfig.get().hudGlowSize / scale + under, shade(id, alpha));
	}

	/** The element's glow colour right now, with its strength as the alpha. */
	private static int shade(HudLayout.Id id, float alpha) {
		StrayConfig config = StrayConfig.get();
		double seconds = System.nanoTime() / 1_000_000_000.0 * config.hudGlowSpeed;
		int argb = color(config, id, seconds);
		float strength = config.hudGlowStrength * alpha * (argb >>> 24) / 255f;
		if (config.hudGlowBreathe) {
			strength *= 0.7f + 0.3f * (float) Math.cos(seconds * Math.PI);
		}
		return Theme.withAlpha(argb, Math.round(Math.max(0f, Math.min(1f, strength)) * 255f));
	}

	private static int color(StrayConfig config, HudLayout.Id id, double seconds) {
		PlayerHud.Stat stat = config.hudGlowStats ? PlayerHud.stat(id) : null;
		if (stat != null) {
			return config.argbField(stat.color);
		}
		return switch (config.hudGlowMode) {
			case CUSTOM -> config.hudGlowColor;
			case TWO -> {
				float t = 0.5f - 0.5f * (float) Math.cos(seconds * Math.PI * 0.5);
				int alpha = Math.round((config.hudGlowColor >>> 24) * (1f - t) + (config.hudGlowColor2 >>> 24) * t);
				yield alpha << 24 | Theme.mix(config.hudGlowColor & 0xFFFFFF, config.hudGlowColor2 & 0xFFFFFF, t) & 0xFFFFFF;
			}
			default -> SignatureLook.accent();
		};
	}

	/** Whether the element draws something solid the glow goes around; the rest is plain text. */
	private static boolean hasPanel(HudLayout.Id id) {
		return switch (id) {
			case CRYSTAL_MAP, DUNGEON_MAP, F7_TITLE, F7_LIGHTNING, F7_TERMINAL, F7_LEAPED -> true;
			case P3_START, AUTO_HOTBAR, M4_TIMER, M4_BEAR, M4_SPLITS, M4_STUN, M4_TAC, M4_RABBITS, M4_OVERKILL, M4_MOBS -> false;
			case RUN_SPLITS -> StrayConfig.get().runSplitsPanel;
			case INVENTORY -> StrayConfig.get().inventoryHudBlur && HudLayout.background(id);
			default -> HudLayout.background(id);
		};
	}
}
