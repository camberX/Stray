package dev.stray.client.dungeon;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.util.Chat;
import net.minecraft.client.Minecraft;

/**
 * Saves the archer's ultimate for after Storm's first lightning on F7/M7. Presses of the drop key
 * are thrown away before the game acts on them, so nothing is sent. With Ctrl held the key is the
 * normal ability, which keeps working.
 */
public final class UltimateBlock {
	private static final long TELL_MS = 2000L;

	/** Storm's first lightning is over us, or the fight is past him. */
	private static boolean released;
	private static long toldAt;

	private UltimateBlock() {
	}

	public static void onChat(String plain) {
		if (plain.equals("[BOSS] Storm: THUNDER LET ME BE YOUR CATALYST!") || plain.equals("[BOSS] Storm: ENERGY HEED MY CALL!")
			|| plain.equals("[BOSS] Storm: I should have known that I stood no chance.")
			|| plain.startsWith("[BOSS] Goldor:") || plain.startsWith("[BOSS] Necron:") || plain.startsWith("[BOSS] Wither King:")) {
			released = true;
		}
	}

	/** Every run is a new world. */
	public static void reset() {
		released = false;
	}

	static boolean blocking() {
		if (released || !StrayConfig.get().archerUltBlock || !SkyblockLocation.inDungeon || !SkyblockLocation.inBoss || SkyblockLocation.dungeonFloor != 7) {
			return false;
		}
		DungeonParty.Member self = DungeonParty.self();
		return self != null && self.clazz == DungeonParty.DungeonClass.ARCHER;
	}

	/** Before the game reads its keys this tick. */
	public static void beforeKeybinds(Minecraft client) {
		if (client.player == null || client.hasControlDown() || !blocking()) {
			return;
		}
		boolean pressed = false;
		while (client.options.keyDrop.consumeClick()) {
			pressed = true;
		}
		long now = System.currentTimeMillis();
		if (pressed && now - toldAt > TELL_MS) {
			toldAt = now;
			Chat.tell(Chat.line("Ultimate", "Blocked until Storm's first lightning"));
		}
	}
}
