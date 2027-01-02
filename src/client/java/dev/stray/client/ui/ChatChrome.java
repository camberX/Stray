package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mixin.ChatComponentAccessor;
import dev.stray.client.render.GuiDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Optional Stray look for vanilla chat: one frost pane instead of per-line
 * black bars, and a glass input when chat is open. Message text stays vanilla
 * so Hypixel colors and clicks still work.
 *
 * Motion matches LiquidBounce HUD chat: new lines ease-out-expo from the left
 * and the stack bumps down then settles. Lines pop off instead of fading.
 */
public final class ChatChrome {
	private static final float PAD = 8f;
	private static final float INPUT_H = 20f;
	private static final float INPUT_MARGIN = 4f;
	private static final int FIELD_H = 12;
	private static final int FADE_START = 180;
	private static final float INPUT_X = 2f;
	private static final float INPUT_PAD = 8f;
	/** Room for the cursor after the text. */
	private static final float CARET = 6f;
	private static final float BAR_MIN = 80f;
	/** How long the typing bar is ({@code chatBar}). */
	public static final String[] BARS = {"Grows with text", "Chat width", "Full width"};
	private static final int BAR_CHAT = 1;
	private static final int BAR_FULL = 2;
	private static final IdentityHashMap<GuiMessage.Line, Long> BORN = new IdentityHashMap<>();
	private static final IdentityHashMap<FormattedCharSequence, Motion> MOTION = new IdentityHashMap<>();
	private static boolean skipFill;
	private static GuiMessage.Line newest;
	private static long lastMessageMs;
	private static int bumpY;
	private static String ghost;
	private static float barW;
	private static long barAt;
	private static int barScreen;

	private ChatChrome() {
	}

	public static boolean enabled() {
		StrayConfig config = StrayConfig.get();
		return config.themedChatEnabled;
	}

	public static boolean skipFill() {
		return skipFill && enabled();
	}

	public static int usageLift() {
		if (!enabled()) {
			return 0;
		}
		return Math.round(INPUT_MARGIN + INPUT_H) - 12;
	}

	public static int lineX(FormattedCharSequence text) {
		Motion motion = MOTION.get(text);
		return motion == null ? 0 : motion.shiftX;
	}

	public static int lineShift(FormattedCharSequence text) {
		return bumpY;
	}

	public static float lineAlpha(FormattedCharSequence text) {
		Motion motion = MOTION.get(text);
		return motion == null ? 1f : motion.alpha;
	}

