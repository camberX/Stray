package dev.stray.client.ui;

import dev.stray.client.account.AccountStore;
//? if >=26.3 {
import dev.stray.client.input.MouseButtons;
//?}
import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.GuiFrostBlur;
import dev.stray.client.render.TitleBackdrop;
import dev.stray.client.util.Utils;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.Musics;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * Stray's title screen, in one of three layouts: a small window, big text on the left (made for
 * the molten haze), or tall glass cards.
 */
public class StrayTitleScreen extends Screen {
	/** The layouts, in the order of the Look card's dropdown. */
	public static final String[] LAYOUTS = {"Window", "Molten", "Cards"};
	public static final int MOLTEN = 1;
	public static final int CARDS = 2;
	/** How the menu comes in when it opens, in the order of the Look card's dropdown. */
	public static final String[] ANIMATIONS = {"Off", "Fade", "Slide", "Cascade"};
	public static final int ANIM_OFF = 0;
	public static final int ANIM_FADE = 1;
	public static final int ANIM_SLIDE = 2;

	private static final int SOFT = 0xB8FFFFFF;
	private static final int FOOT = 0xA0FFFFFF;
	private static final float BUTTON_W = 168;
	private static final float BUTTON_H = 18;
	private static final float BUTTON_GAP = 3;
	private static final float SPLIT_GAP = 3;
	/** How far a part of the Window layout travels while it comes in. */
	private static final float RISE = 12f;

	private final List<Hit> hits = new ArrayList<>();
	private final long openedNs = System.nanoTime();
	private long lastNs = openedNs;
	private float dt = 0.016f;
	private String status = "";
	private long statusNs;

	public StrayTitleScreen() {
		super(Component.translatable("narrator.screen.title"));
	}

	/** Sets the layout, with the background it was made for. Any other one can be picked after. */
	public static void pickLayout(int layout) {
		StrayConfig config = StrayConfig.get();
		config.mainMenuLayout = layout;
		if (layout == MOLTEN) {
			config.mainMenuBackground = TitleBackdrop.MOLTEN;
		} else if (layout == CARDS) {
			config.mainMenuBackground = TitleBackdrop.PANORAMA;
		}
	}

