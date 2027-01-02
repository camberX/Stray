package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.item.ItemStorage;
import dev.stray.client.item.RawmatsTracker;
import dev.stray.client.item.SkyblockProfileApi;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class RawmatsHudRenderer {
	public static final float WIDTH = 236;
	private static final float PAD = 7;
	private static final float HEAD = 28;
	private static final float ROW = 18;
	private static final float ROW_NOTE = 26;
	private static final float ICON = 16;
	private static final int MAX_ROWS = 10;
	private static HudChrome.Rect modeHit = HudChrome.Rect.EMPTY;
	private static HudChrome.Rect displayHit = HudChrome.Rect.EMPTY;

	private RawmatsHudRenderer() {
	}

	public static float drawHeight() {
		RawmatsTracker.Snapshot snap = RawmatsTracker.snapshot();
		return snap.present() || HudLayout.editorOpen() ? heightOf(snap) : 0;
	}

	public static boolean mouseClicked(MouseButtonEvent event) {
		StrayConfig config = StrayConfig.get();
		if (!MouseButtons.left(event) || !config.rawmatsHudEnabled || !(Minecraft.getInstance().gui.screen() instanceof ChatScreen)) {
			return false;
		}
		if (displayHit.contains(event.x(), event.y())) {
			config.cycleRawmatsDisplay();
		} else if (modeHit.contains(event.x(), event.y())) {
			config.cycleRawmatsMode();
		} else {
			return false;
		}
		config.save();
		return true;
	}

	static void extract(GuiGraphicsExtractor graphics) {
		modeHit = HudChrome.Rect.EMPTY;
		displayHit = HudChrome.Rect.EMPTY;
		Minecraft client = Minecraft.getInstance();
		if (client.gui.hud.isHidden() || !StrayConfig.get().rawmatsHudEnabled) {
			return;
		}
		RawmatsTracker.Snapshot snap = RawmatsTracker.snapshot();
		if (snap.present() || HudLayout.editorOpen()) {
			HudLayout.Box box = HudLayout.begin(graphics, client.font, HudLayout.Id.RAWMATS);
			draw(graphics, client, box.x(), box.y(), HudLayout.scale(HudLayout.Id.RAWMATS), snap);
			HudLayout.end(graphics);
		}
	}

	private static void draw(GuiGraphicsExtractor graphics, Minecraft client, float x, float y, float scale, RawmatsTracker.Snapshot snap) {
		Font font = client.font;
		HudChrome.panel(graphics, 0, 0, WIDTH, heightOf(snap));
		GuiDraw.small(graphics, font, "RAW MATS", PAD + 4, PAD + 1, Theme.ACCENT);
		StrayConfig config = StrayConfig.get();
		String mode = config.rawmatsModeLabel();
		String display = config.rawmatsDisplayLabel();
		float modeW = GuiDraw.smallWidth(font, mode);
		float displayW = GuiDraw.smallWidth(font, display);
		int switchColor = client.gui.screen() instanceof ChatScreen ? Theme.ACCENT : Theme.MUTED;
		float modeX = WIDTH - PAD - modeW;
		float displayX = modeX - 8 - displayW;
		GuiDraw.small(graphics, font, display, displayX, PAD + 1, switchColor);
		GuiDraw.small(graphics, font, mode, modeX, PAD + 1, switchColor);
		displayHit = new HudChrome.Rect(x + displayX * scale, y + PAD * scale, (displayW + 6) * scale, 12 * scale);
		modeHit = new HudChrome.Rect(x + modeX * scale, y + PAD * scale, (modeW + 8) * scale, 12 * scale);

		if (!snap.present()) {
			GuiDraw.menu(graphics, font, "No item tracked", PAD + 4, PAD + 12, Theme.TEXT);
			GuiDraw.small(graphics, font, "/st rawmats <id> [count]", PAD + 4, PAD + 24, Theme.MUTED);
			return;
		}

		boolean remaining = config.rawmatsRemaining;
		String right = snap.finished() ? "Done" : snap.complete() + "/" + snap.total() + "  "
			+ (remaining ? format(remainingTotal(snap)) + " left" : Math.round(snap.progress() * 100f) + "%");
		float rightX = WIDTH - PAD - GuiDraw.smallWidth(font, right);
		GuiDraw.small(graphics, font, right, rightX, PAD + 12, Theme.MUTED);
		// The name gives way first, so the amount is always readable.
		String made = snap.made() > 0L ? " " + snap.made() + "/" + snap.crafts() + (config.rawmatsCountOwned ? "" : " made")
			: snap.crafts() > 1L ? " ×" + snap.crafts() : "";
		String name = GuiDraw.ellipsize(font, snap.name(), rightX - PAD - 12 - GuiDraw.menuWidth(font, made), false);
		GuiDraw.menu(graphics, font, name + made, PAD + 4, PAD + 12, Theme.TEXT);

		if (snap.lines().isEmpty()) {
			GuiDraw.small(graphics, font, snap.finished() ? (config.rawmatsCountOwned ? "You have them all" : "All made") : snap.recipe() ? "No ingredients" : "No craft recipe", PAD + 4, HEAD + 2, Theme.MUTED);
			return;
		}
		List<RawmatsTracker.Line> lines = visible(snap);
		if (lines.isEmpty()) {
			GuiDraw.small(graphics, font, "None remaining", PAD + 4, HEAD + 2, Theme.ACCENT);
			return;
		}

		float rowY = HEAD;
		for (int i = 0; i < Math.min(MAX_ROWS, lines.size()); i++) {
			RawmatsTracker.Line line = lines.get(i);
			String amount = remaining ? format(line.remaining()) + " left" : format(line.have()) + "/" + format(line.need());
			row(graphics, font, client.player, line.icon(), 200 + i, line.name(), line.hasNote() ? line.note() : null, amount, rowY, line.have(), line.progress(), line.done());
			rowY += rowHeight(line);
		}
		if (lines.size() > MAX_ROWS) {
			ForgeCraftHud.more(graphics, font, lines.size() - MAX_ROWS, rowY);
			rowY += 12;
		}
		String hint = storageHint(snap);
		if (hint != null) {
			GuiDraw.small(graphics, font, hint, PAD + 4, rowY + 1, Theme.MUTED);
		}
	}

	/** One material: icon, name, amount and a bar, with a second line of text when there is a {@code note}. */
	static void row(GuiGraphicsExtractor graphics, Font font, LocalPlayer player, ItemStack icon, int seed, String name, String note,
		String amount, float y, long have, float progress, boolean done) {
		float iconY = note != null ? y + 5 : y + 1;
		GuiDraw.rounded(graphics, PAD, iconY, ICON, ICON, 3, Theme.HUD_TRACK);
		if (icon != null && !icon.isEmpty() && player != null) {
			graphics.item(player, icon, Math.round(PAD), Math.round(iconY), seed);
		}
		float textX = PAD + ICON + 4;
		float amountW = GuiDraw.smallWidth(font, amount);
		GuiDraw.small(graphics, font, GuiDraw.ellipsize(font, name, WIDTH - textX - amountW - PAD - 8, true), textX, y + 1, done ? Theme.ACCENT : Theme.TEXT);
		GuiDraw.small(graphics, font, amount, WIDTH - PAD - amountW, y + 1, done ? Theme.ACCENT : Theme.MUTED);
		if (note != null) {
			GuiDraw.small(graphics, font, GuiDraw.ellipsize(font, note, WIDTH - textX - PAD - 4, true), textX, y + 10, Theme.MUTED);
		}
		float barW = WIDTH - textX - PAD;
		float barY = note != null ? y + 20 : y + 12;
		GuiDraw.rounded(graphics, textX, barY, barW, 2.5f, 1.2f, Theme.HUD_TRACK);
		float filled = Math.max(have > 0L ? 2f : 0f, barW * progress);
		GuiDraw.rounded(graphics, textX, barY, filled, 2.5f, 1.2f, done ? Theme.ACCENT : Theme.ACCENT_DIM);
	}

	private static float heightOf(RawmatsTracker.Snapshot snap) {
		if (!snap.present()) {
			return 44;
		}
		List<RawmatsTracker.Line> lines = visible(snap);
		float rows = lines.isEmpty() ? ROW : 0f;
		for (int i = 0; i < Math.min(MAX_ROWS, lines.size()); i++) {
			rows += rowHeight(lines.get(i));
		}
		return HEAD + PAD + rows + (lines.size() > MAX_ROWS ? 12 : 0) + (storageHint(snap) != null ? 12 : 0) + PAD;
	}

	private static float rowHeight(RawmatsTracker.Line line) {
		return line.hasNote() ? ROW_NOTE : ROW;
	}

	private static String storageHint(RawmatsTracker.Snapshot snap) {
		if (ItemStorage.hasApiStorage()) {
			return null;
		}
		return switch (SkyblockProfileApi.status()) {
			case LOADING, IDLE -> "Loading Ender Chest, backpacks, and sacks";
			case ERROR -> "Couldn't load Ender Chest / backpacks / sacks";
			default -> snap.sawEnder() && snap.sawBackpack() && snap.sawSacks() ? null : "Open Ender Chest, backpacks, and sacks to count them";
		};
	}

	private static List<RawmatsTracker.Line> visible(RawmatsTracker.Snapshot snap) {
		List<RawmatsTracker.Line> lines = snap.lines();
		if (!StrayConfig.get().rawmatsRemaining) {
			return lines;
		}
		List<RawmatsTracker.Line> left = new ArrayList<>();
		for (RawmatsTracker.Line line : lines) {
			if (!line.done()) {
				left.add(line);
			}
		}
		return left;
	}

	private static long remainingTotal(RawmatsTracker.Snapshot snap) {
		long total = 0L;
		for (RawmatsTracker.Line line : snap.lines()) {
			total += line.remaining();
		}
		return total;
	}

	static String format(long value) {
		return value < 1_000L ? Long.toString(value)
			: value < 10_000L ? String.format(Locale.ROOT, "%.1fk", value / 1000d)
			: value < 1_000_000L ? value / 1000L + "k"
			: value < 10_000_000L ? String.format(Locale.ROOT, "%.1fm", value / 1_000_000d)
			: value / 1_000_000L + "m";
	}
}