	public static void extract(
		GuiGraphicsExtractor graphics,
		ChatComponent chat,
		int ticks,
		ChatComponent.DisplayMode mode
	) {
		if (!enabled() || graphics == null || chat == null) {
			return;
		}
		Theme.refresh();
		boolean focused = mode != null && mode.foreground;
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.gui.hud.isHidden()) {
			return;
		}
		ChatComponentAccessor access = (ChatComponentAccessor) chat;
		float scale = (float) Math.max(0.01d, access.stray$chatScale());
		int lineH = Math.max(1, access.stray$lineHeight());
		int page = Math.max(1, chat.getLinesPerPage());
		int live = tickLines(access, ticks, focused, page);
		bumpY = focused || access.stray$scroll() != 0 ? 0 : messageBump(lineH);
		if (live <= 0 && !focused) {
			bumpY = 0;
			return;
		}
		float rows = focused ? page : Math.max(1, live);
		float w = access.stray$chatWidth() + PAD * 2f;
		float h = rows * lineH * scale + PAD * 2f;
		float x = 4f * scale - PAD;
		float y = graphics.guiHeight() - 40f - rows * lineH * scale - PAD + bumpY;
		pane(graphics, x, y, w, h);
	}

	public static void beginFills() {
		skipFill = enabled();
	}

	public static void endFills() {
		skipFill = false;
	}

	public static void placeInput(EditBox input, Screen screen) {
		if (!enabled() || input == null || screen == null) {
			return;
		}
		int barY = Math.round(screen.height - INPUT_MARGIN - INPUT_H);
		int fieldY = barY + Math.round((INPUT_H - FIELD_H) * 0.5f) + 3;
		// A growing bar keeps the full-width field, so the text never scrolls while the bar catches up.
		float bar = StrayConfig.get().chatBar == BAR_CHAT ? chatBarWidth(screen) : screen.width - 4f;
		input.setRectangle(Math.max(16, Math.round(bar - 2f * INPUT_PAD)), FIELD_H, Math.round(INPUT_X + INPUT_PAD), fieldY);
	}

	public static void inputBar(GuiGraphicsExtractor graphics, Screen screen, EditBox input) {
		if (!enabled() || !(screen instanceof ChatScreen) || graphics == null) {
			return;
		}
		Theme.refresh();
		float y = screen.height - INPUT_MARGIN - INPUT_H;
		float w = switch (StrayConfig.get().chatBar) {
			case BAR_CHAT -> chatBarWidth(screen);
			case BAR_FULL -> screen.width - 4f;
			default -> grownWidth(screen, input);
		};
		pane(graphics, INPUT_X, y, w, INPUT_H);
	}

	/** As far right as the chat pane above it. */
	private static float chatBarWidth(Screen screen) {
		ChatComponentAccessor chat = (ChatComponentAccessor) Minecraft.getInstance().gui.hud.getChat();
		float right = 4f * (float) chat.stray$chatScale() + chat.stray$chatWidth() + PAD;
		return Mth.clamp(right - INPUT_X, BAR_MIN, screen.width - 4f);
	}

	/** Around the typed text and the grey completion after it, easing to each new length. */
	private static float grownWidth(Screen screen, EditBox input) {
		Font font = Minecraft.getInstance().font;
		float text = input == null ? 0f : font.width(input.getValue()) + (ghost == null ? 0 : font.width(ghost));
		// Empty, it is just the blinking cursor with the usual space around it.
		float target = Math.min(text + 2f * INPUT_PAD + CARET, screen.width - 4f);
		long now = System.nanoTime();
		int id = System.identityHashCode(screen);
		if (id != barScreen) {
			barScreen = id;
			barW = target;
		} else {
			barW += (target - barW) * (1f - (float) Math.exp(-(now - barAt) / 1.0e9 * 18.0));
			// Never behind the text, also when a long line is pasted.
			barW = Math.max(barW, target - CARET);
			if (Math.abs(target - barW) < 0.3f) {
				barW = target;
			}
		}
		barAt = now;
		return barW;
	}

	/** The grey completion the chat input is showing, or null. */
	public static void ghost(String suggestion) {
		ghost = suggestion;
	}

	/** A chat panel, with the picked tint over it. */
	private static void pane(GuiGraphicsExtractor graphics, float x, float y, float w, float h) {
		ShadowLook.panel(graphics, x, y, w, h, ShadowLook.HUD_R, ShadowLook.FILL);
		StrayConfig config = StrayConfig.get();
		if (config.chatTinted && (config.chatTint >>> 24) != 0) {
			float[] s = GuiDraw.snap(graphics, x, y, w, h);
			float r = Math.min(SignatureLook.WINDOW_R, Math.min(s[2], s[3]) * 0.5f);
			GuiDraw.roundedFine(graphics, s[0], s[1], s[2], s[3], r, config.chatTint);
		}
	}

	/** How far along a message's slide is, 0 to 1; always done when it's set to instant. */
	private static float progress(long since) {
		int length = StrayConfig.get().chatSlideMs;
		return length <= 0 ? 1f : Mth.clamp(since / (float) length, 0f, 1f);
	}

	private static int tickLines(
		ChatComponentAccessor access,
		int ticks,
		boolean focused,
		int page
	) {
		MOTION.clear();
		List<GuiMessage.Line> lines = access.stray$trimmedMessages();
		if (lines == null || lines.isEmpty()) {
			BORN.clear();
			newest = null;
			return 0;
		}
		int scroll = access.stray$scroll();
		int slots = Math.min(Math.max(0, lines.size() - scroll), page);
		int width = Math.max(8, access.stray$chatWidth());
		long now = System.currentTimeMillis();
		IdentityHashMap<GuiMessage.Line, Boolean> seen = new IdentityHashMap<>();
		int count = 0;
		for (int slot = 0; slot < slots; slot++) {
			GuiMessage.Line line = lines.get(slot + scroll);
			int age = ticks - line.addedTime();
			if (!focused && age >= FADE_START) {
				MOTION.put(line.content(), new Motion(0, 0f));
				continue;
			}
			seen.put(line, Boolean.TRUE);
			count++;
			if (slot == 0 && line != newest) {
				newest = line;
				lastMessageMs = now;
			}
			long born = BORN.containsKey(line) ? BORN.get(line) : now;
			BORN.put(line, born);
			float t = focused ? 1f : progress(now - born);
			int shiftX = Math.round((easeOutExpo(t) - 1f) * width);
			MOTION.put(line.content(), new Motion(shiftX, 1f));
		}
		Iterator<Map.Entry<GuiMessage.Line, Long>> it = BORN.entrySet().iterator();
		while (it.hasNext()) {
			if (!seen.containsKey(it.next().getKey())) {
				it.remove();
			}
		}
		return count;
	}

	private static int messageBump(int lineH) {
		float t = progress(System.currentTimeMillis() - lastMessageMs);
		return Math.round((1f - easeOutExpo(t)) * lineH * 0.8f);
	}

	private static float easeOutExpo(float x) {
		if (x <= 0f) {
			return 0f;
		}
		if (x >= 1f) {
			return 1f;
		}
		return 1f - (float) Math.pow(2.0, -10.0 * x);
	}

	private record Motion(int shiftX, float alpha) {
	}
}
