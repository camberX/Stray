package dev.stray.client.menu;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mixin.AbstractContainerScreenAccessor;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.ui.ContainerChrome;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/** The panel beside the Accessory Bag Thaumaturgy and Stats Tuning menus with your speed in a dungeon ({@link DungeonStats}). */
public final class DungeonStatsPanel {
	private static final int WIDTH = 170;
	private static final int MIN_WIDTH = 120;
	private static final int PAD = 6;
	private static final int ROW = 11;

	/** Something to click in a panel beside a menu; {@link dev.stray.client.mining.HotmPlan}'s uses the same ones. */
	public record Hit(float x, float y, float w, float h, Runnable run) {
	}

	private static final List<Hit> hits = new ArrayList<>();
	private static boolean open;
	private static int wisdomY;
	private static int x, y, w, h;
	private static boolean pressed;
	private static DungeonStats.Inputs in;
	private static DungeonStats.Result result;
	private static long nextUpdate;

	private DungeonStatsPanel() {
	}

	private static boolean applies(AbstractContainerScreen<?> screen) {
		return StrayConfig.get().dungeonStats && SkyblockLocation.inSkyblock && DungeonStats.thaumaturgy(screen);
	}

	public static void extract(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		w = 0;
		DungeonStats.read(screen);
		if (!applies(screen)) {
			open = false;
			return;
		}
		AbstractContainerScreenAccessor box = (AbstractContainerScreenAccessor) screen;
		int left = box.stray$leftPos() - ContainerChrome.margin(screen);
		if (left - 8 < MIN_WIDTH) {
			return; // no space beside the menu at this GUI scale
		}
		long now = System.currentTimeMillis();
		if (in == null || now >= nextUpdate) {
			nextUpdate = now + 200;
			in = DungeonStats.inputs();
			result = DungeonStats.compute(in);
		}
		StrayConfig config = StrayConfig.get();
		Theme.refresh();
		Font font = Minecraft.getInstance().font;
		List<String> notes = DungeonStats.missing();
		List<String> lines = new ArrayList<>();
		DungeonStats.Held held = DungeonStats.fastestHeld(in);
		if (held != null) {
			lines.add("Holding " + held.name() + ": " + Math.round(held.speed()) + " speed");
		}
		lines.add("With " + DungeonStats.potionName());
		if (in.berserk() > 0) {
			lines.add("As Berserk: +" + in.berserk() + " speed");
		}
		if (config.dungeonStatsCheck.length == 2) {
			lines.add("Last run: speed " + config.dungeonStatsCheck[0] + ", calculated " + config.dungeonStatsCheck[1]);
		}
		boolean lastWisdom = config.dungeonStatsLastWisdom > 0 && config.dungeonStatsLastWisdom != config.dungeonStatsWisdom;
		w = Math.min(WIDTH, left - 8);
		h = 18 + 17 + 33 + 14 + (lastWisdom ? 11 : 0) + 4 + (lines.size() + notes.size()) * 10 + 3;
		x = left - w - 4;
		y = Math.max(4, Math.min(box.stray$topPos(), screen.height - h - 4));
		int in0 = x + PAD;
		int inner = w - PAD * 2;
		int c3 = in0 + inner;
		hits.clear();

		GuiDraw.roundedFine(graphics, x, y, w, h, 5, Theme.HUD_WINDOW);
		GuiDraw.small(graphics, font, "Speed in dungeons", in0, y + 5, Theme.ACCENT);
		int at = y + 18;
		int half = (inner - 4) / 2;
		int floorAt = Math.floorMod(config.dungeonStatsFloor, DungeonStats.FLOORS.length);
		field(graphics, font, hits, in0, at, inner, DungeonStats.FLOORS[floorAt], open, mouseX, mouseY, () -> open = !open);
		int menuY = at + 14;
		at += 17;

		boolean hidden = DungeonStats.speedHidden(in);
		tile(graphics, font, in0, at, half, "At the start", result.start(), hidden);
		tile(graphics, font, in0 + half + 4, at, half, "With blessings", result.blessed(), hidden);
		at += 33;

		wisdomY = at;
		GuiDraw.small(graphics, font, "Wisdom", in0, at + 2, Theme.TEXT);
		step(graphics, font, c3 - 44, at, "-", mouseX, mouseY, () -> wisdom(config.dungeonStatsWisdom - 1));
		String level = String.valueOf(config.dungeonStatsWisdom);
		GuiDraw.small(graphics, font, level, c3 - 22 - GuiDraw.smallWidth(font, level) / 2f, at + 2, config.dungeonStatsWisdom > 0 ? Theme.ACCENT : Theme.MUTED);
		step(graphics, font, c3 - 10, at, "+", mouseX, mouseY, () -> wisdom(config.dungeonStatsWisdom + 1));
		at += 14;
		if (lastWisdom) {
			String text = "Use last run: " + config.dungeonStatsLastWisdom;
			int width = GuiDraw.smallWidth(font, text);
			boolean over = GuiDraw.hovered(mouseX, mouseY, in0, at - 2, width, ROW);
			GuiDraw.small(graphics, font, text, in0, at, over ? Theme.TEXT : Theme.ACCENT);
			hits.add(new Hit(in0, at - 2, width, ROW, () -> wisdom(config.dungeonStatsLastWisdom)));
			at += 11;
		}
		at += 4;
		for (String line : lines) {
			GuiDraw.small(graphics, font, ContainerValue.fit(font, line, inner), in0, at, Theme.MUTED);
			at += 10;
		}
		for (String note : notes) {
			GuiDraw.small(graphics, font, ContainerValue.fit(font, note, inner), in0, at, Theme.WARN);
			at += 10;
		}

		if (open) {
			menu(graphics, font, hits, in0, menuY, inner, DungeonStats.FLOORS, floorAt, mouseX, mouseY, i -> config.dungeonStatsFloor = i, () -> open = false);
		}
	}

