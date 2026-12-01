package dev.stray.client.farming;

import dev.stray.client.config.StrayConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pest spawn alert: when the garden says pests appeared, a title on screen (how many, and the
 * plot when the message names it) and a sound you pick, at your volume and pitch, played once
 * or a few times in a row.
 */
public final class PestAlert {
	/** {@code GROSS! A Pest has appeared in Plot - 3!}, {@code YUCK! 4 Pests have spawned in Plot - 12!}. */
	private static final Pattern SPAWN = Pattern.compile(
		"(?i)^\\w+!\\s+(?:a\\s+)?(?:[\\uE018\\uE07F]\\s*)?(?:(\\d+)\\s+)?(?:[\\uE018\\uE07F]\\s*)?pests?\\s+(?:has appeared|have spawned|has spawned)\\b");
	private static final Pattern PLOT = Pattern.compile("(?i)plot\\s*-?\\s*([\\w ]+?)[!.]?$");

	/** The sounds to pick from: label and sound id. */
	public static final String[] SOUND_LABELS = {"Pling", "Level up", "Experience", "Chime", "Bell", "Amethyst", "Anvil", "Bass",
		"Totem", "Cat", "Villager no", "Wither spawn", "Dragon growl", "Explosion"};
	private static final String[] SOUND_IDS = {"block.note_block.pling", "entity.player.levelup", "entity.experience_orb.pickup",
		"block.note_block.chime", "block.bell.use", "block.amethyst_block.chime", "block.anvil.land", "block.note_block.bass",
		"item.totem.use", "entity.cat.ambient", "entity.villager.no", "entity.wither.spawn", "entity.ender_dragon.growl", "entity.generic.explode"};

	/** Repeats still to play, and ticks until the next one. */
	private static int repeatsLeft;
	private static int repeatWait;

	private PestAlert() {
	}

	public static void onMessage(Component message, boolean overlay) {
		StrayConfig config = StrayConfig.get();
		if (!config.pestAlert || overlay || message == null) {
			return;
		}
		String plain = ChatFormatting.stripFormatting(message.getString());
		if (plain == null) {
			return;
		}
		plain = plain.replace('\n', ' ').trim();
		Matcher spawn = SPAWN.matcher(plain);
		if (!spawn.find()) {
			return;
		}
		int count = spawn.group(1) == null ? 1 : Integer.parseInt(spawn.group(1));
		Matcher plot = PLOT.matcher(plain);
		String where = plot.find() ? plot.group(1).trim() : "";
		if (config.pestAlertTitle) {
			Minecraft client = Minecraft.getInstance();
			if (client.gui != null) {
				client.gui.hud.setTimes(5, 40, 10);
				client.gui.hud.setSubtitle(Component.literal(where.isEmpty() ? "" : "§7in Plot §f" + where));
				client.gui.hud.setTitle(Component.literal("§c" + (count == 1 ? "Pest" : count + " Pests") + " spawned!"));
			}
		}
		if (config.pestAlertSound) {
			repeatsLeft = Math.max(1, Math.min(5, config.pestAlertRepeat));
			repeatWait = 0;
		}
	}

	/** Plays the queued repeats, a few ticks apart. */
	public static void tick() {
		if (repeatsLeft <= 0) {
			return;
		}
		if (repeatWait > 0) {
			repeatWait--;
			return;
		}
		play();
		repeatsLeft--;
		repeatWait = 5;
	}

	/** The chosen sound at the chosen volume and pitch (also the menu's Test button). */
	public static void play() {
		StrayConfig config = StrayConfig.get();
		String id = SOUND_IDS[Math.floorMod(config.pestAlertSoundIndex, SOUND_IDS.length)];
		SoundEvent sound = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(id));
		float volume = StrayConfig.clamp(config.pestAlertVolume, 0f, 1f);
		float pitch = StrayConfig.clamp(config.pestAlertPitch, 0.5f, 2f);
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
	}
}
