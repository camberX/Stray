package dev.stray.client.visual.combat;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

/**
 * Your own arrow hit sounds: .wav and .mp3 files in config/stray/hitsounds. Each file is decoded
 * once to plain 16-bit sound (MP3s with JavaMP3) and kept in memory, so a hit plays at once. They
 * are played through Java's own sound output, at the hit sound volume times the game's master and
 * player volume.
 */
public final class HitSoundFiles {
	public static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("stray").resolve("hitsounds");
	/** At most this much sound per file (about 10 s of stereo 48 kHz), so a long song can't fill memory. */
	private static final int MAX_BYTES = 2_000_000;
	/** Clips opened once per sound and reused in turn, so fast hits can overlap. */
	private static final int CLIPS_PER_SOUND = 4;

	private record Pcm(AudioFormat format, byte[] data) {
	}

	private static volatile List<String> files = List.of();
	private static final Map<String, Pcm> CACHE = new ConcurrentHashMap<>();
	/** The open clips per sound, and which one plays next. Only used on the audio thread. */
	private static final Map<String, Clip[]> CLIPS = new java.util.HashMap<>();
	private static final Map<String, Integer> NEXT = new java.util.HashMap<>();
	private static final ExecutorService AUDIO = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "stray-hitsounds");
		t.setDaemon(true);
		return t;
	});
	private static boolean listed;

	private HitSoundFiles() {
	}

	/** The sound files in the folder, by name (made and read the first time it's asked for). */
	public static List<String> files() {
		if (!listed) {
			refresh();
		}
		return files;
	}

	/** Reads the folder again and forgets the decoded sounds. */
	public static void refresh() {
		listed = true;
		CACHE.clear();
		AUDIO.execute(HitSoundFiles::closeAll);
		try {
			Files.createDirectories(DIR);
			try (Stream<Path> list = Files.list(DIR)) {
				files = list.filter(Files::isRegularFile)
					.map(p -> p.getFileName().toString())
					.filter(n -> {
						String l = n.toLowerCase(Locale.ROOT);
						return l.endsWith(".wav") || l.endsWith(".mp3");
					})
					.sorted(String.CASE_INSENSITIVE_ORDER)
					.toList();
			}
		} catch (IOException e) {
			files = List.of();
		}
	}

	public static void openFolder() {
		try {
			Files.createDirectories(DIR);
		} catch (IOException ignored) {
		}
		//? if >=26.3 {
		com.mojang.blaze3d.Blaze3D.openPath(DIR);
		//?} else {
		/*net.minecraft.util.Util.getPlatform().openPath(DIR);*///?}
	}

	/** Plays a file from the folder at {@code volume} (0..1). False when there is no such file. */
	public static boolean play(String name, float volume) {
		if (name == null || name.isEmpty() || !files().contains(name)) {
			return false;
		}
		Minecraft client = Minecraft.getInstance();
		float gain = Math.max(0f, Math.min(1f, volume));
		if (client.options != null) {
			gain *= client.options.getSoundSourceVolume(SoundSource.MASTER) * client.options.getSoundSourceVolume(SoundSource.PLAYERS);
		}
		if (gain <= 0.001f) {
			return true;
		}
		float finalGain = gain;
		AUDIO.execute(() -> start(name, finalGain));
		return true;
	}

	/**
	 * Plays on the next of the sound's clips (rewound if it was still going). The clips stay open
	 * and are reused, instead of opening a new one per hit and waiting for it to report that it
	 * stopped: on some systems that report never comes, and the sounds would stop after a few hits.
	 */
	private static void start(String name, float gain) {
		Clip[] clips = CLIPS.computeIfAbsent(name, HitSoundFiles::open);
		if (clips == null || clips.length == 0) {
			CLIPS.remove(name);
			return;
		}
		int i = NEXT.merge(name, 1, Integer::sum) % clips.length;
		Clip clip = clips[i];
		try {
			clip.stop();
			clip.setFramePosition(0);
			if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
				FloatControl control = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
				float db = (float) (20.0 * Math.log10(Math.max(gain, 1.0e-4)));
				control.setValue(Math.max(control.getMinimum(), Math.min(control.getMaximum(), db)));
			}
			clip.start();
		} catch (Exception e) {
			// A clip that broke (sound device changed): open them again next time.
			close(CLIPS.remove(name));
		}
	}

	private static Clip[] open(String name) {
		Pcm pcm = CACHE.computeIfAbsent(name, HitSoundFiles::decode);
		if (pcm == null || pcm.data.length == 0) {
			return null;
		}
		List<Clip> opened = new ArrayList<>();
		for (int i = 0; i < CLIPS_PER_SOUND; i++) {
			try {
				Clip clip = AudioSystem.getClip();
				clip.open(pcm.format, pcm.data, 0, pcm.data.length);
				opened.add(clip);
			} catch (Exception e) {
				break;
			}
		}
		return opened.isEmpty() ? null : opened.toArray(new Clip[0]);
	}

	private static void closeAll() {
		for (Clip[] clips : CLIPS.values()) {
			close(clips);
		}
		CLIPS.clear();
		NEXT.clear();
	}

	private static void close(Clip[] clips) {
		if (clips == null) {
			return;
		}
		for (Clip clip : clips) {
			try {
				clip.close();
			} catch (Exception ignored) {
			}
		}
	}

	/** The file as 16-bit signed little-endian sound, or null when it can't be read. */
	private static Pcm decode(String name) {
		Path path = DIR.resolve(name);
		try (InputStream raw = new BufferedInputStream(Files.newInputStream(path))) {
			if (name.toLowerCase(Locale.ROOT).endsWith(".mp3")) {
				fr.delthas.javamp3.Sound sound = new fr.delthas.javamp3.Sound(raw);
				return new Pcm(sound.getAudioFormat(), readCapped(sound));
			}
			AudioInputStream in = AudioSystem.getAudioInputStream(raw);
			AudioFormat source = in.getFormat();
			AudioFormat target = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, source.getSampleRate(), 16,
				source.getChannels(), source.getChannels() * 2, source.getSampleRate(), false);
			AudioInputStream pcm = AudioSystem.getAudioInputStream(target, in);
			return new Pcm(target, readCapped(pcm));
		} catch (Exception e) {
			return null;
		}
	}

	private static byte[] readCapped(InputStream in) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buffer = new byte[8192];
		int n;
		while ((n = in.read(buffer)) > 0 && out.size() < MAX_BYTES) {
			out.write(buffer, 0, Math.min(n, MAX_BYTES - out.size()));
		}
		// Whole sample frames only.
		byte[] data = out.toByteArray();
		int frame = 4;
		return data.length % frame == 0 ? data : java.util.Arrays.copyOf(data, data.length - data.length % frame);
	}

	/** Every sound the dropdown offers: Stray's own, then your files. */
	public static List<String> labels() {
		List<String> out = new ArrayList<>(List.of(HitSounds.LABELS));
		out.addAll(files());
		return out;
	}
}