	@Override
	protected void init() {
		Theme.refresh();
		status = "";
		if (!dev.stray.Edition.LEGIT) {
			AccountStore.rememberLauncher(minecraft);
		}
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public net.minecraft.sounds.Music getBackgroundMusic() {
		return Musics.MENU;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		TitleBackdrop.draw(graphics, width, height);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		Theme.refresh();
		tickAnim();
		hits.clear();
		Font font = minecraft.font;
		int layout = StrayConfig.get().mainMenuLayout;
		if (layout == MOLTEN || layout == CARDS) {
			GuiDraw.exactUnits = 1f;
			try {
				if (layout == MOLTEN) {
					molten(graphics, font, mouseX, mouseY);
				} else {
					cards(graphics, font, mouseX, mouseY);
				}
			} finally {
				GuiDraw.exactUnits = 0f;
			}
			return;
		}
		float colW = BUTTON_W;
		float colX = (width - colW) * 0.5f;
		// Stray Legit has no account manager, so one row less.
		int rows = dev.stray.Edition.LEGIT ? 2 : 3;
		float stackH = 16 + BUTTON_GAP + BUTTON_H * rows + BUTTON_GAP * (rows - 1) + 6 + BUTTON_H;
		float colY = Mth.clamp((height - stackH) * 0.42f, 48, height - stackH - 40);

		// One window in the main menu's look holds the title row and the buttons.
		float pad = 8f;
		float winY = colY - 18 - pad;
		float winH = 18 + (BUTTON_H + BUTTON_GAP) * rows + 4 + BUTTON_H + pad * 2;
		float fade = opening(0);
		graphics.pose().pushMatrix();
		graphics.pose().translate(0f, away(fade) * RISE);
		if (fade > 0.02f) {
			SignatureLook.window(graphics, colX - pad, winY, colW + pad * 2, winH, fade);
		}
		graphics.pose().popMatrix();
		fade = opening(1);
		graphics.pose().pushMatrix();
		graphics.pose().translate(0f, away(fade) * RISE);
		float wordY = GuiDraw.middle(colY - 18, 16);
		GuiDraw.title(graphics, font, "stray", colX + 2, wordY, Anim.fade(SignatureLook.TEXT, fade));
		GuiDraw.title(graphics, font, ".", colX + 2 + GuiDraw.titleWidth(font, "stray"), wordY, Anim.fade(SignatureLook.accent(), fade));
		String ver = "v" + Utils.modVersion();
		GuiDraw.small(graphics, font, ver, colX + colW - 2 - GuiDraw.smallWidth(font, ver), GuiDraw.middle(colY - 18, 16), Anim.fade(SignatureLook.MUTED, fade));

		graphics.pose().popMatrix();

		float y = colY;
		int part = 2;
		y = button(graphics, font, mouseX, mouseY, colX, y, colW, "Singleplayer", true, opening(part++), this::openSingleplayer);
		y = button(graphics, font, mouseX, mouseY, colX, y, colW, "Multiplayer", multiplayerOpen(), opening(part++), this::openMultiplayer);
		if (!dev.stray.Edition.LEGIT) {
			y = button(graphics, font, mouseX, mouseY, colX, y, colW, "Accounts", true, opening(part++), this::openAccounts);
		}
		y += 4;
		float half = (colW - SPLIT_GAP) * 0.5f;
		fade = opening(part);
		button(graphics, font, mouseX, mouseY, colX, y, half, "Options", true, fade, this::openOptions);
		button(graphics, font, mouseX, mouseY, colX + half + SPLIT_GAP, y, half, "Quit", true, fade, this::quit);
		// The text around the edge only fades in.
		fade = opening(0);

		String user = minecraft.getUser() == null ? "" : minecraft.getUser().getName();
		if (!dev.stray.Edition.LEGIT && !user.isBlank()) {
			float userW = GuiDraw.smallWidth(font, user);
			float userX = width - 12 - userW;
			boolean userHover = GuiDraw.hovered(mouseX, mouseY, userX - 2, 8, userW + 4, 12);
			GuiDraw.small(graphics, font, user, userX, 10, Anim.fade(userHover ? Theme.ACCENT : edge(), fade));
			hits.add(new Hit(userX - 2, 8, userW + 4, 12, this::openAccounts));
		}
		if (!status.isBlank()) {
			GuiDraw.small(graphics, font, status, colX, y + BUTTON_H + 10, Anim.fade(Theme.WARN, fade));
		}

		float footY = height - 18;
		link(graphics, font, mouseX, mouseY, 12, footY, "Language", fade, this::openLanguage);
		link(graphics, font, mouseX, mouseY, 12 + GuiDraw.smallWidth(font, "Language") + 14, footY, "Accessibility", fade, this::openAccessibility);

		String mc = "Minecraft " + SharedConstants.getCurrentVersion().name();
		GuiDraw.small(graphics, font, mc, (width - GuiDraw.smallWidth(font, mc)) * 0.5f, footY, Anim.fade(edge(), fade));

		String copy = "Copyright Mojang AB. Do not distribute!";
		float copyW = GuiDraw.smallWidth(font, copy);
		float copyX = width - 12 - copyW;
		link(graphics, font, mouseX, mouseY, copyX, footY, copy, fade, this::openCredits);
	}

	private record Entry(String key, String label, String hint, String icon, boolean enabled, Runnable action) {
	}

	private List<Entry> entries() {
		List<Entry> list = new ArrayList<>();
		list.add(new Entry("single", "Singleplayer", "Your worlds", "\uE80B", true, this::openSingleplayer));
		list.add(new Entry("multi", "Multiplayer", "Servers and friends", "\uE7EF", multiplayerOpen(), this::openMultiplayer));
		if (!dev.stray.Edition.LEGIT) {
			list.add(new Entry("accounts", "Accounts", "Switch account", "\uE7FD", true, this::openAccounts));
		}
		list.add(new Entry("options", "Options", "Video, sound, keys", "\uE8B8", true, this::openOptions));
		return list;
	}

	/** Big text on the left and nothing else. {@link MoltenMenu} has its motion. */
	private void molten(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		MoltenMenu.frame(this, mouseX, mouseY);
		List<Entry> entries = entries();
		entries.add(new Entry("quit", "Quit", "", "", true, this::quit));
		float s = Math.min(1f, Math.min(width / 640f, height / 400f));
		float x = 58 * s;
		float step = 24 * s;
		float logo = 82 * s;
		float y = Math.max(24f, (height - logo - step * entries.size()) * 0.46f);
		MoltenMenu.wordmark(graphics, font, "stray", x - 3 * s, y, 5.2f * s);
		y += logo;
		float size = 1.65f * s;
		for (int i = 0; i < entries.size(); i++) {
			Entry entry = entries.get(i);
			float in = MoltenMenu.in(0.42f + i * 0.08f);
			float w = width(font, entry.label, size, false);
			boolean hovered = entry.enabled && GuiDraw.hovered(mouseX, mouseY, x - 6, y - 5 * s, w + 22 * s, step);
			float on = SignatureLook.spring("title-" + entry.key, hovered);
			MoltenMenu.line(graphics, font, entry.label, x, y, y + 8 * s, size, on, 10 * s, in, entry.enabled, SignatureLook.FAINT);
			if (entry.enabled) {
				hits.add(new Hit(x - 6, y - 5 * s, w + 22 * s, step, entry.action));
			}
			y += step;
		}
		if (!status.isBlank()) {
			float in = ExMotion.reduced() ? 1f : SignatureLook.ease((System.nanoTime() - statusNs) / 1.0e9f / 0.35f);
			GuiDraw.small(graphics, font, status, x - (1f - in) * 12f, y + 4, Anim.fade(Theme.WARN, in));
		}
		edges(graphics, font, mouseX, mouseY, MoltenMenu.in(0.85f));
	}

	/** Molten's small text: the top line comes down, the links come up. */
	private void edges(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float in) {
		float top = 12 - (1f - in) * 10f;
		float bottom = height - 20 + (1f - in) * 10f;
		String user = minecraft.getUser() == null ? "" : minecraft.getUser().getName();
		if (!dev.stray.Edition.LEGIT && !user.isBlank()) {
			edge(graphics, font, mouseX, mouseY, width - 14 - GuiDraw.smallWidth(font, user), top, user, in, this::openAccounts);
		}
		GuiDraw.small(graphics, font, "v" + Utils.modVersion() + "   Minecraft " + SharedConstants.getCurrentVersion().name(), 14, top, Anim.fade(FOOT, in));
		edge(graphics, font, mouseX, mouseY, 14, bottom, "Language", in, this::openLanguage);
		edge(graphics, font, mouseX, mouseY, 28 + GuiDraw.smallWidth(font, "Language"), bottom, "Accessibility", in, this::openAccessibility);
		String copy = "Copyright Mojang AB. Do not distribute!";
		edge(graphics, font, mouseX, mouseY, width - 14 - GuiDraw.smallWidth(font, copy), bottom, copy, in, this::openCredits);
	}

	private void edge(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, float x, float y, String label, float in, Runnable action) {
		float w = GuiDraw.smallWidth(font, label);
		MoltenMenu.link(graphics, font, label, x, y, FOOT, GuiDraw.hovered(mouseX, mouseY, x - 2, y - 2, w + 4, 12), in);
		hits.add(new Hit(x - 2, y - 2, w + 4, 12, action));
	}

	/** Tall glass cards in the middle; the one under the mouse rises. */
	private void cards(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		List<Entry> entries = entries();
		int n = entries.size();
		float s = Math.min(1f, Math.min(width / 640f, height / 400f));
		float w = 128 * s;
		float h = 220 * s;
		float gap = 14 * s;
		float logo = 2.6f * s;
		float top = Math.max(26f, (height - h - 66 * s) * 0.42f);
		wordmark(graphics, font, (width - width(font, "stray.", logo, true)) * 0.5f, top, logo, opening(0));
		float y = top + 66 * s;
		float left = (width - w * n - gap * (n - 1)) * 0.5f;
		for (int i = 0; i < n; i++) {
			Entry entry = entries.get(i);
			float x = left + i * (w + gap);
			float in = opening(i + 1);
			// The space a risen card leaves still counts as the card, or it would flicker at its foot.
			boolean hovered = entry.enabled && GuiDraw.hovered(mouseX, mouseY, x, y, w, h);
			float on = SignatureLook.spring("title-" + entry.key, hovered);
			card(graphics, font, entry, x, y - on * 12 * s + away(in) * 22 * s, w, h, s, Mth.clamp(on, 0f, 1f), in);
			if (entry.enabled) {
				hits.add(new Hit(x, y, w, h, entry.action));
			}
		}
		if (!status.isBlank()) {
			GuiDraw.small(graphics, font, status, (width - GuiDraw.smallWidth(font, status)) * 0.5f, y + h + 10, Theme.WARN);
		}
		corners(graphics, font, mouseX, mouseY, true);
	}

	private static void card(GuiGraphicsExtractor graphics, Font font, Entry entry, float x, float y, float w, float h, float s, float on, float in) {
		if (in <= 0.01f) {
			return;
		}
		float r = SignatureLook.WINDOW_R;
		boolean glass = SignatureLook.glass() > 0f && GuiFrostBlur.ready();
		ShadowLook.shadow(graphics, x, y, w, h, r, 14, Math.round(0x70 * in));
		SignatureLook.glassBackdrop(graphics, x, y, w, h, r, in);
		// See-through as far as the Glass slider says, like every other window.
		int fill = glass ? SignatureLook.glassFill(PanelLook.lerp(SignatureLook.BG, SignatureLook.PICKED, on)) : PanelLook.lerp(SignatureLook.BG, SignatureLook.RAISED, on);
		GuiDraw.roundedFine(graphics, x, y, w, h, r, Anim.fade(fill, in));
		GuiDraw.hairline(graphics, x, y, w, h, r, Anim.fade(PanelLook.lerp(0x26FFFFFF, SignatureLook.accent(), on), in));
		int text = entry.enabled ? SignatureLook.TEXT : SignatureLook.FAINT;
		float icon = 4.6f * s;
		GuiDraw.icon(graphics, font, entry.icon, x + (w - GuiDraw.iconWidth(font, entry.icon, icon)) * 0.5f, y + 56 * s, icon,
			Anim.fade(entry.enabled ? PanelLook.lerp(0xD8FFFFFF, SignatureLook.accent(), on) : SignatureLook.FAINT, in));
		float size = 1.35f * s;
		label(graphics, font, entry.label, x + (w - width(font, entry.label, size, true)) * 0.5f, y + 146 * s, size, Anim.fade(text, in), true);
		// Too small to read below this size.
		if (s > 0.8f) {
			GuiDraw.small(graphics, font, entry.hint, x + (w - GuiDraw.smallWidth(font, entry.hint)) * 0.5f, y + 170 * s, Anim.fade(SOFT, in));
		}
	}

	/** The small text around the edge: account, version, links, and Quit where the layout has no row for it. */
	private void corners(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY, boolean quit) {
		float right = width - 14;
		if (quit) {
			right -= GuiDraw.smallWidth(font, "Quit");
			link(graphics, font, mouseX, mouseY, right, 12, "Quit", FOOT, 1f, this::quit);
			right -= 14;
		}
		String user = minecraft.getUser() == null ? "" : minecraft.getUser().getName();
		if (!dev.stray.Edition.LEGIT && !user.isBlank()) {
			link(graphics, font, mouseX, mouseY, right - GuiDraw.smallWidth(font, user), 12, user, FOOT, 1f, this::openAccounts);
		}
		GuiDraw.small(graphics, font, "v" + Utils.modVersion() + "   Minecraft " + SharedConstants.getCurrentVersion().name(), 14, 12, FOOT);
		float y = height - 20;
		link(graphics, font, mouseX, mouseY, 14, y, "Language", FOOT, 1f, this::openLanguage);
		link(graphics, font, mouseX, mouseY, 28 + GuiDraw.smallWidth(font, "Language"), y, "Accessibility", FOOT, 1f, this::openAccessibility);
		String copy = "Copyright Mojang AB. Do not distribute!";
		link(graphics, font, mouseX, mouseY, width - 14 - GuiDraw.smallWidth(font, copy), y, copy, FOOT, 1f, this::openCredits);
	}

	private static void wordmark(GuiGraphicsExtractor graphics, Font font, float x, float y, float scale, float fade) {
		label(graphics, font, "stray", x, y, scale, Anim.fade(SignatureLook.TEXT, fade), true);
		label(graphics, font, ".", x + width(font, "stray", scale, true), y, scale, Anim.fade(SignatureLook.accent(), fade), true);
	}

	private static void label(GuiGraphicsExtractor graphics, Font font, String text, float x, float y, float scale, int color, boolean title) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		if (title) {
			GuiDraw.title(graphics, font, text, 0, 0, color);
		} else {
			GuiDraw.menu(graphics, font, text, 0, 0, color);
		}
		graphics.pose().popMatrix();
	}

