package dev.stray.client.visual.combat;

import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * Arrow hit sounds: the "ding" the server plays when your arrow hits a mob or player is swapped,
 * on your speakers only, for one of Stray's own (a bubble pop, a soft click, a chime, a muted thud). Nothing is sent or
 * blocked: it only changes which sound file your game plays.
 */
public final class HitSounds {
	public static final String[] LABELS = {"Bubble pop", "Soft click", "Chime", "Muted thud"};
	private static final String[] IDS = {"hits.pop", "hits.click", "hits.chime", "hits.thud"};
	/** Set while our own sound is being played, so it isn't swapped again. */
	private static boolean playing;

	private HitSounds() {
	}

	/** True when the sound was an arrow hit and ours was played instead. */
	public static boolean replace(SoundInstance sound) {
		StrayConfig config = StrayConfig.get();
		if (playing || config == null || !config.arrowHitSound || sound == null) {
			return false;
		}
		Identifier id = sound.getIdentifier();
		// Only the "ding" the server sends you when your arrow hits something alive (like
		// NoammAddons): the plain arrow hit sound also plays when an arrow lands in a block.
		if (!SoundEvents.ARROW_HIT_PLAYER.location().equals(id)) {
			return false;
		}
		playChosen();
		return true;
	}

	/** The chosen sound: your file when one is picked (and still there), else Stray's own. */
	public static void playChosen() {
		StrayConfig config = StrayConfig.get();
		float volume = config.arrowHitVolume / 100f;
		if (config.arrowHitSoundFile != null && !config.arrowHitSoundFile.isEmpty()
			&& HitSoundFiles.play(config.arrowHitSoundFile, volume)) {
			return;
		}
		play(Math.floorMod(config.arrowHitSoundType, IDS.length), volume);
	}

	/** Plays a hit sound now (also the settings' preview). */
	public static void play(int type, float volume) {
		SoundEvent event = SoundEvent.createVariableRangeEvent(dev.stray.Stray.id(IDS[Math.floorMod(type, IDS.length)]));
		// A touch of pitch variety so fast hits don't sound like one looped sample.
		float pitch = 0.95f + RandomSource.create().nextFloat() * 0.1f;
		playing = true;
		try {
			Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(event.location(), SoundSource.PLAYERS,
				Math.max(0f, Math.min(1f, volume)), pitch, RandomSource.create(), false, 0, SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true));
		} finally {
			playing = false;
		}
	}
}
