package dev.stray.client.media;

import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public final class MediaSession {
	private static final WindowTitleNowPlaying TITLES = new WindowTitleNowPlaying();
	private static final CompanionNowPlaying COMPANION = new CompanionNowPlaying();
	private static final LinuxNowPlaying LINUX = new LinuxNowPlaying();

	private static final String NOTHING = "Play a track in Spotify or YouTube Music";

	private static volatile NowPlaying current = NowPlaying.none();
	private static volatile String route = "";
	private static volatile String hint = NOTHING;
	private static volatile String lastAnnounced = "";
	private static volatile String pendingAnnounce = "";

	private MediaSession() {
	}

	public static void init() {
		Thread thread = new Thread(MediaSession::loop, "stray-media");
		thread.setDaemon(true);
		thread.start();
	}

	public static NowPlaying current() {
		NowPlaying spotify = SpotifySmtc.current();
		return spotify.present() ? spotify : current;
	}

	public static String hint() {
		return SpotifySmtc.current().present() ? "SPOTIFY" : hint;
	}

	/**
	 * Media buttons run on their own thread: they can wait on a companion app's HTTP server or on
	 * playerctl, which would freeze the game for up to ~1.6 s on the render thread. {@code done}
	 * (may be null) gets whether it worked, back on the client thread.
	 */
	private static final ExecutorService CONTROL = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "stray-media-control");
		thread.setDaemon(true);
		return thread;
	});

	public static void playPause(Consumer<Boolean> done) {
		controlAsync("toggle", done);
	}

	public static void next(Consumer<Boolean> done) {
		controlAsync("next", done);
	}

	public static void previous(Consumer<Boolean> done) {
		controlAsync("prev", done);
	}

	private static void controlAsync(String action, Consumer<Boolean> done) {
		CONTROL.execute(() -> {
			boolean ok = control(action);
			if (done != null) {
				Minecraft.getInstance().execute(() -> done.accept(ok));
			}
		});
	}

	private static boolean control(String action) {
		boolean done = switch (route) {
			case "ytm", "ytmd", "cider" -> COMPANION.control(action);
			case "playerctl" -> MediaKeys.playerctl(action);
			default -> false;
		};
		return done || MediaKeys.press(action);
	}

	private static void loop() {
		while (true) {
			try {
				NowPlaying next = pick();
				announceIfChanged(next);
				current = next;
				Thread.sleep(next.present() ? 400 : 700);
			} catch (InterruptedException interrupted) {
				Thread.currentThread().interrupt();
				return;
			} catch (Exception exception) {
				current = NowPlaying.none();
				lastAnnounced = "";
			}
		}
	}

	private static NowPlaying pick() {
		NowPlaying spotify = SpotifySmtc.current();
		if (spotify.present() && spotify.playing()) {
			return routed("spotify", "SPOTIFY", spotify);
		}
		NowPlaying companion = COMPANION.snapshot();
		if (companion.present()) {
			NowPlaying out = companion.cleaned().carryTime(current);
			return routed(companion.source(), out.sourceLabel(), out);
		}
		if (spotify.present()) {
			return routed("spotify", "SPOTIFY", spotify);
		}
		NowPlaying titled = TITLES.snapshot();
		if (titled.present()) {
			NowPlaying out = titled.cleaned();
			if (!out.youtubeMusic()) {
				out = TrackLookup.enrich(out);
			}
			out = out.carryTime(current);
			return routed("window", out.youtubeMusic() ? "YouTube Music API not connected" : out.sourceLabel(), out);
		}
		NowPlaying linux = LINUX.snapshot();
		if (linux.present()) {
			NowPlaying out = TrackLookup.enrich(linux.cleaned()).carryTime(current);
			return routed("playerctl", out.sourceLabel(), out);
		}
		if (COMPANION.reachable()) {
			return routed("ytm", COMPANION.statusHint(), NowPlaying.none());
		}
		return routed("", NOTHING, NowPlaying.none());
	}

	/** Notes where a track comes from, so its buttons go to the same player. */
	private static NowPlaying routed(String from, String label, NowPlaying track) {
		route = from;
		hint = label;
		return track;
	}

	private static void announceIfChanged(NowPlaying next) {
		if (!next.present()) {
			lastAnnounced = "";
			pendingAnnounce = "";
			return;
		}
		if (NowPlaying.titlesClose(lastAnnounced, next.title()) || NowPlaying.titlesClose(pendingAnnounce, next.title())) {
			return;
		}
		if (!StrayConfig.get().musicHudEnabled || !StrayConfig.get().musicChatAnnounce) {
			lastAnnounced = next.title();
			pendingAnnounce = "";
			return;
		}
		pendingAnnounce = next.title();
		Minecraft.getInstance().execute(() -> {
			if (MediaChat.songChanged(next)) {
				lastAnnounced = next.title();
			}
			pendingAnnounce = "";
		});
	}
}