	private static float width(Font font, String text, float scale, boolean title) {
		return GuiDraw.width(font, title ? MenuFont.shadowTitle(text) : MenuFont.shadow(text)) * scale;
	}

	/** How far the {@code i}th part has come in since the screen was first opened, 0 to 1. */
	private float opening(int i) {
		int animation = animation();
		if (animation == ANIM_OFF) {
			return 1f;
		}
		float seconds = (System.nanoTime() - openedNs) / 1.0e9f;
		return switch (animation) {
			// Everything at once.
			case ANIM_FADE, ANIM_SLIDE -> SignatureLook.ease(seconds / 0.45f);
			// One part after another.
			default -> SignatureLook.ease(seconds / 0.45f - i * 0.13f);
		};
	}

	/** How far from its place a part still is, 1 to 0: nothing for Fade, which only fades. */
	private float away(float in) {
		return animation() == ANIM_FADE ? 0f : 1f - in;
	}

	/** Off in Look's "Main menu animation": Molten's own entrance (MoltenMenu) is skipped too. */
	static boolean animationOff() {
		return animation() == ANIM_OFF;
	}

	/** The picked entrance; Reduce motion leaves only the fade. */
	private static int animation() {
		StrayConfig config = StrayConfig.get();
		int picked = config == null ? ANIMATIONS.length - 1 : Mth.clamp(config.mainMenuAnimation, 0, ANIMATIONS.length - 1);
		return picked != ANIM_OFF && ExMotion.reduced() ? ANIM_FADE : picked;
	}

