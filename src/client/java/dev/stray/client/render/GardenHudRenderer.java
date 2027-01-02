package dev.stray.client.render;

import dev.stray.Edition;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.farming.CropFever;
import dev.stray.client.farming.PestCooldown;
import dev.stray.client.farming.PestCooldown.Snap;
import dev.stray.client.farming.PestLoadoutSwap;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.ui.Theme;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** Garden HUDs: pest cooldown and crop fever (the composter has its own renderer). */
public final class GardenHudRenderer {
	private static final float PAD = 5f;
	static final float HEIGHT = PAD * 2f + 10f;
	private static final int RED = 0xFFFF5A4A;

	private GardenHudRenderer() {
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (screen instanceof AbstractContainerScreen<?>) {
				ScreenEvents.afterExtract(screen).register((opened, graphics, mouseX, mouseY, tick) -> {
					HudChrome.beginHud();
					try {
						extract(graphics);
					} finally {
						HudChrome.endHud();
					}
				});
			}
		});
	}

	static float cooldownWidth(Font font) {
		return HudChrome.lineWidth(font, cooldownLabel(PestCooldown.snap()), PAD);
	}

	static float cropFeverWidth(Font font) {
		return HudChrome.lineWidth(font, CropFever.label(), PAD);
	}

	static void extract(GuiGraphicsExtractor graphics) {
		if (HudLayout.hudOff()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		Font font = client.font;
		drawPestSwapDebug(graphics, font);
		boolean editor = HudLayout.editorOpen();
		if (!SkyblockLocation.inGarden() && !editor) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		if (config.pestCooldownHudEnabled && (client.gui.screen() == null || editor)) {
			Snap snap = PestCooldown.snap();
			if (editor || counting(snap)) {
				boolean soon = snap.present() && (snap.kind() == PestCooldown.Kind.MAX
					|| snap.kind() == PestCooldown.Kind.COUNTING && snap.seconds() <= PestCooldown.SWAP_LEAD_SECONDS);
				HudLayout.begin(graphics, font, HudLayout.Id.PEST_COOLDOWN);
				HudChrome.line(graphics, font, cooldownLabel(snap), PAD, PestCooldown.spawnWaitCounting() ? Theme.ACCENT : soon ? RED : Theme.TEXT);
				HudLayout.end(graphics);
			}
		}
		if (config.cropFeverHudEnabled && (CropFever.active() || editor)) {
			HudLayout.begin(graphics, font, HudLayout.Id.CROP_FEVER);
			HudChrome.line(graphics, font, CropFever.label(), PAD, CropFever.active() && CropFever.secondsLeft() <= 10 ? RED : Theme.ACCENT);
			HudLayout.end(graphics);
		}
	}

	/** Whether there is a cooldown (or the wait for the spawn after it) to show. */
	private static boolean counting(Snap snap) {
		return snap.present() && (snap.kind() != PestCooldown.Kind.READY || PestCooldown.spawnWaitActive());
	}

	private static String cooldownLabel(Snap snap) {
		return (counting(snap) ? snap : Snap.sample()).label();
	}

	private static void drawPestSwapDebug(GuiGraphicsExtractor graphics, Font font) {
		if (!Edition.LEGIT) {
			PestLoadoutSwap.DebugHud hud = PestLoadoutSwap.debugHud();
			if (hud == null) {
				return;
			}
			float titleW = GuiDraw.smallWidth(font, hud.title());
			float timerW = GuiDraw.smallWidth(font, hud.timer());
			float width = PAD * 2f + titleW + 8f + timerW + 2f;
			graphics.pose().pushMatrix();
			graphics.pose().translate(Math.max(4f, (graphics.guiWidth() - width) * 0.5f), 32f);
			HudChrome.panel(graphics, 0, 0, width, HEIGHT);
			GuiDraw.small(graphics, font, hud.title(), PAD + 1, PAD, hud.soon() ? RED : Theme.ACCENT);
			GuiDraw.small(graphics, font, hud.timer(), width - PAD - timerW, PAD, hud.soon() ? RED : Theme.TEXT);
			graphics.pose().popMatrix();
		}
	}
}
