package dev.stray.client.chat;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sphinx solver (Mythological Ritual), ported from SBO's SphinxSolver (SkyblockOverhaul/SBO-Kotlin,
 * Apache-2.0; licence in licenses/sbo): when the Sphinx asks one of its questions, the three
 * answer lines are shown again with the right one in green and the others in red, and clicking
 * any of them answers correctly ({@code /sphinxanswer <n>}). Auto answer (full edition) sends it
 * by itself a moment after the answers appear.
 */
public final class SphinxSolver {
	/** The Sphinx's questions and their answers (SBO's list). */
	private static final Map<String, String> QUESTIONS = Map.ofEntries(
		Map.entry("Which of these is NOT a pet?", "Slime"),
		Map.entry("What type of mob is exclusive to the Fishing Festival?", "Shark"),
		Map.entry("Where is Trevor the Trapper found?", "Mushroom Desert"),
		Map.entry("Who helps you apply Rod Parts?", "Roddy"),
		Map.entry("Which type of Gemstone has the lowest Breaking Power?", "Ruby"),
		Map.entry("Which item rarity comes after Mythic?", "Divine"),
		Map.entry("How do you obtain the Dark Purple Dye?", "Dark Auction"),
		Map.entry("Who runs the Chocolate Factory?", "Hoppity"),
		Map.entry("How many floors are there in The Catacombs?", "7"),
		Map.entry("What is the first type of slayer Maddox offers?", "Zombie"),
		Map.entry("What item do you use to kill Pests?", "Vacuum"),
		Map.entry("Who owns the Gold Essence Shop?", "Marigold"),
		Map.entry("Which of these is NOT a type of Gemstone?", "Prismite"),
		Map.entry("What does Junker Joel collect?", "Junk"),
		Map.entry("Where is the Titanoboa found?", "Backwater Bayou")
	);
	private static final Set<String> CORRECT = Set.copyOf(QUESTIONS.values());
	private static final Pattern ANSWER = Pattern.compile("^ {3}([ABC])\\) (.+)$");
	/** How long after the question its answers can come. */
	private static final long SESSION_MS = 15_000L;

	private static long sessionAt;
	private static final Component[] LINES = new Component[3];
	private static final String[] ANSWERS = new String[3];
	private static int correct = -1;
	/** The answer to the question that was asked (null: not one we know). */
	private static String expected;
	/** Ticks until Auto answer sends; -1 when nothing is waiting. */
	private static int sendIn = -1;
	private static int sendIndex = -1;
	/** When the last answer line was held back, to give up on a set that never completes. */
	private static long heldAt;

	private SphinxSolver() {
	}

	/** False hides the line (the answer lines come back styled once all three are in). */
	public static boolean allowChat(Component message, boolean overlay) {
		if (overlay || message == null || !StrayConfig.get().diana || !StrayConfig.get().sphinxSolver) {
			return true;
		}
		String plain = Text.strip(message.getString());
		String trimmed = plain.trim();
		for (Map.Entry<String, String> question : QUESTIONS.entrySet()) {
			if (question.getKey().equalsIgnoreCase(trimmed)) {
				startSession(question.getValue());
				return true;
			}
		}
		Matcher answer = ANSWER.matcher(plain);
		if (!answer.matches() || System.currentTimeMillis() - sessionAt > SESSION_MS) {
			return true;
		}
		int index = answer.group(1).charAt(0) - 'A';
		String text = answer.group(2).trim();
		LINES[index] = message;
		heldAt = System.currentTimeMillis();
		ANSWERS[index] = text;
		if (LINES[0] != null && LINES[1] != null && LINES[2] != null) {
			correct = pick();
			finish();
		}
		return false;
	}

	/**
	 * The right option: the one that is this question's answer. The wrong options are often other
	 * questions' answers, so (unlike SBO) any known answer is only trusted when it's the only one.
	 */
	private static int pick() {
		if (expected != null) {
			for (int i = 0; i < 3; i++) {
				if (expected.equalsIgnoreCase(ANSWERS[i])) {
					return i;
				}
			}
		}
		int found = -1;
		for (int i = 0; i < 3; i++) {
			if (ANSWERS[i] != null && CORRECT.stream().anyMatch(ANSWERS[i]::equalsIgnoreCase)) {
				if (found >= 0) {
					return -1;
				}
				found = i;
			}
		}
		return found;
	}

	private static void startSession(String answer) {
		expected = answer;
		sessionAt = System.currentTimeMillis();
		correct = -1;
		for (int i = 0; i < 3; i++) {
			LINES[i] = null;
			ANSWERS[i] = null;
		}
	}

	/** All three answers are in: show them styled (or as they came when none is known). */
	private static void finish() {
		sessionAt = 0L;
		heldAt = 0L;
		for (int i = 0; i < 3; i++) {
			if (correct < 0) {
				add(LINES[i]);
				continue;
			}
			boolean right = i == correct;
			Component line = Component.literal("§7   " + (char) ('A' + i) + ") " + (right ? "§a§n" : "§c") + ANSWERS[i])
				.withStyle(Style.EMPTY
					.withClickEvent(new ClickEvent.RunCommand("/sphinxanswer " + correct))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal("§aClick to answer: §f" + ANSWERS[correct]))));
			add(line);
		}
		for (int i = 0; i < 3; i++) {
			LINES[i] = null;
		}
		if (correct >= 0 && !dev.stray.Edition.LEGIT && StrayConfig.get().sphinxAutoAnswer) {
			// Answer delay: 0 sends at the next tick, otherwise that long (+0-2 ticks of jitter).
			sendIndex = correct;
			int delay = Math.max(0, Math.min(1000, StrayConfig.get().sphinxDelayMs));
			sendIn = delay == 0 ? 1 : delay / 50 + ThreadLocalRandom.current().nextInt(3);
		}
	}

	public static void tick(Minecraft client) {
		if (heldAt > 0L && System.currentTimeMillis() - heldAt > 2000L && (LINES[0] != null || LINES[1] != null || LINES[2] != null)) {
			// Not all three came: show the held ones as they were.
			heldAt = 0L;
			sessionAt = 0L;
			for (int i = 0; i < 3; i++) {
				add(LINES[i]);
				LINES[i] = null;
			}
		}
		if (sendIn < 0) {
			return;
		}
		if (--sendIn <= 0) {
			sendIn = -1;
			if (client.player != null && sendIndex >= 0) {
				client.player.connection.sendCommand("sphinxanswer " + sendIndex);
			}
			sendIndex = -1;
		}
	}

	private static void add(Component line) {
		Minecraft client = Minecraft.getInstance();
		if (line != null && client.gui != null) {
			client.gui.hud.getChat().addClientSystemMessage(line);
		}
	}
}
