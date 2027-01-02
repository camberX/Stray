package dev.stray.client.media;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Chat;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.Locale;
import java.util.function.Consumer;

public final class MediaChat {
	private MediaChat() {
	}

	public static boolean handleTyped(String raw) {
		String message = raw == null ? "" : raw.trim();
		return switch (message.toLowerCase(Locale.ROOT)) {
			case ".np", ".nowplaying", ".song", ".vm np" -> {
				nowPlaying();
				yield true;
			}
			case ".play", ".pause", ".pp", ".vm play", ".vm pause" -> {
				toggle();
				yield true;
			}
			case ".skip", ".next", ".vm skip", ".vm next" -> {
				skip(true);
				yield true;
			}
			case ".prev", ".previous", ".back", ".vm prev" -> {
				skip(false);
				yield true;
			}
			default -> false;
		};
	}

	public static boolean songChanged(NowPlaying track) {
		if (!StrayConfig.get().musicHudEnabled || !StrayConfig.get().musicChatAnnounce) {
			return false;
		}
		if (!track.present()) {
			return false;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.gui == null) {
			return false;
		}
		Chat.tell(nowPlayingLine(track));
		return true;
	}

	public static int nowPlaying() {
		NowPlaying track = MediaSession.current();
		if (!track.present()) {
			Chat.tell(Chat.line(text("Nothing playing. Start Spotify or YouTube Music, then open chat and click the HUD.", Theme.MUTED)));
			return 1;
		}
		Chat.tell(nowPlayingLine(track));
		Chat.tell(controls(track));
		return 1;
	}

	public static int toggle() {
		NowPlaying before = MediaSession.current();
		MediaSession.playPause(ok -> {
			if (!ok) {
				Chat.tell(text("Could not reach the media player.", Theme.DANGER));
				return;
			}
			boolean playing = before.present() && !before.playing();
			MutableComponent line = Chat.tag("Music")
				.append(playing ? text("Playing", Theme.ACCENT) : text("Paused", Theme.MUTED));
			if (before.present()) {
				line.append(text("  " + before.title(), Theme.TEXT));
			}
			Chat.tell(line);
		});
		return 1;
	}

	public static int skip(boolean next) {
		Consumer<Boolean> done = ok -> Chat.tell(ok
			? Chat.tag("Music").append(text(next ? "Next track" : "Previous track", Theme.ACCENT))
			: text("Could not skip.", Theme.DANGER));
		if (next) {
			MediaSession.next(done);
		} else {
			MediaSession.previous(done);
		}
		return 1;
	}

	public static Component controls(NowPlaying track) {
		boolean playing = track.playing();
		return Component.empty()
			.append(button("  «  ", "/st music prev", "Previous"))
			.append(Component.literal(" "))
			.append(button(playing ? "  Pause  " : "  Play  ", "/st music play", playing ? "Pause" : "Play"))
			.append(Component.literal(" "))
			.append(button("  »  ", "/st music next", "Next"))
			.append(text("   HUD clicks work in chat", Theme.MUTED));
	}

	private static MutableComponent nowPlayingLine(NowPlaying track) {
		MutableComponent line = Chat.tag("Music")
			.append(text("Now playing", Theme.ACCENT))
			.append(text(" " + track.title(), Theme.TEXT));
		String hover = track.title();
		if (!track.artistLine().isBlank()) {
			line.append(text(" · " + track.artistLine(), Theme.MUTED));
			hover += "\n" + track.artistLine();
		}
		if (!track.album().isBlank()) {
			hover += "\n" + track.album();
		}
		hover += "\n" + track.clockLine() + "  " + track.sourceLabel();
		return line.withStyle(Style.EMPTY.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
	}

	private static MutableComponent text(String value, int color) {
		return Component.literal(value).withStyle(style(color));
	}

	private static MutableComponent button(String label, String command, String hover) {
		return Component.literal(label).withStyle(
			style(Theme.ACCENT)
				.withClickEvent(new ClickEvent.RunCommand(command))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover)))
		);
	}

	private static Style style(int color) {
		return Style.EMPTY.withColor(color & 0xFFFFFF);
	}
}