	private float button(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		float w,
		String label,
		boolean enabled,
		float fade,
		Runnable action
	) {
		boolean hovered = enabled && GuiDraw.hovered(mouseX, mouseY, x, y, w, BUTTON_H);
		graphics.pose().pushMatrix();
		graphics.pose().translate(0f, away(fade) * RISE);
		GuiDraw.alphaScale = fade;
		SignatureLook.control(graphics, x, y, w, BUTTON_H, hovered, false);
		GuiDraw.alphaScale = 1f;
		int text = enabled ? SignatureLook.TEXT : SignatureLook.FAINT;
		float textX = x + (w - GuiDraw.menuWidth(font, label)) * 0.5f;
		GuiDraw.menu(graphics, font, label, textX, GuiDraw.middle(y, BUTTON_H), Anim.fade(text, fade));
		graphics.pose().popMatrix();
		if (enabled) {
			hits.add(new Hit(x, y, w, BUTTON_H, action));
		}
		return y + BUTTON_H + BUTTON_GAP;
	}

	private void link(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		String label,
		float fade,
		Runnable action
	) {
		link(graphics, font, mouseX, mouseY, x, y, label, edge(), fade, action);
	}

	private void link(
		GuiGraphicsExtractor graphics,
		Font font,
		int mouseX,
		int mouseY,
		float x,
		float y,
		String label,
		int rest,
		float fade,
		Runnable action
	) {
		float w = GuiDraw.smallWidth(font, label);
		boolean hovered = GuiDraw.hovered(mouseX, mouseY, x - 2, y - 2, w + 4, 12);
		int color = hovered ? Theme.ACCENT : rest;
		GuiDraw.small(graphics, font, label, x, y, Anim.fade(color, fade));
		hits.add(new Hit(x - 2, y - 2, w + 4, 12, action));
	}

