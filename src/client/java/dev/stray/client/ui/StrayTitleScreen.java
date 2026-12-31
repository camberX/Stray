package dev.stray.client.ui;

import dev.stray.Edition;
import dev.stray.client.account.AccountStore;
//? if >=26.3 {
import dev.stray.client.input.MouseButtons;
//?}
import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.TitleBackdrop;
import dev.stray.client.util.Utils;
import net.minecraft.SharedConstants;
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
import net.minecraft.sounds.Music;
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
	private String status = "";
	private long statusNs;

	/** This frame's drawing state. */
	private GuiGraphicsExtractor graphics;
	private int mouseX;
	private int mouseY;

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
		if (!Edition.LEGIT) {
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
	public Music getBackgroundMusic() {
		return Musics.MENU;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		TitleBackdrop.draw(graphics, width, height);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		Theme.refresh();
		hits.clear();
		this.graphics = graphics;
		this.mouseX = mouseX;
		this.mouseY = mouseY;
		int layout = StrayConfig.get().mainMenuLayout;
		if (layout == MOLTEN || layout == CARDS) {
			GuiDraw.exactUnits = 1f;
			try {
				if (layout == MOLTEN) {
					molten();
				} else {
					cards();
				}
			} finally {
				GuiDraw.exactUnits = 0f;
			}
			return;
		}
		float colW = BUTTON_W;
		float colX = (width - colW) * 0.5f;
		// Stray Legit has no account manager, so one row less.
		int rows = Edition.LEGIT ? 2 : 3;
		float stackH = 16 + BUTTON_GAP + BUTTON_H * rows + BUTTON_GAP * (rows - 1) + 6 + BUTTON_H;
		float colY = Mth.clamp((height - stackH) * 0.42f, 48, height - stackH - 40);

		// One window in the main menu's look holds the title row and the buttons.
		float pad = 8f;
		float winY = colY - 18 - pad;
		float winH = 18 + (BUTTON_H + BUTTON_GAP) * rows + 4 + BUTTON_H + pad * 2;
		float fade = rise(opening(0));
		if (fade > 0.02f) {
			SignatureLook.window(graphics, colX - pad, winY, colW + pad * 2, winH, fade);
		}
		graphics.pose().popMatrix();
		fade = rise(opening(1));
		float wordY = GuiDraw.middle(colY - 18, 16);
		GuiDraw.title(graphics, font, "stray", colX + 2, wordY, Anim.fade(SignatureLook.TEXT, fade));
		GuiDraw.title(graphics, font, ".", colX + 2 + GuiDraw.titleWidth(font, "stray"), wordY, Anim.fade(SignatureLook.accent(), fade));
		String ver = "v" + Utils.modVersion();
		GuiDraw.small(graphics, font, ver, colX + colW - 2 - GuiDraw.smallWidth(font, ver), GuiDraw.middle(colY - 18, 16), Anim.fade(SignatureLook.MUTED, fade));
		graphics.pose().popMatrix();

		float y = colY;
		int part = 2;
		y = button(colX, y, colW, "Singleplayer", true, opening(part++), this::openSingleplayer);
		y = button(colX, y, colW, "Multiplayer", minecraft.allowsMultiplayer(), opening(part++), this::openMultiplayer);
		if (!Edition.LEGIT) {
			y = button(colX, y, colW, "Accounts", true, opening(part++), this::openAccounts);
		}
		y += 4;
		float half = (colW - SPLIT_GAP) * 0.5f;
		fade = opening(part);
		button(colX, y, half, "Options", true, fade, this::openOptions);
		button(colX + half + SPLIT_GAP, y, half, "Quit", true, fade, this::quit);
		// The text around the edge only fades in.
		fade = opening(0);

		String user = minecraft.getUser() == null ? "" : minecraft.getUser().getName();
		if (!Edition.LEGIT && !user.isBlank()) {
			link(width - 12 - GuiDraw.smallWidth(font, user), 10, user, edge(), fade, this::openAccounts);
		}
		if (!status.isBlank()) {
			GuiDraw.small(graphics, font, status, colX, y + BUTTON_H + 10, Anim.fade(Theme.WARN, fade));
		}

		float footY = height - 18;
		link(12, footY, "Language", edge(), fade, this::openLanguage);
		link(12 + GuiDraw.smallWidth(font, "Language") + 14, footY, "Accessibility", edge(), fade, this::openAccessibility);

		String mc = "Minecraft " + SharedConstants.getCurrentVersion().name();
		GuiDraw.small(graphics, font, mc, (width - GuiDraw.smallWidth(font, mc)) * 0.5f, footY, Anim.fade(edge(), fade));

		String copy = "Copyright Mojang AB. Do not distribute!";
		link(width - 12 - GuiDraw.smallWidth(font, copy), footY, copy, edge(), fade, this::openCredits);
	}

	private record Entry(String key, String label, String hint, String icon, boolean enabled, Runnable action) {
	}

	private List<Entry> entries() {
		List<Entry> list = new ArrayList<>();
		list.add(new Entry("single", "Singleplayer", "Your worlds", "\uE80B", true, this::openSingleplayer));
		list.add(new Entry("multi", "Multiplayer", "Servers and friends", "\uE7EF", minecraft.allowsMultiplayer(), this::openMultiplayer));
		if (!Edition.LEGIT) {
			list.add(new Entry("accounts", "Accounts", "Switch account", "\uE7FD", true, this::openAccounts));
		}
		list.add(new Entry("options", "Options", "Video, sound, keys", "\uE8B8", true, this::openOptions));
		return list;
	}

	/** Big text on the left and nothing else. {@link MoltenMenu} has its motion. */
	private void molten() {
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
			float w = MoltenMenu.width(font, entry.label, size, false);
			float on = SignatureLook.spring("title-" + entry.key, hit(entry.enabled, x - 6, y - 5 * s, w + 22 * s, step, entry.action));
			MoltenMenu.line(graphics, font, entry.label, x, y, y + 8 * s, size, on, 10 * s, MoltenMenu.in(0.42f + i * 0.08f), entry.enabled, SignatureLook.FAINT);
			y += step;
		}
		if (!status.isBlank()) {
			float in = ExMotion.reduced() ? 1f : SignatureLook.ease((System.nanoTime() - statusNs) / 1.0e9f / 0.35f);
			GuiDraw.small(graphics, font, status, x - (1f - in) * 12f, y + 4, Anim.fade(Theme.WARN, in));
		}
		corners(true, MoltenMenu.in(0.85f));
	}

	/** Tall glass cards in the middle; the one under the mouse rises. */
	private void cards() {
		List<Entry> entries = entries();
		int n = entries.size();
		float s = Math.min(1f, Math.min(width / 640f, height / 400f));
		float w = 128 * s;
		float h = 220 * s;
		float gap = 14 * s;
		float logo = 2.6f * s;
		float top = Math.max(26f, (height - h - 66 * s) * 0.42f);
		wordmark((width - MoltenMenu.width(font, "stray.", logo, true)) * 0.5f, top, logo, opening(0));
		float y = top + 66 * s;
		float left = (width - w * n - gap * (n - 1)) * 0.5f;
		for (int i = 0; i < n; i++) {
			Entry entry = entries.get(i);
			float x = left + i * (w + gap);
			float in = opening(i + 1);
			// The space a risen card leaves still counts as the card, or it would flicker at its foot.
			float on = SignatureLook.spring("title-" + entry.key, hit(entry.enabled, x, y, w, h, entry.action));
			card(entry, x, y - on * 12 * s + away(in) * 22 * s, w, h, s, Mth.clamp(on, 0f, 1f), in);
		}
		if (!status.isBlank()) {
			GuiDraw.small(graphics, font, status, (width - GuiDraw.smallWidth(font, status)) * 0.5f, y + h + 10, Theme.WARN);
		}
		corners(false, 1f);
	}

	private void card(Entry entry, float x, float y, float w, float h, float s, float on, float in) {
		if (in <= 0.01f) {
			return;
		}
		float r = SignatureLook.WINDOW_R;
		ShadowLook.shadow(graphics, x, y, w, h, r, 14, Math.round(0x70 * in));
		MenuLayouts.glass(graphics, x, y, w, h, r, on, in);
		float icon = 4.6f * s;
		GuiDraw.icon(graphics, font, entry.icon, x + (w - GuiDraw.iconWidth(font, entry.icon, icon)) * 0.5f, y + 56 * s, icon,
			Anim.fade(entry.enabled ? PanelLook.lerp(0xD8FFFFFF, SignatureLook.accent(), on) : SignatureLook.FAINT, in));
		float size = 1.35f * s;
		MenuLayouts.scaled(graphics, font, entry.label, x + (w - MoltenMenu.width(font, entry.label, size, true)) * 0.5f, y + 146 * s, size, Anim.fade(entry.enabled ? SignatureLook.TEXT : SignatureLook.FAINT, in), true);
		// Too small to read below this size.
		if (s > 0.8f) {
			GuiDraw.small(graphics, font, entry.hint, x + (w - GuiDraw.smallWidth(font, entry.hint)) * 0.5f, y + 170 * s, Anim.fade(SOFT, in));
		}
	}

	/**
	 * The small text around the edge: account, version, links, and Quit where the layout has no row for it.
	 * In Molten the top line comes down and the links come up as {@code in} goes to 1.
	 */
	private void corners(boolean molten, float in) {
		float top = 12 - (1f - in) * 10f;
		float bottom = height - 20 + (1f - in) * 10f;
		float right = width - 14;
		if (!molten) {
			right -= GuiDraw.smallWidth(font, "Quit");
			corner(right, top, "Quit", false, in, this::quit);
			right -= 14;
		}
		String user = minecraft.getUser() == null ? "" : minecraft.getUser().getName();
		if (!Edition.LEGIT && !user.isBlank()) {
			corner(right - GuiDraw.smallWidth(font, user), top, user, molten, in, this::openAccounts);
		}
		GuiDraw.small(graphics, font, "v" + Utils.modVersion() + "   Minecraft " + SharedConstants.getCurrentVersion().name(), 14, top, Anim.fade(FOOT, in));
		corner(14, bottom, "Language", molten, in, this::openLanguage);
		corner(28 + GuiDraw.smallWidth(font, "Language"), bottom, "Accessibility", molten, in, this::openAccessibility);
		String copy = "Copyright Mojang AB. Do not distribute!";
		corner(width - 14 - GuiDraw.smallWidth(font, copy), bottom, copy, molten, in, this::openCredits);
	}

	private void corner(float x, float y, String label, boolean molten, float in, Runnable action) {
		if (molten) {
			MoltenMenu.link(graphics, font, label, x, y, FOOT, hit(true, x - 2, y - 2, GuiDraw.smallWidth(font, label) + 4, 12, action), in);
		} else {
			link(x, y, label, FOOT, in, action);
		}
	}

	private void wordmark(float x, float y, float scale, float fade) {
		MenuLayouts.scaled(graphics, font, "stray", x, y, scale, Anim.fade(SignatureLook.TEXT, fade), true);
		MenuLayouts.scaled(graphics, font, ".", x + MoltenMenu.width(font, "stray", scale, true), y, scale, Anim.fade(SignatureLook.accent(), fade), true);
	}

	/** How far the {@code i}th part has come in since the screen was first opened, 0 to 1. */
	private float opening(int i) {
		int animation = animation();
		// Cascade brings in one part after another, Fade and Slide everything at once.
		float wait = animation == ANIM_FADE || animation == ANIM_SLIDE ? 0f : i * 0.13f;
		return animation == ANIM_OFF ? 1f : SignatureLook.ease((System.nanoTime() - openedNs) / 1.0e9f / 0.45f - wait);
	}

	/** How far from its place a part still is, 1 to 0: nothing for Fade, which only fades. */
	private float away(float in) {
		return animation() == ANIM_FADE ? 0f : 1f - in;
	}

	/** Moves what is drawn until the next popMatrix as far down as a part of the Window layout still is from its place; gives back {@code fade}. */
	private float rise(float fade) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(0f, away(fade) * RISE);
		return fade;
	}

	/** Off in Look's "Main menu animation": Molten's own entrance (MoltenMenu) is skipped too. */
	static boolean animationOff() {
		return animation() == ANIM_OFF;
	}

	/** The picked entrance; Reduce motion leaves only the fade. */
	private static int animation() {
		int picked = Mth.clamp(StrayConfig.get().mainMenuAnimation, 0, ANIMATIONS.length - 1);
		return picked != ANIM_OFF && ExMotion.reduced() ? ANIM_FADE : picked;
	}

	private float button(float x, float y, float w, String label, boolean enabled, float fade, Runnable action) {
		rise(fade);
		GuiDraw.alphaScale = fade;
		SignatureLook.control(graphics, x, y, w, BUTTON_H, hit(enabled, x, y, w, BUTTON_H, action), false);
		GuiDraw.alphaScale = 1f;
		float textX = x + (w - GuiDraw.menuWidth(font, label)) * 0.5f;
		GuiDraw.menu(graphics, font, label, textX, GuiDraw.middle(y, BUTTON_H), Anim.fade(enabled ? SignatureLook.TEXT : SignatureLook.FAINT, fade));
		graphics.pose().popMatrix();
		return y + BUTTON_H + BUTTON_GAP;
	}

	private void link(float x, float y, String label, int rest, float fade, Runnable action) {
		boolean hovered = hit(true, x - 2, y - 2, GuiDraw.smallWidth(font, label) + 4, 12, action);
		GuiDraw.small(graphics, font, label, x, y, Anim.fade(hovered ? Theme.ACCENT : rest, fade));
	}

	/** Makes a place clickable, if {@code enabled}; true while the mouse is over it. */
	private boolean hit(boolean enabled, float x, float y, float w, float h, Runnable action) {
		if (enabled) {
			hits.add(new Hit(x, y, w, h, action));
		}
		return enabled && GuiDraw.hovered(mouseX, mouseY, x, y, w, h);
	}

	/** The window layout's small text: lighter over the backgrounds that aren't black. */
	private static int edge() {
		return StrayConfig.get().mainMenuBackground >= TitleBackdrop.MOLTEN ? FOOT : Theme.MUTED;
	}

	private void clickSound() {
		AbstractWidget.playButtonClickSound(minecraft.getSoundManager());
	}

	private void open(Screen screen) {
		clickSound();
		minecraft.gui.setScreen(screen);
	}

	private void openSingleplayer() {
		open(new SelectWorldScreen(this));
	}

	private void openLanguage() {
		open(new LanguageSelectScreen(this, minecraft.options, minecraft.getLanguageManager()));
	}

	private void openAccessibility() {
		open(new AccessibilityOptionsScreen(this, minecraft.options));
	}

	private void openCredits() {
		open(new CreditsAndAttributionScreen(this));
	}

	private void openMultiplayer() {
		if (!minecraft.allowsMultiplayer()) {
			status = "Multiplayer is disabled on this account.";
			statusNs = System.nanoTime();
			return;
		}
		open(new JoinMultiplayerScreen(this));
	}

	private void openAccounts() {
		if (!Edition.LEGIT) {
			open(new AccountScreen(this));
		}
	}

	private void openOptions() {
		//? if >=26.3 {
		open(new OptionsScreen(this, minecraft.options));
		//?} else {
		/*open(new OptionsScreen(this, minecraft.options, false));*///?}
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
			if (GuiDraw.hovered(event.x(), event.y(), hit.x, hit.y, hit.w, hit.h)) {
				hit.click.run();
				return true;
			}
		}
		return super.mouseClicked(event, doubled);
	}

	private record Hit(float x, float y, float w, float h, Runnable click) {
	}
}
