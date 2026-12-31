package dev.stray.client.util;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.TeamColor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Reading the tab list and the sidebar the way vanilla shows them. */
public final class TabList {
	private TabList() {
	}

	/** A tab list entry's name as the tab list shows it: the server's display name, else the team-formatted profile name. */
	public static Component displayName(PlayerInfo info) {
		Component display = info.getTabListDisplayName();
		return display != null
			? display
			: PlayerTeam.formatNameForTeam(info.getTeam(), Component.literal(info.getProfile().name()));
	}

	/** The objective vanilla shows in the sidebar for this player: their team colour's own sidebar when it has one, else the main one. */
	public static Objective sidebarObjective(Scoreboard scoreboard, String playerName) {
		PlayerTeam team = scoreboard.getPlayersTeam(playerName);
		DisplaySlot colored = team == null ? null : team.getColor().map(TeamColor::displaySlot).orElse(null);
		Objective teamObjective = colored == null ? null : scoreboard.getDisplayObjective(colored);
		return teamObjective != null ? teamObjective : scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
	}

	/**
	 * The lines of a sidebar objective the way vanilla lists them: hidden entries left out,
	 * highest score first, each with its team prefix and suffix. Callers clean the text
	 * their own way.
	 */
	public static List<Component> sidebarLines(Scoreboard scoreboard, Objective objective) {
		List<PlayerScoreEntry> entries = new ArrayList<>(scoreboard.listPlayerScores(objective));
		entries.removeIf(PlayerScoreEntry::isHidden);
		entries.sort(Comparator.comparingInt(PlayerScoreEntry::value).reversed());
		List<Component> lines = new ArrayList<>(entries.size());
		for (PlayerScoreEntry entry : entries) {
			lines.add(PlayerTeam.formatNameForTeam(scoreboard.getPlayersTeam(entry.owner()), entry.ownerName()));
		}
		return lines;
	}
}
