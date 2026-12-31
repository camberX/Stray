package dev.stray.client.media;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.LongByReference;
import com.sun.jna.ptr.PointerByReference;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Reads what Spotify is playing from the Windows media session (SMTC), straight from
 * Java through JNA (which Minecraft already ships): the WinRT
 * GlobalSystemMediaTransportControlsSessionManager, called through its COM vtables.
 * No PowerShell or other helper process.
 *
 * <p>Every half second it reports a {@link Sample} to {@link SpotifySmtc}, or null when Spotify has
 * no session. The cover comes from the online lookup in SpotifySmtc, not from the session.
 */
final class WindowsMediaSession {
	record Sample(boolean playing, String title, String artist, String album, long positionMs, long durationMs, String albumArtist) {
	}

	private static final String MANAGER_CLASS = "Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager";
	/** IGlobalSystemMediaTransportControlsSessionManagerStatics. */
	private static final String IID_MANAGER_STATICS = "{2050c4ee-11a0-57de-aed7-c97c70338245}";
	/** IAsyncInfo. */
	private static final String IID_ASYNC_INFO = "{00000036-0000-0000-C000-000000000046}";

	// Vtable slots; 0-5 are IUnknown + IInspectable on every WinRT interface.
	private static final int RELEASE = 2;
	private static final int QUERY_INTERFACE = 0;
	private static final int STATICS_REQUEST_ASYNC = 6;
	private static final int ASYNC_OP_GET_RESULTS = 8;
	private static final int ASYNC_INFO_STATUS = 7;
	private static final int MANAGER_GET_CURRENT_SESSION = 6;
	private static final int MANAGER_GET_SESSIONS = 7;
	private static final int VECTOR_GET_AT = 6;
	private static final int VECTOR_SIZE = 7;
	private static final int SESSION_APP_ID = 6;
	private static final int SESSION_MEDIA_PROPERTIES_ASYNC = 7;
	private static final int SESSION_TIMELINE = 8;
	private static final int SESSION_PLAYBACK_INFO = 9;
	private static final int PROPS_TITLE = 6;
	private static final int PROPS_ALBUM_ARTIST = 8;
	private static final int PROPS_ARTIST = 9;
	private static final int PROPS_ALBUM_TITLE = 10;
	private static final int TIMELINE_END = 7;
	private static final int TIMELINE_POSITION = 10;
	private static final int PLAYBACK_STATUS = 7;

	private static final int PLAYING = 4;

	private final NativeLibrary combase = NativeLibrary.getInstance("combase");
	private final Consumer<Sample> out;
	private final BooleanSupplier running;

	private WindowsMediaSession(Consumer<Sample> out, BooleanSupplier running) {
		this.out = out;
		this.running = running;
	}

	/** Runs until {@code running} turns false; throws if the media session can't be reached. */
	static void run(Consumer<Sample> out, BooleanSupplier running) throws Exception {
		new WindowsMediaSession(out, running).loop();
	}

	private void loop() throws Exception {
		// MTA; S_FALSE / RPC_E_CHANGED_MODE just mean this thread was set up already.
		int init = this.combase.getFunction("RoInitialize").invokeInt(new Object[] {1});
		try {
			this.loopInitialized();
		} finally {
			// Every successful RoInitialize (S_OK or S_FALSE) needs its matching RoUninitialize.
			if (init == 0 || init == 1) {
				this.combase.getFunction("RoUninitialize").invokeVoid(new Object[0]);
			}
		}
	}

	private void loopInitialized() throws Exception {
		Pointer manager = this.requestManager();
		int misses = 0;
		try {
			while (this.running.getAsBoolean()) {
				Pointer session = this.findSpotify(manager);
				if (session == null) {
					if (++misses >= 5) {
						this.out.accept(null);
						misses = 0;
					}
				} else {
					misses = 0;
					try {
						Sample sample = this.describe(session);
						if (sample != null) {
							this.out.accept(sample);
						}
					} catch (Exception skipped) {
						// One failed read (Spotify busy, track changing): skip this sample, keep going.
					} finally {
						release(session);
					}
				}
				Thread.sleep(500L);
			}
		} finally {
			release(manager);
		}
	}

