package dev.stray.client.media;

import com.sun.jna.Native;
import com.sun.jna.win32.StdCallLibrary;
import dev.stray.Stray;

public final class MediaKeys {
	private static final int KEYEVENTF_KEYUP = 0x0002;
	private static final byte VK_NEXT = (byte) 0xB0;
	private static final byte VK_PREV = (byte) 0xB1;
	private static final byte VK_PLAY = (byte) 0xB3;
	private static User32Keys keys;

	private MediaKeys() {
	}

	public static boolean windows() {
		return System.getProperty("os.name", "").toLowerCase().contains("win");
	}

	/** Presses the media key for an action ("next", "prev", else play / pause), on Linux through playerctl. */
	static boolean press(String action) {
		return windows() ? tap(switch (action) {
			case "next" -> VK_NEXT;
			case "prev" -> VK_PREV;
			default -> VK_PLAY;
		}) : playerctl(action);
	}

	private static boolean tap(byte vk) {
		User32Keys api = api();
		if (api == null) {
			return false;
		}
		try {
			api.keybd_event(vk, (byte) 0, 0, 0);
			api.keybd_event(vk, (byte) 0, KEYEVENTF_KEYUP, 0);
			return true;
		} catch (Throwable throwable) {
			Stray.LOGGER.debug("Media key tap failed", throwable);
			return false;
		}
	}

	private static User32Keys api() {
		if (keys == null) {
			try {
				keys = Native.load("user32", User32Keys.class);
			} catch (Throwable throwable) {
				Stray.LOGGER.debug("Could not load user32 for media keys", throwable);
			}
		}
		return keys;
	}

	static boolean playerctl(String action) {
		return MediaProcesses.run(400, "playerctl", switch (action) {
			case "next" -> "next";
			case "prev" -> "previous";
			default -> "play-pause";
		}) != null;
	}

	public interface User32Keys extends StdCallLibrary {
		void keybd_event(byte bVk, byte bScan, int dwFlags, int dwExtraInfo);
	}
}
