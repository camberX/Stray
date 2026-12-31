package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.media.CoverArt;
import dev.stray.client.media.MediaSession;
import dev.stray.client.media.NowPlaying;
import dev.stray.client.media.SpotifySmtc;
import dev.stray.client.ui.Anim;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.ui.ShadowLook;
import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class MusicHudRenderer {

	private static final float CONTROL_H = 18;
	private static final float COVER = 36;
	private static final float COVER_PAD = 5;

	private static final String ICON = "\uE405";
	private static final String PREV = "\uE045";
	private static final String PLAY = "\uE037";
	private static final String PAUSE = "\uE034";
	private static final String NEXT = "\uE044";

	private static HudChrome.Rect prevHit = HudChrome.Rect.EMPTY;
	private static HudChrome.Rect playHit = HudChrome.Rect.EMPTY;
	private static HudChrome.Rect nextHit = HudChrome.Rect.EMPTY;
	private static float reveal;
	private static NowPlaying cachedTrack;
	private static long cachedTrackNs;
	private static boolean cachedSpotify;
	/** Where the player is on the screen this frame, and whether its buttons can be clicked there. */
	private static float originX;
	private static float originY;
	private static float originScale;
	private static boolean clickable;

	/** The last text cut to fit, so it isn't measured again every frame. */
	private static final class Fitted {
		private String source = "";
		private String shown = "";
		private float room = Float.NaN;
		private int fontVersion;

		String of(Font font, String value, float max, boolean small) {
			if (value != source || max != room || fontVersion != MenuFont.hudFontVersion()) {
				source = value;
				room = max;
				fontVersion = MenuFont.hudFontVersion();
				shown = GuiDraw.ellipsize(font, value, max, small);
			}
			return shown;
		}
	}

	private static final Fitted TITLE = new Fitted();
	private static final Fitted ARTIST = new Fitted();

	private MusicHudRenderer() {
	}

	public static float drawWidth() {
		return layout() == Layout.BAR ? barWidth(Minecraft.getInstance().font, resolveTrack()) : layout().width;
	}

	public static float drawHeight() {
		Layout layout = layout();
		if (HudLayout.editorOpen()) {
			return layout.expand ? layout.body + CONTROL_H : layout.body;
		}
		if (resolveTrack().present()) {
			return layout.body;
		}
		return StrayConfig.get().musicHideIdle ? 0 : layout.idle;
	}

	private static boolean interactive() {
		return Minecraft.getInstance().gui.screen() instanceof ChatScreen;
	}

	public static boolean mouseClicked(MouseButtonEvent event) {
		if (!MouseButtons.left(event) || !StrayConfig.get().musicHudEnabled || !interactive() || reveal < 0.85f) {
			return false;
		}
		double x = event.x();
		double y = event.y();
		if (prevHit.contains(x, y)) {
			MediaSession.previous(null);
		} else if (playHit.contains(x, y)) {
			MediaSession.playPause(null);
		} else if (nextHit.contains(x, y)) {
			MediaSession.next(null);
		} else {
			return false;
		}
		return true;
	}

	private static NowPlaying resolveTrack() {
		long now = System.nanoTime();
		boolean spotify = StrayConfig.get().spotifyEnabled;
		if (cachedTrack != null && spotify == cachedSpotify && now - cachedTrackNs < 2_000_000L) {
			return cachedTrack;
		}
		cachedSpotify = spotify;
		cachedTrackNs = now;
		if (spotify) {
			NowPlaying live = SpotifySmtc.current();
			if (live.present()) {
				return cachedTrack = live;
			}
		}
		return cachedTrack = MediaSession.current();
	}

	static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft client = Minecraft.getInstance();
		StrayConfig config = StrayConfig.get();
		NowPlaying track = client.gui.hud.isHidden() || !config.musicHudEnabled ? null : resolveTrack();
		if (track == null || !track.present() && config.musicHideIdle && !HudLayout.editorOpen()) {
			clearHits();
			reveal = 0f;
			return;
		}
		HudLayout.Box box = HudLayout.begin(graphics, client.font, HudLayout.Id.MUSIC);
		originX = box.x();
		originY = box.y();
		originScale = HudLayout.scale(HudLayout.Id.MUSIC);
		draw(graphics, client.font, track, deltaTracker);
		HudLayout.end(graphics);
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font, NowPlaying track, DeltaTracker deltaTracker) {
		Layout layout = layout();
		boolean live = track.present();
		boolean editor = HudLayout.editorOpen();
		boolean chat = interactive();
		clickable = chat || editor;
		float body = live || editor ? layout.body : layout.idle;
		float extraMax = layout.expand ? CONTROL_H : 0f;
		if (editor) {
			reveal = 1f;
		} else {
			boolean over = live && chat && mouseOver(layout.width, body + extraMax * Math.max(reveal, 0.02f));
			float dt = Math.min(0.05f, Math.max(0f, deltaTracker.getRealtimeDeltaTicks() / 20f));
			reveal = Anim.exp(reveal, over ? 1f : 0f, 18f, dt);
		}
		if (layout == Layout.BAR) {
			drawBarLayout(graphics, font, track, live);
			return;
		}
		HudChrome.panel(graphics, 0, 0, layout.width, body + extraMax * reveal);
		if (!live) {
			drawIdle(graphics, font, layout, body);
			clearHits();
			return;
		}
		switch (layout) {
			case COMPACT -> drawCompact(graphics, font, layout.width, body, track);
			case POSTER -> drawPoster(graphics, font, layout.width, body, track);
			case DOCK -> drawDock(graphics, font, layout.width, body, track);
			default -> drawCard(graphics, font, layout.width, body, track);
		}
	}

	private static String idleText() {
		return HudLayout.editorOpen() ? "Music" : "Nothing playing";
	}

	private static void drawIdle(GuiGraphicsExtractor graphics, Font font, Layout layout, float body) {
		if (layout == Layout.POSTER) {
			drawCover(graphics, font, NowPlaying.none(), false, 12, 12, 88);
			GuiDraw.menu(graphics, font, idleText(), 10, 108, Theme.TEXT);
			GuiDraw.small(graphics, font, GuiDraw.ellipsize(font, MediaSession.hint(), layout.width - 20, true), 10, 120, Theme.MUTED);
			return;
		}
		float textX = 8;
		if (layout != Layout.COMPACT) {
			float cover = Math.min(COVER, body - COVER_PAD * 2f);
			drawCover(graphics, font, NowPlaying.none(), false, COVER_PAD, (body - cover) * 0.5f, cover);
			textX = COVER_PAD + cover + 6;
		}
		GuiDraw.menu(graphics, font, idleText(), textX, layout == Layout.CARD ? 7 : body * 0.5f - 5, Theme.TEXT);
		if (layout == Layout.CARD) {
			GuiDraw.small(graphics, font, GuiDraw.ellipsize(font, MediaSession.hint(), layout.width - textX - 12, true), textX, 18, Theme.MUTED);
		}
	}

	private static void drawCard(GuiGraphicsExtractor graphics, Font font, float width, float body, NowPlaying track) {
		drawCover(graphics, font, track, true, COVER_PAD, (body - COVER) * 0.5f, COVER);
		float textX = COVER_PAD + COVER + 6;
		String source = track.sourceLabel();
		float sourceW = GuiDraw.smallWidth(font, source);
		GuiDraw.menu(graphics, font, TITLE.of(font, track.title(), width - textX - sourceW - 16, false), textX, 5, Theme.TEXT);
		GuiDraw.small(graphics, font, ARTIST.of(font, track.artistLine(), width - textX - 12, true), textX, 15, Theme.MUTED);
		GuiDraw.small(graphics, font, source, width - 8 - sourceW, 5, Theme.ACCENT);
		drawProgress(graphics, font, track, textX, 28, width - textX - 8);
		drawControls(graphics, font, width, body, track, true);
	}

	private static void drawCompact(GuiGraphicsExtractor graphics, Font font, float width, float body, NowPlaying track) {
		drawCover(graphics, font, track, true, 4, (body - 16) * 0.5f, 16);
		float textX = 4 + 16 + 5;
		float reserve = reveal > 0.02f ? 54 * reveal : 0f;
		GuiDraw.menu(graphics, font, TITLE.of(font, track.title(), width - textX - 10 - reserve, false), textX, 4, Theme.TEXT);
		drawBar(graphics, track, 4, body - 5, width - 8, 2f);
		drawControls(graphics, font, width, 7, track, false);
	}

	private static void drawPoster(GuiGraphicsExtractor graphics, Font font, float width, float body, NowPlaying track) {
		drawCover(graphics, font, track, true, (width - 88) * 0.5f, 8, 88);
		float textY = 8 + 88 + 6;
		GuiDraw.menu(graphics, font, TITLE.of(font, track.title(), width - 16, false), 8, textY, Theme.TEXT);
		GuiDraw.small(graphics, font, ARTIST.of(font, track.artistLine(), width - 16, true), 8, textY + 11, Theme.MUTED);
		drawProgress(graphics, font, track, 8, textY + 24, width - 16);
		drawControls(graphics, font, width, body, track, true);
	}

	private static void drawDock(GuiGraphicsExtractor graphics, Font font, float width, float body, NowPlaying track) {
		drawCover(graphics, font, track, true, 4, 4, 20);
		float textX = 4 + 20 + 6;
		float reserve = reveal > 0.02f ? 58 * reveal : 0f;
		GuiDraw.menu(graphics, font, TITLE.of(font, titleLine(track), width - textX - 12 - reserve, false), textX, 6, Theme.TEXT);
		drawBar(graphics, track, 4, body - 5, width - 8, 2.5f);
		drawControls(graphics, font, width, 8, track, false);
	}

	private static String titleLine(NowPlaying track) {
		return track.artistLine().isBlank() ? track.title() : track.title() + "  ·  " + track.artistLine();
	}

	private static void drawProgress(GuiGraphicsExtractor graphics, Font font, NowPlaying track, float x, float y, float maxW) {
		String clock = clockLine(track);
		float smallClockW = GuiDraw.smallWidth(font, clock);
		float clockW = smallClockW >= 4f ? smallClockW : GuiDraw.menuWidth(font, clock);
		float barW = Math.max(24f, maxW - clockW - 6);
		drawBar(graphics, track, x, y, barW, 3f);
		if (smallClockW >= 4f) {
			GuiDraw.small(graphics, font, clock, x + barW + 5, y - 3, Theme.TEXT);
		} else {
			GuiDraw.menu(graphics, font, clock, x + barW + 5, y - 5, Theme.TEXT);
		}
	}

	private static void drawBar(GuiGraphicsExtractor graphics, NowPlaying track, float x, float y, float w, float h) {
		GuiDraw.rounded(graphics, x, y, w, h, h * 0.5f, Theme.HUD_TRACK);
		GuiDraw.rounded(graphics, x, y, Math.max(2f, w * progressOf(track)), h, h * 0.5f, Theme.ACCENT);
	}

	private static String clockLine(NowPlaying track) {
		SpotifySmtc.Track smtc = SpotifySmtc.live();
		return StrayConfig.get().spotifyEnabled && smtc.active() ? smtc.timeLabel() : track.clockLine();
	}

	private static float progressOf(NowPlaying track) {
		SpotifySmtc.Track smtc = SpotifySmtc.live();
		return StrayConfig.get().spotifyEnabled && smtc.active() ? smtc.progress() : track.progress();
	}

	private static void drawControls(GuiGraphicsExtractor graphics, Font font, float width, float y, NowPlaying track, boolean below) {
		if (reveal < 0.02f) {
			clearHits();
			return;
		}
		float playX = below ? (width - 10) * 0.5f : width - 16 - 18;
		float prevX = below ? playX - 26 : playX - 18;
		float nextX = below ? playX + 26 : width - 16;
		if (below) {
			y += (CONTROL_H - 10) * 0.5f;
		}
		int control = Anim.fade(Theme.TEXT, reveal);
		GuiDraw.icon(graphics, font, PREV, prevX, y, control);
		GuiDraw.icon(graphics, font, track.playing() ? PAUSE : PLAY, playX, y, Anim.fade(Theme.ACCENT, reveal));
		GuiDraw.icon(graphics, font, NEXT, nextX, y, control);
		if (reveal >= 0.85f && clickable) {
			prevHit = buttonRect(prevX, y);
			playHit = buttonRect(playX, y);
			nextHit = buttonRect(nextX, y);
		} else {
			clearHits();
		}
	}

	private static boolean mouseOver(float w, float h) {
		Minecraft client = Minecraft.getInstance();
		double mx = client.mouseHandler.getScaledXPos(client.getWindow());
		double my = client.mouseHandler.getScaledYPos(client.getWindow());
		return GuiDraw.hovered(mx, my, originX, originY, w * originScale, h * originScale);
	}

	private static void drawCover(GuiGraphicsExtractor graphics, Font font, NowPlaying track, boolean live, float x, float y, float size) {
		CoverArt.bind(track);
		float radius = Math.min(5, size * 0.2f);
		GuiDraw.rounded(graphics, x, y, size, size, radius, Theme.HUD_CARD);
		if (CoverArt.ready()) {
			drawArt(graphics, x, y, size, radius, Theme.HUD_CARD);
		} else {
			GuiDraw.icon(graphics, font, ICON, x + size * 0.5f - 5f, y + size * 0.5f - 5f, live ? Theme.ACCENT : Theme.MUTED);
		}
	}

	private static void drawArt(GuiGraphicsExtractor graphics, float x, float y, float size, float radius, int fill) {
		if (!GuiDraw.coverBlit(graphics, CoverArt.id(), x, y, size, radius)) {
			GuiDraw.roundedBlit(graphics, CoverArt.id(), x, y, size, size, radius, CoverArt.size(), fill);
		}
	}

	// ---- Bar: the Hyprland watermark's pill bar, for sitting next to it

	private static final float BAR_H = 18f;
	private static final float BAR_PAD = 3f;
	private static final float BAR_PILL = BAR_H - BAR_PAD * 2f;
	private static final float BAR_TEXT_MAX = 150f;
	private static final float BAR_CONTROLS = 46f;

	private static Component barText(String value) {
		return Component.literal(value == null ? "" : value).withStyle(MenuFont.bodyLook());
	}

	private static String barLine(NowPlaying track, boolean live) {
		return live ? titleLine(track) : idleText();
	}

	private static float barWidth(Font font, NowPlaying track) {
		boolean live = track.present();
		float text = Math.min(BAR_TEXT_MAX, font.width(barText(barLine(track, live))));
		float trackPill = 4f + BAR_PILL - 2f + 5f + text + 7f + BAR_CONTROLS * reveal;
		return BAR_PAD + BAR_PILL + 3f + trackPill + BAR_PAD;
	}

	private static void drawBarLayout(GuiGraphicsExtractor graphics, Font font, NowPlaying track, boolean live) {
		float w = barWidth(font, track);
		float r = BAR_H * 0.5f;
		if (HudChrome.background()) {
			HudGlow.around(graphics, 0, 0, w, BAR_H, r, 1f);
			SignatureLook.glassBackdrop(graphics, 0, 0, w, BAR_H, r, 1f);
			GuiDraw.roundedFine(graphics, 0, 0, w, BAR_H, r, SignatureLook.glassFill(ShadowLook.FILL));
		}
		float pr = BAR_PILL * 0.5f;

		// note pill
		GuiDraw.roundedFine(graphics, BAR_PAD, BAR_PAD, BAR_PILL, BAR_PILL, pr, Theme.ACCENT);
		float iconY = Math.round(BAR_PAD + (BAR_PILL - font.lineHeight) * 0.5f);
		GuiDraw.text(graphics, font, Component.literal(track.playing() ? ICON : PAUSE).withStyle(MenuFont.ICON), BAR_PAD + 1.5f, iconY, 0xFF0B0E14, false);

		// track pill: cover, text, progress
		float px = BAR_PAD + BAR_PILL + 3f;
		float pw = w - px - BAR_PAD;
		GuiDraw.roundedFine(graphics, px, BAR_PAD, pw, BAR_PILL, pr, SignatureLook.glassFill(ShadowLook.FILL));
		float cover = BAR_PILL - 2f;
		float cx = px + 2f;
		CoverArt.bind(track);
		if (live && CoverArt.ready()) {
			drawArt(graphics, cx, BAR_PAD + 1f, cover, cover * 0.5f, ShadowLook.FILL);
		} else {
			GuiDraw.roundedFine(graphics, cx, BAR_PAD + 1f, cover, cover, cover * 0.5f, ShadowLook.CARD_HOVER);
		}
		float tx = cx + cover + 5f;
		float textMax = pw - (tx - px) - 7f - BAR_CONTROLS * reveal;
		String line = GuiDraw.ellipsize(font, barLine(track, live), textMax, false);
		// Text sits a little high so the progress line under it has room.
		float textY = Math.round(GuiDraw.middle(BAR_PAD, BAR_PILL) - (live ? 1.5f : 0f));
		GuiDraw.text(graphics, font, barText(line), tx, textY, live ? ShadowLook.TEXT : ShadowLook.MUTED, false);
		if (!live) {
			clearHits();
			return;
		}
		float lineW = pw - (tx - px) - 8f;
		float lineY = BAR_PAD + BAR_PILL - 2.5f;
		GuiDraw.roundedFine(graphics, tx, lineY, lineW, 1f, 0.5f, ShadowLook.LINE);
		GuiDraw.roundedFine(graphics, tx, lineY, Math.max(1f, lineW * progressOf(track)), 1f, 0.5f, Theme.ACCENT);
		drawControls(graphics, font, w - 2f, BAR_PAD + (BAR_PILL - 10f) * 0.5f, track, false);
	}

	/** A button's icon with some room around it, on the screen. */
	private static HudChrome.Rect buttonRect(float x, float y) {
		return new HudChrome.Rect(originX + (x - 4) * originScale, originY + (y - 2) * originScale, 18 * originScale, 16 * originScale);
	}

	private static void clearHits() {
		prevHit = HudChrome.Rect.EMPTY;
		playHit = HudChrome.Rect.EMPTY;
		nextHit = HudChrome.Rect.EMPTY;
	}

	private static String layoutKey;
	private static Layout layoutValue = Layout.CARD;

	/** The config string only changes from the menu; parse it once instead of every frame. */
	private static Layout layout() {
		String key = StrayConfig.get().musicHudLayout;
		if (key != layoutKey) {
			layoutValue = Layout.from(key);
			layoutKey = key;
		}
		return layoutValue;
	}

	private enum Layout {
		CARD(248, 46, 36, true),
		COMPACT(196, 26, 22, false),
		POSTER(132, 148, 120, true),
		DOCK(300, 30, 26, false),
		/** Watermark-height bar of pills (Hyprland look); width follows the track. */
		BAR(200, 18, 18, false);

		private final float width;
		private final float body;
		private final float idle;
		/** Whether the buttons get a row of their own below. */
		private final boolean expand;

		Layout(float width, float body, float idle, boolean expand) {
			this.width = width;
			this.body = body;
			this.idle = idle;
			this.expand = expand;
		}

		private static Layout from(String value) {
			for (Layout layout : values()) {
				if (value != null && layout.name().equalsIgnoreCase(value.trim())) {
					return layout;
				}
			}
			return CARD;
		}
	}
}