	// ------------------------------------------------------------------ reading

	private Pointer requestManager() throws Exception {
		Pointer className = this.hstring(MANAGER_CLASS);
		PointerByReference statics = new PointerByReference();
		try {
			check(this.combase.getFunction("RoGetActivationFactory").invokeInt(new Object[] {className, guid(IID_MANAGER_STATICS), statics}), "RoGetActivationFactory");
		} finally {
			this.deleteHstring(className);
		}
		try {
			PointerByReference op = new PointerByReference();
			check(call(statics.getValue(), STATICS_REQUEST_ASYNC, op), "RequestAsync");
			return this.await(op.getValue());
		} finally {
			release(statics.getValue());
		}
	}

	/** Spotify's session: the playing one if there are several, else the current one if it is Spotify, else any. */
	private Pointer findSpotify(Pointer manager) throws Exception {
		List<Pointer> spotify = new ArrayList<>();
		Pointer sessions = get(manager, MANAGER_GET_SESSIONS);
		if (sessions != null) {
			try {
				IntByReference size = new IntByReference();
				call(sessions, VECTOR_SIZE, size);
				for (int i = 0; i < size.getValue(); i++) {
					PointerByReference session = new PointerByReference();
					if (call(sessions, VECTOR_GET_AT, i, session) >= 0 && this.keepSpotify(session.getValue()) != null) {
						spotify.add(session.getValue());
					}
				}
			} finally {
				release(sessions);
			}
		}
		Pointer pick = null;
		for (Pointer session : spotify) {
			if (pick == null && this.status(session) == PLAYING) {
				pick = session;
			}
		}
		if (pick == null) {
			pick = this.keepSpotify(get(manager, MANAGER_GET_CURRENT_SESSION));
		}
		if (pick == null && !spotify.isEmpty()) {
			pick = spotify.get(0);
		}
		for (Pointer session : spotify) {
			if (session != pick) {
				release(session);
			}
		}
		return pick;
	}

	/** The session if it is Spotify's; any other one is released and gives null. */
	private Pointer keepSpotify(Pointer session) {
		if (session == null || this.stringProperty(session, SESSION_APP_ID).toLowerCase(Locale.ROOT).contains("spotify")) {
			return session;
		}
		release(session);
		return null;
	}

	private int status(Pointer session) {
		Pointer info = get(session, SESSION_PLAYBACK_INFO);
		if (info == null) {
			return -1;
		}
		try {
			IntByReference status = new IntByReference(-1);
			call(info, PLAYBACK_STATUS, status);
			return status.getValue();
		} finally {
			release(info);
		}
	}

	private Sample describe(Pointer session) throws Exception {
		PointerByReference op = new PointerByReference();
		check(call(session, SESSION_MEDIA_PROPERTIES_ASYNC, op), "TryGetMediaPropertiesAsync");
		Pointer props = this.await(op.getValue());
		if (props == null) {
			return null;
		}
		String title;
		String artist;
		String album;
		String albumArtist;
		try {
			title = this.stringProperty(props, PROPS_TITLE);
			artist = this.stringProperty(props, PROPS_ARTIST);
			album = this.stringProperty(props, PROPS_ALBUM_TITLE);
			albumArtist = this.stringProperty(props, PROPS_ALBUM_ARTIST);
		} finally {
			release(props);
		}
		long position = 0L;
		long duration = 0L;
		Pointer timeline = get(session, SESSION_TIMELINE);
		if (timeline != null) {
			try {
				position = millis(timeline, TIMELINE_POSITION);
				duration = millis(timeline, TIMELINE_END);
			} finally {
				release(timeline);
			}
		}
		return new Sample(this.status(session) == PLAYING, title, artist, album, position, duration, albumArtist);
	}

	/** A TimeSpan property (100 ns ticks) in milliseconds, 0 when it can't be read. */
	private static long millis(Pointer object, int slot) {
		LongByReference ticks = new LongByReference();
		return call(object, slot, ticks) < 0 ? 0L : Math.max(0L, ticks.getValue() / 10_000L);
	}

