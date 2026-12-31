package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.ui.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.TeamColor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class ScoreboardHudRenderer {
	private static final int MAX_ROWS = 15;
	private static final float PAD = 7;
	private static final float HEAD = 12;
	private static final float ROW = 10;
	private static final float MIN_W = 88;
	private static final float MAX_W = 300;
	private static final float EMPTY_H = PAD + HEAD + ROW + PAD;
	private static int layoutTick = Integer.MIN_VALUE;
	private static Layout layoutCache;

	private ScoreboardHudRenderer() {
	}

	public static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft client = Minecraft.getInstance();
		Font font = client.font;
		if (ScoreboardStrip.applies()) {
			ScoreboardStrip.extract(graphics, font);
			return;
		}
		Layout layout = layout(font);
		if (layout.lines.isEmpty() && !HudLayout.editorOpen()) {
			return;
		}
		HudLayout.apply(graphics, font, HudLayout.Id.SCOREBOARD, () -> draw(graphics, font, layout, 0, 0));
	}

	public static float drawWidth(Font font) {
		return layout(font).w;
	}

	public static float drawHeight(Font font) {
		return layout(font).h;
	}

	/** The sidebar's lines as the server sent them (own-name and lobby id settings applied), top first. */
	static List<Component> rawLines() {
		Minecraft client = Minecraft.getInstance();
		Objective objective = client.level == null || client.player == null ? null : sidebar(client.level.getScoreboard(), client.player);
		if (objective == null) {
			return List.of();
		}
		List<Component> out = new ArrayList<>();
		for (Component line : dev.stray.client.util.TabList.sidebarLines(objective.getScoreboard(), objective)) {
			if (out.size() == MAX_ROWS) {
				break;
			}
			out.add(dev.stray.client.visual.OtherNames.rewriteScoreboard(dev.stray.client.visual.LobbyIdHider.strip(line)));
		}
		return out;
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font, Layout layout, float x, float y) {
		HudChrome.panel(graphics, x, y, layout.w, layout.h, 6, Theme.WINDOW, Theme.LINE);
		float ly = y + PAD;
		if (layout.title != null) {
			float tw = GuiDraw.hudWidth(font, layout.title);
			GuiDraw.hud(graphics, font, layout.title, x + Math.round((layout.w - tw) / 2f), ly, 0xFFFFFFFF);
			ly += HEAD + 2;
		}
		for (Line line : layout.lines) {
			GuiDraw.hud(graphics, font, line.name, x + PAD + 4, ly, 0xFFFFFFFF);
			if (line.scoreWidth > 0) {
				float sx = x + layout.w - PAD - 4 - line.scoreWidth;
				GuiDraw.hud(graphics, font, line.score, sx, ly, 0xFFFFFFFF);
			}
			ly += ROW;
		}
	}

	private static Layout layout(Font font) {
		Minecraft client = Minecraft.getInstance();
		int tick = client.player == null ? -1 : client.player.tickCount;
		if (layoutCache != null && tick == layoutTick) {
			return layoutCache;
		}
		layoutTick = tick;
		layoutCache = rebuild(font);
		return layoutCache;
	}

	private static Layout rebuild(Font font) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || client.player == null) {
			return new Layout(Component.literal("Skyblock"), List.of(), MIN_W, EMPTY_H);
		}
		Objective objective = sidebar(client.level.getScoreboard(), client.player);
		if (objective == null) {
			return new Layout(Component.literal("Skyblock"), List.of(), MIN_W, EMPTY_H);
		}
		List<Line> lines = lines(objective.getScoreboard(), objective, font);
		Component title = ScoreboardHide.title(StrayConfig.get().scoreboardHide) ? null : MenuFont.applyBody(objective.getDisplayName());
		float maxLine = title == null ? 0f : GuiDraw.hudWidth(font, title);
		// At least as wide as vanilla's sidebar: its width in the vanilla font, as vanilla measures it.
		float vanilla = title == null ? 0f : font.width(objective.getDisplayName());
		for (Line line : lines) {
			maxLine = Math.max(maxLine, line.width);
			vanilla = Math.max(vanilla, line.vanilla);
		}
		maxLine = Math.max(maxLine, vanilla - 10);
		int rows = Math.max(1, lines.size());
		float w = Math.min(MAX_W, Math.max(MIN_W, maxLine + PAD * 2 + 10));
		float h = PAD + (title == null ? -2 : HEAD) + rows * ROW + PAD - 2;
		return new Layout(title, lines, w, h);
	}

	private static Objective sidebar(Scoreboard scoreboard, LocalPlayer player) {
		Objective objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
		PlayerTeam team = scoreboard.getPlayersTeam(player.getScoreboardName());
		DisplaySlot colored = team == null ? null : team.getColor().map(TeamColor::displaySlot).orElse(null);
		if (colored != null) {
			Objective teamObjective = scoreboard.getDisplayObjective(colored);
			if (teamObjective != null) {
				return teamObjective;
			}
		}
		return objective;
	}

	private static List<Line> lines(Scoreboard scoreboard, Objective objective, Font font) {
		List<PlayerScoreEntry> entries = new ArrayList<>();
		for (PlayerScoreEntry entry : scoreboard.listPlayerScores(objective)) {
			if (!entry.isHidden()) {
				entries.add(entry);
			}
		}
		entries.sort(Comparator.comparingInt(PlayerScoreEntry::value).reversed());
		if (entries.size() > MAX_ROWS) {
			entries = entries.subList(0, MAX_ROWS);
		}
		List<String> texts = new ArrayList<>(entries.size());
		for (PlayerScoreEntry entry : entries) {
			Component raw = entry.display() != null ? entry.display() : Component.literal(entry.owner());
			texts.add(PlayerTeam.formatNameForTeam(scoreboard.getPlayersTeam(entry.owner()), raw).getString());
		}
		boolean[] hidden = ScoreboardHide.hidden(texts, StrayConfig.get().scoreboardHide);
		List<Line> out = new ArrayList<>(entries.size());
		for (int i = 0; i < hidden.length; i++) {
			if (hidden[i]) {
				continue;
			}
			PlayerScoreEntry entry = entries.get(i);
			Component raw = entry.display() != null ? entry.display() : Component.literal(entry.owner());
			Component name = MenuFont.applyBody(dev.stray.client.visual.OtherNames.rewriteScoreboard(dev.stray.client.visual.LobbyIdHider.strip(
				PlayerTeam.formatNameForTeam(scoreboard.getPlayersTeam(entry.owner()), raw))));
			Component score = MenuFont.applyBody(entry.formatValue(objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT)));
			int scoreWidth = score.getString().isBlank() ? 0 : GuiDraw.hudWidth(font, score);
			float width = GuiDraw.hudWidth(font, name) + 8 + scoreWidth;
			Component vanillaName = PlayerTeam.formatNameForTeam(scoreboard.getPlayersTeam(entry.owner()), raw);
			Component vanillaScore = entry.formatValue(objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT));
			int vanilla = font.width(vanillaName) + (vanillaScore.getString().isBlank() ? 0 : font.width(": ") + font.width(vanillaScore));
			out.add(new Line(name, score, width, scoreWidth, vanilla));
		}
		return out;
	}

	private record Line(Component name, Component score, float width, int scoreWidth, int vanilla) {
	}

	/** No title when it is hidden. */
	private record Layout(Component title, List<Line> lines, float w, float h) {
	}
}
