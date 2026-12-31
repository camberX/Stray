package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.pip.PipCapture;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

public final class PipHudRenderer {
	public static final float WIDTH = 240f;
	private static final float PAD = 3f;

	private PipHudRenderer() {
	}

	public static float drawWidth() {
		return WIDTH + PAD * 2f;
	}

	public static float drawHeight() {
		return StrayConfig.get().pipEnabled ? PAD * 2f + WIDTH / PipCapture.aspect() : 0f;
	}

	static void extract(GuiGraphicsExtractor graphics) {
		if (HudLayout.hudOff() || !StrayConfig.get().pipEnabled) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		PipCapture.upload();
		HudLayout.apply(graphics, font, HudLayout.Id.PIP, () -> draw(graphics, font));
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font) {
		float w = drawWidth();
		float h = drawHeight();
		HudChrome.panel(graphics, 0, 0, w, h);
		float viewW = w - PAD * 2f;
		float viewH = h - PAD * 2f;
		if (PipCapture.hasFrame()) {
			int texW = PipCapture.texWidth();
			int texH = PipCapture.texHeight();
			int alpha = Mth.clamp(Math.round(StrayConfig.get().pipOpacity * 255f), 32, 255);
			GuiDraw.blit(graphics, PipCapture.TEXTURE, PAD, PAD, viewW, viewH, 0f, 0f, texW, texH, texW, texH, Theme.withAlpha(0xFFFFFF, alpha));
		} else {
			GuiDraw.rounded(graphics, PAD, PAD, viewW, viewH, 4, Theme.HUD_CARD);
			String hint = HudLayout.editorOpen() ? "Select a window in HUD" : PipCapture.supported() ? "Select a window" : "Windows only";
			GuiDraw.small(graphics, font, hint, PAD + 6, PAD + viewH * 0.5f - 4, Theme.MUTED);
		}
	}
}