	// ------------------------------------------------------------------ WinRT plumbing

	/** Waits for an IAsyncOperation (up to 8 s), returns its result and releases the operation. */
	private Pointer await(Pointer operation) throws Exception {
		if (operation == null) {
			return null;
		}
		try {
			PointerByReference info = new PointerByReference();
			check(call(operation, QUERY_INTERFACE, guid(IID_ASYNC_INFO), info), "IAsyncInfo");
			try {
				long deadline = System.currentTimeMillis() + 8000L;
				while (true) {
					IntByReference status = new IntByReference();
					check(call(info.getValue(), ASYNC_INFO_STATUS, status), "get_Status");
					if (status.getValue() == 1) {
						break;
					}
					if (status.getValue() != 0 || System.currentTimeMillis() > deadline) {
						return null;
					}
					Thread.sleep(10L);
				}
			} finally {
				release(info.getValue());
			}
			PointerByReference result = new PointerByReference();
			check(call(operation, ASYNC_OP_GET_RESULTS, result), "GetResults");
			return result.getValue();
		} finally {
			release(operation);
		}
	}

	/** A text property as one line, "" when it can't be read. */
	private String stringProperty(Pointer object, int slot) {
		Pointer hstring = get(object, slot);
		if (hstring == null) {
			return "";
		}
		try {
			IntByReference length = new IntByReference();
			Pointer raw = (Pointer) this.combase.getFunction("WindowsGetStringRawBuffer").invoke(Pointer.class, new Object[] {hstring, length});
			return raw == null ? "" : new String(raw.getCharArray(0, length.getValue()))
				.replaceAll("[\\t\\r\\n]", " ").replace("\uFEFF", "").replace("\0", "");
		} finally {
			this.deleteHstring(hstring);
		}
	}

	private Pointer hstring(String value) throws Exception {
		PointerByReference out = new PointerByReference();
		check(this.combase.getFunction("WindowsCreateString").invokeInt(new Object[] {new WString(value), value.length(), out}), "WindowsCreateString");
		return out.getValue();
	}

	private void deleteHstring(Pointer hstring) {
		if (hstring != null) {
			this.combase.getFunction("WindowsDeleteString").invokeInt(new Object[] {hstring});
		}
	}

	/** Calls vtable slot {@code slot} on a COM object; returns the HRESULT. */
	private static int call(Pointer object, int slot, Object... args) {
		Pointer vtable = object.getPointer(0);
		Function function = Function.getFunction(vtable.getPointer((long) slot * Native.POINTER_SIZE), Function.ALT_CONVENTION);
		Object[] full = new Object[args.length + 1];
		full[0] = object;
		System.arraycopy(args, 0, full, 1, args.length);
		return function.invokeInt(full);
	}

	/** Reads a pointer property, null when there is none or the call fails. */
	private static Pointer get(Pointer object, int slot) {
		PointerByReference value = new PointerByReference();
		return call(object, slot, value) < 0 ? null : value.getValue();
	}

	private static void release(Pointer object) {
		if (object != null) {
			call(object, RELEASE);
		}
	}

	private static void check(int hresult, String what) throws Exception {
		if (hresult < 0) {
			throw new Exception(what + " failed: 0x" + Integer.toHexString(hresult));
		}
	}

	/** A GUID string as the 16-byte struct COM expects. */
	private static Memory guid(String text) {
		String hex = text.replace("{", "").replace("}", "").replace("-", "");
		Memory memory = new Memory(16);
		memory.setInt(0, (int) Long.parseLong(hex.substring(0, 8), 16));
		memory.setShort(4, (short) Integer.parseInt(hex.substring(8, 12), 16));
		memory.setShort(6, (short) Integer.parseInt(hex.substring(12, 16), 16));
		for (int i = 0; i < 8; i++) {
			memory.setByte(8 + i, (byte) Integer.parseInt(hex.substring(16 + i * 2, 18 + i * 2), 16));
		}
		return memory;
	}
}
