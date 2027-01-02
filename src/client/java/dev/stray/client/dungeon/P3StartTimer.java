package dev.stray.client.dungeon;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.HudLayout;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.ui.MenuLayouts;
import dev.stray.client.ui.PanelLook;
import dev.stray.client.ui.SignatureLook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

import java.util.Locale;

/**
 * F7/M7 P3 start timer, after Blade Addons' Term Start Timer (CC0): Storm dying (the wither
 * hurt sound at volume 15, pitch 1 during P2) starts a 3 second countdown in server ticks
 * (60 ticks, counted like NoammAddons), until P3 begins.
 */
public final class P3StartTimer {
	private static final int TOTAL_TICKS = 60;
	/** How the time is written, in the order of the setting's dropdown. */
	public static final String[] FORMATS = {"1.85s", "1.8s", "Ticks"};
	private static final float SIZE = 3f;
	private static final float NUMBER_H = 8f * SIZE;
	private static final int LABEL = 0xFFC9CED4;
	private static final String P2_START = "[BOSS] Storm: Pathetic Maxor, just like expected.";
	private static final String P3_START = "[BOSS] Goldor: Who dares trespass into my domain?";

	private static boolean inP2;
	private static boolean stormDead;
	private static int ticks = TOTAL_TICKS;

	private P3StartTimer() {
	}

	public static void onChat(String plain) {
		if (P2_START.equals(plain)) {
			reset();
			inP2 = true;
		} else if (P3_START.equals(plain)) {
			inP2 = false;
		}
	}

	public static void onSound(SoundEvent sound, float volume, float pitch) {
		if (inP2 && !stormDead && sound == SoundEvents.WITHER_HURT && volume == 15.0f && pitch == 1.0f) {
			stormDead = true;
			ticks = TOTAL_TICKS;
		}
	}

	public static void serverTick() {
		if (stormDead && ticks > 0) {
			ticks--;
			if (StrayConfig.get().p3StartSound && StrayConfig.get().p3StartTimer && running() && ticks <= 20 && ticks % 5 == 0) {
				Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT.value(), 1.4f, 0.7f));
			}
		}
	}

	public static void reset() {
		inP2 = false;
		stormDead = false;
		ticks = TOTAL_TICKS;
	}

	private static boolean running() {
		return inP2 && stormDead && ticks > 0 && SkyblockLocation.inDungeon;
	}

	private static String text(int left) {
		return switch (format()) {
			case 1 -> String.format(Locale.ROOT, "%.1fs", left * 0.05);
			case 2 -> Integer.toString(left);
			default -> String.format(Locale.ROOT, "%.2fs", left * 0.05);
		};
	}

	private static int format() {
		return Mth.clamp(StrayConfig.get().p3StartFormat, 0, FORMATS.length - 1);
	}

	private static String label() {
		return StrayConfig.get().p3StartLabel.trim();
	}

	/** As wide as the widest time, so the number stays in place while it counts. */
	public static float width(Font font) {
		float digit = digit(font);
		float number = switch (format()) {
			case 1 -> digit * 2 + big(font, ".") + big(font, "s");
			case 2 -> digit * 2;
			default -> digit * 3 + big(font, ".") + big(font, "s");
		};
		return Math.max(number, font.width(MenuFont.hudText(label())));
	}

	public static float height() {
		return label().isEmpty() ? NUMBER_H : NUMBER_H + 10f;
	}

	private static boolean minecraft() {
		return StrayConfig.get().hudFont == 1;
	}

	/** A letter's width at the number's size. */
	private static float big(Font font, String letter) {
		return minecraft() ? font.width(MenuFont.hudText(letter)) * SIZE : MenuLayouts.width(letter, SIZE, true);
	}

	private static float digit(Font font) {
		float widest = 0f;
		for (char c = '0'; c <= '9'; c++) {
			widest = Math.max(widest, big(font, String.valueOf(c)));
		}
		return widest;
	}

	private static int color(int left) {
		StrayConfig config = StrayConfig.get();
		int start = config.p3StartAccent ? SignatureLook.accent() | 0xFF000000 : config.p3StartColor;
		return PanelLook.lerp(config.p3StartEndColor, start, left / (float) TOTAL_TICKS);
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (!StrayConfig.get().p3StartTimer || client.player == null || client.gui.hud.isHidden()) {
			return;
		}
		boolean example = HudLayout.editorOpen();
		if (!example && !running()) {
			return;
		}
		int left = example ? 37 : ticks;
		Font font = client.font;
		HudLayout.apply(graphics, font, HudLayout.Id.P3_START, () -> draw(graphics, font, left));
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font, int left) {
		String text = text(left);
		float w = width(font);
		float digit = digit(font);
		float number = 0f;
		for (int i = 0; i < text.length(); i++) {
			number += Character.isDigit(text.charAt(i)) ? digit : big(font, text.substring(i, i + 1));
		}
		int color = color(left);
		float x = (w - number) * 0.5f;
		for (int i = 0; i < text.length(); i++) {
			String letter = text.substring(i, i + 1);
			float own = big(font, letter);
			// Every digit gets the same room, or the number would shake.
			float room = Character.isDigit(text.charAt(i)) ? digit : own;
			float at = x + (room - own) * 0.5f;
			if (minecraft()) {
				GuiDraw.text(graphics, font, MenuFont.hudText(letter), at, 0f, SIZE, color, true);
			} else {
				MenuLayouts.label(graphics, letter, at + 0.5f, 0.5f, SIZE, (color >>> 24) * 3 / 5 << 24, true);
				MenuLayouts.label(graphics, letter, at, 0f, SIZE, color, true);
			}
			x += room;
		}
		String label = label();
		if (!label.isEmpty()) {
			GuiDraw.text(graphics, font, MenuFont.hudText(label), (w - font.width(MenuFont.hudText(label))) * 0.5f, NUMBER_H + 1f, 1f, LABEL, true);
		}
	}
}
