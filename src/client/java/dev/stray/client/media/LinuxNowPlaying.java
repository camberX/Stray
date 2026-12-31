package dev.stray.client.media;

import java.util.ArrayList;
import java.util.List;

final class LinuxNowPlaying {
	private static final String FORMAT = "{{status}}|{{playerName}}|{{xesam:title}}|{{xesam:artist}}|{{mpris:length}}|{{position}}|{{mpris:artUrl}}";

	NowPlaying snapshot() {
		if (MediaKeys.windows()) {
			return NowPlaying.none();
		}
		String listed = MediaProcesses.run(250, "playerctl", "-l");
		if (listed == null || listed.isBlank()) {
			return NowPlaying.none();
		}
		String player = pick(listed);
		String meta = playerctl(280, player, "metadata", "--format", FORMAT);
		if (meta == null || meta.isBlank()) {
			return NowPlaying.none();
		}
		String[] parts = meta.strip().split("\\|", -1);
		if (parts.length < 5) {
			return NowPlaying.none();
		}
		String title = value(parts[2]);
		if (title.isBlank()) {
			return NowPlaying.none();
		}
		long positionMs = parts.length > 5 ? microsToMs(parts[5]) : 0L;
		if (positionMs == 0L) {
			positionMs = Math.round(parseDouble(playerctl(200, player, "position")) * 1000.0);
		}
		return NowPlaying.sampled(
			title,
			value(parts[3]),
			"",
			parts[1].trim(),
			"playerctl",
			parts.length > 6 ? value(parts[6]) : "",
			parts[0].trim().equalsIgnoreCase("Playing"),
			positionMs,
			microsToMs(parts[4])
		);
	}

	private static String value(String raw) {
		String value = raw.trim();
		return "(null)".equals(value) ? "" : value;
	}

	/** Runs playerctl for one player, or for the default one when it is null. */
	private static String playerctl(int timeoutMs, String player, String... args) {
		List<String> command = new ArrayList<>(player == null ? List.of("playerctl") : List.of("playerctl", "-p", player));
		command.addAll(List.of(args));
		return MediaProcesses.run(timeoutMs, command.toArray(new String[0]));
	}

	private static String pick(String listed) {
		String best = null;
		int bestScore = -1;
		for (String raw : listed.split("\\R")) {
			String name = raw.trim();
			if (name.isEmpty()) {
				continue;
			}
			int score = score(name);
			if (score > bestScore) {
				bestScore = score;
				best = name;
			}
		}
		return best;
	}

	private static int score(String name) {
		String lower = name.toLowerCase();
		if (lower.contains("spotify")) {
			return 100;
		}
		if (lower.contains("youtube") || lower.contains("cider") || lower.contains("ytmd")) {
			return 90;
		}
		if (lower.contains("chromium") || lower.contains("chrome") || lower.contains("firefox") || lower.contains("msedge")) {
			return 40;
		}
		return 1;
	}

	private static long microsToMs(String raw) {
		long value = parseLong(raw);
		return value >= 10_000_000L ? value / 1000L : value;
	}

	private static long parseLong(String raw) {
		String digits = raw.trim();
		int cut = 0;
		while (cut < digits.length() && Character.isDigit(digits.charAt(cut))) {
			cut++;
		}
		try {
			return Long.parseLong(digits.substring(0, cut));
		} catch (Exception exception) {
			return 0L;
		}
	}

	private static double parseDouble(String raw) {
		if (raw == null) {
			return 0d;
		}
		try {
			return Double.parseDouble(raw.trim().split("\\s+")[0]);
		} catch (Exception exception) {
			return 0d;
		}
	}
}