	private static void wisdom(int level) {
		StrayConfig config = StrayConfig.get();
		config.dungeonStatsWisdom = Math.clamp(level, 0, 60);
		config.save();
	}

	private static String value(double value, boolean least) {
		return Double.isNaN(value) ? "?" : String.format(Locale.ROOT, "%,d", Math.round(value)) + (least ? "+" : "");
	}

	private static void tile(GuiGraphicsExtractor graphics, Font font, int tileX, int tileY, int width, String label, double speed, boolean least) {
		GuiDraw.roundedFine(graphics, tileX, tileY, width, 29, 3, Theme.HUD_CARD);
		GuiDraw.small(graphics, font, ContainerValue.fit(font, label, width - 8), tileX + 5, tileY + 4, Theme.MUTED);
		GuiDraw.menu(graphics, font, value(speed, least), tileX + 5, tileY + 15, Theme.TEXT);
		if (speed >= in.cap()) {
			GuiDraw.small(graphics, font, "cap", tileX + width - 5 - GuiDraw.smallWidth(font, "cap"), tileY + 17, Theme.ACCENT);
		}
	}

	/** A dropdown without its choices. */
	public static void field(GuiGraphicsExtractor graphics, Font font, List<Hit> hits, int fieldX, int fieldY, int width, String text, boolean open, int mouseX, int mouseY, Runnable toggle) {
		boolean over = GuiDraw.hovered(mouseX, mouseY, fieldX, fieldY, width, 13);
		GuiDraw.roundedFine(graphics, fieldX, fieldY, width, 13, 3, over ? Theme.HUD_CARD_HOVER : Theme.HUD_CARD);
		GuiDraw.small(graphics, font, ContainerValue.fit(font, text, width - 18), fieldX + 5, fieldY + 3, Theme.TEXT);
		float cx = fieldX + width - 8;
		float cy = fieldY + 6;
		GuiDraw.polyline(graphics, new float[]{cx - 2.5f, cy - 1, cx, cy + 1.5f, cx + 2.5f, cy - 1}, 3, 1, Theme.MUTED, true);
		hits.add(new Hit(fieldX, fieldY, width, 13, toggle));
	}

	/** The choices of an open dropdown. */
	public static void menu(GuiGraphicsExtractor graphics, Font font, List<Hit> hits, int menuX, int menuY, int width, String[] names, int selected, int mouseX, int mouseY, IntConsumer pick, Runnable close) {
		GuiDraw.roundedFine(graphics, menuX, menuY, width, names.length * 12 + 4, 3, Theme.WINDOW_SOLID | 0xFF000000);
		List<Hit> items = new ArrayList<>();
		for (int i = 0; i < names.length; i++) {
			int index = i;
			int itemY = menuY + 2 + i * 12;
			boolean over = GuiDraw.hovered(mouseX, mouseY, menuX, itemY, width, 12);
			GuiDraw.small(graphics, font, ContainerValue.fit(font, names[i], width - 10), menuX + 5, itemY + 3, i == selected ? Theme.ACCENT : over ? Theme.TEXT : Theme.MUTED);
			items.add(new Hit(menuX, itemY, width, 12, () -> {
				pick.accept(index);
				StrayConfig.get().save();
				close.run();
			}));
		}
		hits.addAll(0, items); // on top of what it covers
	}

	private static void step(GuiGraphicsExtractor graphics, Font font, int stepX, int stepY, String sign, int mouseX, int mouseY, Runnable run) {
		boolean over = GuiDraw.hovered(mouseX, mouseY, stepX, stepY, 10, 10);
		GuiDraw.roundedFine(graphics, stepX, stepY, 10, 10, 2, over ? Theme.HUD_CARD_HOVER : Theme.HUD_CARD);
		GuiDraw.small(graphics, font, sign, stepX + 5 - GuiDraw.smallWidth(font, sign) / 2f, stepY + 1, over ? Theme.TEXT : Theme.MUTED);
		hits.add(new Hit(stepX, stepY, 10, 10, run));
	}

	// ------------------------------------------------------------------ mouse

	private static boolean over(AbstractContainerScreen<?> screen, double mouseX, double mouseY) {
		return w > 0 && applies(screen) && StorageOverlay.in(mouseX, mouseY, x, y, w, h);
	}

	/** Runs what lies under the mouse; false when nothing does. */
	public static boolean click(List<Hit> hits, MouseButtonEvent event) {
		for (Hit hit : List.copyOf(hits)) {
			if (event.x() >= hit.x && event.x() < hit.x + hit.w && event.y() >= hit.y && event.y() < hit.y + hit.h) {
				hit.run.run();
				return true;
			}
		}
		return false;
	}

	/** The panel lies outside the menu: a click that isn't taken here would throw the held item. */
	public static boolean mouseClicked(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
		pressed = over(screen, event.x(), event.y());
		if (pressed && MouseButtons.left(event)) {
			if (click(hits, event)) {
				nextUpdate = 0;
			} else {
				open = false;
			}
		}
		return pressed;
	}

	public static boolean mouseReleased() {
		boolean ours = pressed;
		pressed = false;
		return ours;
	}

	public static boolean mouseScrolled(AbstractContainerScreen<?> screen, double mouseX, double mouseY, double amount) {
		if (!over(screen, mouseX, mouseY)) {
			return false;
		}
		if (!open && mouseY >= wisdomY && mouseY < wisdomY + ROW) {
			wisdom(StrayConfig.get().dungeonStatsWisdom + (amount > 0 ? 1 : -1));
			nextUpdate = 0;
		}
		return true;
	}
}
