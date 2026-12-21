package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.farming.CropFever;
import dev.stray.client.farming.PestCooldown;
import dev.stray.client.farming.PestCooldown.Snap;
import dev.stray.client.farming.PestLoadoutSwap;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.ui.HudEditorScreen;
import dev.stray.client.ui.Theme;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** Garden HUDs: pest cooldown and crop fever (the composter has its own renderer). */
public final class GardenHudRenderer {
	private static final float PAD = 5f;
	private static final float LINE = 10f;

	private GardenHudRenderer() {
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (screen instanceof HudEditorScreen) {
				return;
			}
			ScreenEvents.afterExtract(screen).register((opened, graphics, mouseX, mouseY, tick) -> {
				if (opened instanceof AbstractContainerScreen<?>) {
					HudChrome.beginHud();
					try {
						paint(graphics);
					} finally {
						HudChrome.endHud();
					}
				}
			});
		});
	}

	public static float pestCooldownWidth(Font font) {
		return timeWidth(font, cooldownLabel());
	}

	public static float cropFeverWidth(Font font) {
		return timeWidth(font, CropFever.label());
	}

	public static float cropFeverHeight() {
		return PAD * 2f + LINE;
	}

	public static float pestCooldownHeight() {
		return PAD * 2f + LINE;
	}

	static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		paint(graphics);
	}

	private static void paint(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.gui.hud.isHidden()) {
			return;
		}
		drawPestSwapDebug(graphics, client.font);
		boolean garden = SkyblockLocation.inGarden() || HudLayout.editorOpen();
		if (!garden) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		if (config.pestCooldownHudEnabled && (client.gui.screen() == null || HudLayout.editorOpen())) {
			Snap snap = PestCooldown.snap();
			if (showPestCooldown(snap)) {
				HudLayout.Box box = HudLayout.box(HudLayout.Id.PEST_COOLDOWN, client.font, graphics.guiWidth(), graphics.guiHeight());
				HudChrome.element(HudLayout.Id.PEST_COOLDOWN);
				drawPestCooldown(graphics, client.font, box.x(), box.y(), HudLayout.scale(HudLayout.Id.PEST_COOLDOWN), snap);
			}
		}
		if (config.cropFeverHudEnabled && (CropFever.active() || HudLayout.editorOpen())) {
			HudLayout.Box box = HudLayout.box(HudLayout.Id.CROP_FEVER, client.font, graphics.guiWidth(), graphics.guiHeight());
			HudChrome.element(HudLayout.Id.CROP_FEVER);
			drawCropFever(graphics, client.font, box.x(), box.y(), HudLayout.scale(HudLayout.Id.CROP_FEVER));
		}
	}

	private static boolean showPestCooldown(Snap snap) {
		if (HudLayout.editorOpen()) {
			return true;
		}
		if (!snap.present()) {
			return false;
		}
		if (snap.kind() == PestCooldown.Kind.READY) {
			return PestCooldown.spawnWaitActive();
		}
		return true;
	}

	private static String cooldownLabel() {
		Snap snap = PestCooldown.snap();
		if (snap.present() && (snap.kind() != PestCooldown.Kind.READY || PestCooldown.spawnWaitActive())) {
			return snap.label();
		}
		return Snap.sample().label();
	}

	private static float timeWidth(Font font, String text) {
		return GuiDraw.smallWidth(font, text) + PAD * 2f + 2f;
	}

	private static void drawPestSwapDebug(GuiGraphicsExtractor graphics, Font font) {
		if (!dev.stray.Edition.LEGIT) {
			PestLoadoutSwap.DebugHud hud = PestLoadoutSwap.debugHud();
			if (hud == null) {
				return;
			}
			float titleW = GuiDraw.smallWidth(font, hud.title());
			float timerW = GuiDraw.smallWidth(font, hud.timer());
			float width = PAD * 2f + titleW + 8f + timerW + 2f;
			float x = Math.max(4f, (graphics.guiWidth() - width) * 0.5f);
			begin(graphics, x, 32f, 1f, width, PAD * 2f + LINE);
			int titleColor = hud.soon() ? 0xFFFF5A4A : Theme.ACCENT;
			int timerColor = hud.soon() ? 0xFFFF5A4A : Theme.TEXT;
			GuiDraw.small(graphics, font, hud.title(), PAD + 1, PAD, titleColor);
			GuiDraw.small(graphics, font, hud.timer(), width - PAD - timerW, PAD, timerColor);
			graphics.pose().popMatrix();
		}
	}

	private static void drawCropFever(GuiGraphicsExtractor graphics, Font font, float x, float y, float scale) {
		boolean live = CropFever.active();
		String text = CropFever.label();
		int color = live && CropFever.secondsLeft() <= 10 ? 0xFFFF5A4A : Theme.ACCENT;
		float width = timeWidth(font, text);
		begin(graphics, x, y, scale, width, cropFeverHeight());
		GuiDraw.small(graphics, font, text, PAD + 1, PAD, color);
		graphics.pose().popMatrix();
	}

	private static void drawPestCooldown(
		GuiGraphicsExtractor graphics,
		Font font,
		float x,
		float y,
		float scale,
		Snap value
	) {
		boolean wait = value.present() && value.kind() == PestCooldown.Kind.READY && PestCooldown.spawnWaitActive();
		String text = value.present() && (value.kind() != PestCooldown.Kind.READY || wait) ? value.label() : Snap.sample().label();
		boolean swap = value.present() && value.kind() == PestCooldown.Kind.COUNTING && value.seconds() <= PestCooldown.SWAP_LEAD_SECONDS;
		int color = PestCooldown.spawnWaitCounting() ? Theme.ACCENT
			: value.present() && (value.kind() == PestCooldown.Kind.MAX || swap) ? 0xFFFF5A4A : Theme.TEXT;
		float width = timeWidth(font, text);
		begin(graphics, x, y, scale, width, pestCooldownHeight());
		GuiDraw.small(graphics, font, text, PAD + 1, PAD, color);
		graphics.pose().popMatrix();
	}

	private static void begin(GuiGraphicsExtractor graphics, float x, float y, float scale, float w, float h) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		if (scale != 1f) {
			graphics.pose().scale(scale, scale);
		}
		HudChrome.panel(graphics, 0, 0, w, h, 5, Theme.HUD_WINDOW, Theme.HUD_LINE);
	}
}
