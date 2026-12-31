package dev.stray.client.farming;

import dev.stray.client.util.TabList;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The garden pest count from the sidebar: {@code xN} on the garden / plot row, 0 once that row is clear. */
public final class PestScoreboard {
	/** Scoreboard pest row keeps the pest icon and ends in {@code xN}. */
	private static final Pattern BOARD_COUNT = Pattern.compile(
		"(?i)(?:the garden|plot\\s*-\\s*.+?)\\s*[\\uE018\\uE07F]?\\s*x\\s*(\\d+)\\s*$"
	);
	/** Same row with the icon gone means the garden is clear. The {@code ⏣} area line is not this row. */
	private static final Pattern BOARD_CLEAR = Pattern.compile(
		"(?i)^[^\\p{L}⏣]*+(?:the garden|plot\\s*-\\s*\\S.*)$"
	);

	private PestScoreboard() {
	}

	/** Pests on the sidebar row, 0 when it reads clear, -1 when there is no such row. */
	public static int count(Minecraft client) {
		int count = -1;
		for (String line : sidebar(client, false, line -> PestCooldown.clean(line.getString()))) {
			Matcher counted = BOARD_COUNT.matcher(line);
			if (counted.find()) {
				count = Math.max(count, PestCooldown.digits(counted.group(1), 1));
			} else if (count <= 0 && BOARD_CLEAR.matcher(line).matches()) {
				count = 0;
			}
		}
		return count;
	}

	/** The sidebar's cleaned, non-empty lines from top to bottom, with its title first when asked for. */
	static List<String> sidebar(Minecraft client, boolean title, Function<Component, String> clean) {
		if (client.level == null || client.player == null) {
			return List.of();
		}
		Scoreboard scoreboard = client.level.getScoreboard();
		Objective objective = TabList.sidebarObjective(scoreboard, client.player.getScoreboardName());
		if (objective == null) {
			return List.of();
		}
		List<Component> raw = new ArrayList<>(TabList.sidebarLines(scoreboard, objective));
		if (title) {
			raw.addFirst(objective.getDisplayName());
		}
		return raw.stream().map(clean).filter(line -> !line.isEmpty()).toList();
	}
}
