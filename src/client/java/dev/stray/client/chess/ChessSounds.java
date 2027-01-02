package dev.stray.client.chess;

import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Wooden clicks for moves, from the game's own sounds. */
final class ChessSounds {
	private ChessSounds() {
	}

	static void move(String san) {
		if (san.endsWith("#") || san.endsWith("+")) {
			play(SoundEvents.NOTE_BLOCK_BIT.value(), 1.2f, 0.35f);
		}
		boolean takes = san.indexOf('x') >= 0;
		play(takes ? SoundEvents.WOOD_BREAK : SoundEvents.WOOD_PLACE, takes ? 1.25f : 1.45f, takes ? 0.55f : 0.5f);
	}

	static void start() {
		play(SoundEvents.NOTE_BLOCK_CHIME.value(), 1f, 0.5f);
	}

	static void end(boolean won) {
		play(won ? SoundEvents.PLAYER_LEVELUP : SoundEvents.NOTE_BLOCK_BASS.value(), won ? 1.2f : 0.7f, 0.5f);
	}

	static void low() {
		play(SoundEvents.NOTE_BLOCK_HAT.value(), 1f, 0.6f);
	}

	static void notice() {
		play(SoundEvents.NOTE_BLOCK_PLING.value(), 1.4f, 0.5f);
	}

	private static void play(SoundEvent sound, float pitch, float volume) {
		if (StrayConfig.get().chessSounds) {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
		}
	}
}