	/** The window layout's small text: lighter over the backgrounds that aren't black. */
	private static int edge() {
		return StrayConfig.get().mainMenuBackground >= TitleBackdrop.MOLTEN ? FOOT : Theme.MUTED;
	}

	private void tickAnim() {
		long now = System.nanoTime();
		dt = Math.min(0.05f, (now - lastNs) / 1_000_000_000f);
		lastNs = now;
	}

	private boolean multiplayerOpen() {
		return minecraft.allowsMultiplayer();
	}

	private void clickSound() {
		AbstractWidget.playButtonClickSound(minecraft.getSoundManager());
	}

	private void openSingleplayer() {
		clickSound();
		minecraft.gui.setScreen(new SelectWorldScreen(this));
	}

	private void openMultiplayer() {
		if (!multiplayerOpen()) {
			status = "Multiplayer is disabled on this account.";
			statusNs = System.nanoTime();
			return;
		}
		clickSound();
		minecraft.gui.setScreen(new JoinMultiplayerScreen(this));
	}

	private void openAccounts() {
		if (dev.stray.Edition.LEGIT) {
			return;
		}
		clickSound();
		minecraft.gui.setScreen(new AccountScreen(this));
	}

	private void openOptions() {
		clickSound();
		//? if >=26.3 {
		minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options));
		//?} else {
		/*minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options, false));*///?}
	}

	private void openLanguage() {
		clickSound();
		minecraft.gui.setScreen(new LanguageSelectScreen(this, minecraft.options, minecraft.getLanguageManager()));
	}

	private void openAccessibility() {
		clickSound();
		minecraft.gui.setScreen(new AccessibilityOptionsScreen(this, minecraft.options));
	}

	private void openCredits() {
		clickSound();
		minecraft.gui.setScreen(new CreditsAndAttributionScreen(this));
	}

	private void quit() {
		clickSound();
		minecraft.stop();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		//? if >=26.3 {
		if (!MouseButtons.left(event)) {
		//?} else {
		/*if (event.button() != 0) {*///?}
			return super.mouseClicked(event, doubled);
		}
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit hit = hits.get(i);
			if (hit.contains(event.x(), event.y())) {
				hit.click.run();
				return true;
			}
		}
		return super.mouseClicked(event, doubled);
	}

	private record Hit(float x, float y, float w, float h, Runnable click) {
		boolean contains(double mx, double my) {
			return mx >= x && mx <= x + w && my >= y && my <= y + h;
		}
	}
}
