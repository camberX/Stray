package dev.stray.client.dungeon.autoleap;

import dev.stray.client.dungeon.DevMode;
import dev.stray.client.location.SkyblockLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Where the F7 boss fight is: the phase from the bosses' lines (and the M7 boss bar), the
 * phase-3 section from the task messages and gates, and which phase or section area the
 * player is standing in. Ported from quoi's Floor7 / Stage (jcnlk/quoi, used with
 * permission); the areas and messages are the same.
 */
public final class F7Phase {
	public enum Phase { UNKNOWN, P1, P2, P3, P4, P5 }

	/** Section done: {@code full} once its gate is down too (or the Core opens for section 4). */
	public interface StageListener {
		void complete(int stage, boolean full);
	}

	private static final Pattern TASK = Pattern.compile("^(.{1,16}) (?:activated|completed) a (?:terminal|lever|device)! \\((\\d)/(\\d)\\)$");
	private static final List<StageListener> LISTENERS = new ArrayList<>();

	private static Phase phase = Phase.UNKNOWN;
	/** 1-4 the P3 sections, 5 the Core; 0 unknown. */
	private static int stage;
	private static int current;
	private static int total;
	private static boolean gate;
	private static boolean objectivesFired;
	private static ClientLevel lastLevel;

	private F7Phase() {
	}

	public static void listen(StageListener listener) {
		LISTENERS.add(listener);
	}

	public static boolean inF7Boss() {
		return DevMode.on() || sawBoss || bossNow();
	}

	private static boolean bossNow() {
		return SkyblockLocation.inDungeon && SkyblockLocation.inBoss && SkyblockLocation.dungeonFloor == 7;
	}

	/**
	 * Seen the F7 boss in this world. Sticks until the world changes: the sidebar the location
	 * comes from can drop out for a moment (phase changes, Hypixel redrawing it), and a leap
	 * checked in that moment was skipped.
	 */
	private static boolean sawBoss;

	public static Phase phase() {
		return inF7Boss() ? phase : Phase.UNKNOWN;
	}

	public static int stage() {
		return inF7Boss() ? stage : 0;
	}

	public static boolean inPhase(Phase... phases) {
		Phase now = phase();
		for (Phase p : phases) {
			if (p == now) {
				return true;
			}
		}
		return false;
	}

	/** The phase area by height, like quoi. */
	public static Phase phaseAt(Player player) {
		if (!inF7Boss() || player == null) {
			return Phase.UNKNOWN;
		}
		double y = player.getY();
		return y > 210 ? Phase.P1 : y > 155 ? Phase.P2 : y > 100 ? Phase.P3 : y > 45 ? Phase.P4 : Phase.P5;
	}

	public static boolean inPhaseAt(Phase target) {
		return phaseAt(Minecraft.getInstance().player) == target;
	}

	/** The P3 sections and the Core area: min x, max x, min z, max z. The first that fits counts. */
	private static final int[][] STAGE_AREAS = {
		{89, 113, 30, 122},
		{19, 111, 121, 145},
		{-6, 19, 51, 143},
		{-2, 90, 27, 51},
		{41, 68, 59, 117}
	};

	/** The P3 section you stand in (1-4, 5 the Core area), 0 elsewhere. */
	public static int stageAt(Player player) {
		if (player == null || phaseAt(player) != Phase.P3) {
			return 0;
		}
		double x = player.getX();
		double z = player.getZ();
		for (int i = 0; i < STAGE_AREAS.length; i++) {
			int[] area = STAGE_AREAS[i];
			if (x >= area[0] && x <= area[1] && z >= area[2] && z <= area[3]) {
				return i + 1;
			}
		}
		return 0;
	}

	public static void tick(Minecraft client) {
		if (client.level != lastLevel) {
			lastLevel = client.level;
			sawBoss = false;
			enter(Phase.UNKNOWN, 0);
		}
		sawBoss |= bossNow();
		// Missed the phase's chat line (it came before the boss room was known, or you joined
		// late): take it from your height, like quoi. P3 needs its own line (the sections).
		if (inF7Boss()) {
			Phase at = phaseAt(client.player);
			if (phase == Phase.UNKNOWN && (at == Phase.P1 || at == Phase.P2 || at == Phase.P4)) {
				phase = at;
			}
			// Below the P4 floor is only reachable in M7 P5.
			if ((phase == Phase.UNKNOWN || phase == Phase.P4) && at == Phase.P5) {
				phase = Phase.P5;
			}
		}
	}

	private static void enter(Phase newPhase, int newStage) {
		phase = newPhase;
		stage = newStage;
		current = 0;
		total = 0;
		gate = false;
		objectivesFired = false;
	}

	public static void onChat(String plain) {
		// Any time in a dungeon, not only once the boss room is known: Maxor's first line comes
		// the moment you enter, often before the location (read every 5 ticks) has caught up.
		// These lines only exist in F7 and M7.
		if (plain == null || !(inF7Boss() || SkyblockLocation.inDungeon)) {
			return;
		}
		switch (plain) {
			case "[BOSS] Maxor: WELL! WELL! WELL! LOOK WHO'S HERE!" -> enter(Phase.P1, 0);
			case "[BOSS] Storm: Pathetic Maxor, just like expected." -> phase = Phase.P2;
			case "[BOSS] Goldor: Who dares trespass into my domain?" -> enter(Phase.P3, 1);
			case "[BOSS] Necron: Finally, I heard so much about you. The Eye likes you very much.",
				"[BOSS] Necron: You went further than any human before, congratulations." -> enter(Phase.P4, 0);
			case "[BOSS] Necron: All this, for nothing..." -> {
				if (SkyblockLocation.dungeonMaster) {
					phase = Phase.P5;
				}
			}
			case "The Core entrance is opening!" -> {
				int old = stage;
				enter(phase, 5);
				if (old >= 1 && old <= 4) {
					fire(old, true);
				}
			}
			default -> {
				if (plain.startsWith("[BOSS] Wither King:")) {
					phase = Phase.P5;
				} else if (phase == Phase.P3 && stage >= 1 && stage <= 4) {
					onTask(plain);
				}
			}
		}
	}

	/** Chat in the P3 sections: tasks done and gates destroyed. */
	private static void onTask(String plain) {
		Matcher m = TASK.matcher(plain);
		if (m.matches()) {
			current = Integer.parseInt(m.group(2));
			total = Integer.parseInt(m.group(3));
			if (total > 0 && current == total && !objectivesFired) {
				objectivesFired = true;
				fire(stage, false);
			}
		}
		if ("The gate has been destroyed!".equals(plain)) {
			gate = true;
		}
		if (total > 0 && current == total && gate && stage < 4) {
			enter(phase, stage + 1);
			fire(stage - 1, true);
		}
	}

	/** M7: the Wither King's boss bar starts phase 5. */
	public static void onBossBar(String name) {
		if (inF7Boss() && phase == Phase.P4 && name != null && name.toLowerCase(Locale.ROOT).contains("wither king")) {
			phase = Phase.P5;
		}
	}

	private static void fire(int finished, boolean full) {
		for (StageListener listener : LISTENERS) {
			listener.complete(finished, full);
		}
	}
}
