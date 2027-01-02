package dev.stray.client.render.overlay.window;

//? if >=26.3 {
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.sdl.SDL_Surface;
import org.lwjgl.system.MemoryStack;

import java.nio.IntBuffer;
import java.util.Arrays;

import static org.lwjgl.sdl.SDLError.*;
import static org.lwjgl.sdl.SDLProperties.*;
import static org.lwjgl.sdl.SDLSurface.*;
import static org.lwjgl.sdl.SDLVideo.*;

// 26.3, X11 and Windows: an SDL3 window with its own GL context (works with the game on OpenGL or Vulkan).
final class SdlOverlayWindow extends OverlayWindow {
	private static final long OPENGL = 0x2L;
	private static final long HIDDEN = 0x8L;
	private static final long BORDERLESS = 0x10L;
	private static final long INPUT_FOCUS = 0x200L;
	private static final long MINIMIZED = 0x40L;
	private static final long HIGH_PIXEL_DENSITY = 0x2000L;
	private static final long ALWAYS_ON_TOP = 0x10000L;
	private static final long UTILITY = 0x20000L;
	private static final long TRANSPARENT = 0x40000000L;
	private static final long NOT_FOCUSABLE = 0x80000000L;
	// alpha size, major, minor, context flags, profile mask, share with current
	private static final int[] ATTRS = {3, 17, 18, 19, 20, 21};
	private static final int[] WANT = {8, 3, 3, 2, 1, 0};
	private static final int ARGB8888 = 0x16362004;

	static volatile long handle;
	private long window;
	private long context;
	private GLCapabilities caps;
	private GLCapabilities gameCaps;
	private long gameWindow;
	private long gameContext;
	private String driver = "";
	private boolean captureExcluded;
	private boolean clickThrough;
	private int[] last = {};

	@Override
	String create() {
		long game = Minecraft.getInstance().getWindow().handle();
		long curWindow = SDL_GL_GetCurrentWindow();
		long curContext = SDL_GL_GetCurrentContext();
		String d = SDL_GetCurrentVideoDriver();
		driver = d == null ? "" : d;
		boolean windows = "windows".equals(driver);
		GLCapabilities before = GameWindow.caps();
		int[] saved = new int[ATTRS.length];
		try (MemoryStack stack = MemoryStack.stackPush()) {
			IntBuffer buf = stack.mallocInt(1);
			for (int i = 0; i < ATTRS.length; i++) {
				SDL_GL_GetAttribute(ATTRS[i], buf);
				saved[i] = buf.get(0);
			}
		}
		int[] size = gameSize(game);
		long flags = OPENGL | HIDDEN | BORDERLESS | TRANSPARENT | UTILITY | NOT_FOCUSABLE | HIGH_PIXEL_DENSITY;
		if (!windows) {
			flags |= ALWAYS_ON_TOP;
		}
		for (int i = 0; i < ATTRS.length; i++) {
			SDL_GL_SetAttribute(ATTRS[i], WANT[i]);
		}
		try {
			window = SDL_CreateWindow(HyprlandIpc.TITLE, Math.max(1, size[2]), Math.max(1, size[3]), flags);
			if (window == 0L) {
				return "could not open the window (" + SDL_GetError() + ")";
			}
			context = SDL_GL_CreateContext(window);
			if (context == 0L) {
				String error = SDL_GetError();
				SDL_DestroyWindow(window);
				window = 0L;
				return "no GL context for it (" + error + ")";
			}
			SDL_GL_MakeCurrent(window, context);
			SDL_GL_SetSwapInterval(0);
			GameWindow.ensureGl(name -> SDL_GL_GetProcAddress(name));
			caps = GL.createCapabilities();
		} finally {
			for (int i = 0; i < ATTRS.length; i++) {
				SDL_GL_SetAttribute(ATTRS[i], saved[i]);
			}
			SDL_GL_MakeCurrent(curWindow, curContext);
			GL.setCapabilities(before);
		}
		int props = SDL_GetWindowProperties(window);
		if (windows) {
			long hwnd = SDL_GetPointerProperty(props, SDL_PROP_WINDOW_WIN32_HWND_POINTER, 0L);
			long gameHwnd = SDL_GetPointerProperty(SDL_GetWindowProperties(game), SDL_PROP_WINDOW_WIN32_HWND_POINTER, 0L);
			try {
				captureExcluded = hwnd != 0L && Win32Overlay.setup(hwnd, gameHwnd);
				clickThrough = hwnd != 0L;
			} catch (Throwable ignored) {
			}
		} else {
			SDL_SetWindowParent(window, game);
			SDL_Surface empty = SDL_CreateSurface(1, 1, ARGB8888);
			if (empty != null) {
				clickThrough = SDL_SetWindowShape(window, empty);
				SDL_DestroySurface(empty);
			}
		}
		handle = window;
		if (!clickThrough) {
			destroy();
			return "could not make the window click-through on " + driver;
		}
		return null;
	}

	private static int[] gameSize(long game) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			IntBuffer x = stack.mallocInt(1);
			IntBuffer y = stack.mallocInt(1);
			IntBuffer w = stack.mallocInt(1);
			IntBuffer h = stack.mallocInt(1);
			SDL_GetWindowPosition(game, x, y);
			SDL_GetWindowSize(game, w, h);
			return new int[]{x.get(0), y.get(0), w.get(0), h.get(0)};
		}
	}

	@Override
	boolean sync(boolean wanted) {
		long game = Minecraft.getInstance().getWindow().handle();
		long gameFlags = SDL_GetWindowFlags(game);
		boolean show = wanted && (ANY_FOCUS || (gameFlags & INPUT_FOCUS) != 0L) && (gameFlags & MINIMIZED) == 0L;
		int[] g = gameSize(game);
		if (!Arrays.equals(g, last)) {
			last = g;
			SDL_SetWindowSize(window, Math.max(1, g[2]), Math.max(1, g[3]));
			SDL_SetWindowPosition(window, g[0], g[1]);
		}
		if (show != shown) {
			shown = show;
			if (show) {
				SDL_ShowWindow(window);
			} else {
				SDL_HideWindow(window);
			}
		}
		try (MemoryStack stack = MemoryStack.stackPush()) {
			IntBuffer w = stack.mallocInt(1);
			IntBuffer h = stack.mallocInt(1);
			SDL_GetWindowSizeInPixels(window, w, h);
			pixelW = Math.max(1, w.get(0));
			pixelH = Math.max(1, h.get(0));
		}
		return show;
	}

	@Override
	void begin() {
		gameWindow = SDL_GL_GetCurrentWindow();
		gameContext = SDL_GL_GetCurrentContext();
		gameCaps = GameWindow.caps();
		SDL_GL_MakeCurrent(window, context);
		GL.setCapabilities(caps);
	}

	@Override
	void end() {
		SDL_GL_SwapWindow(window);
		SDL_GL_MakeCurrent(gameWindow, gameContext);
		GL.setCapabilities(gameCaps);
	}

	@Override
	void destroy() {
		if (context != 0L) {
			SDL_GL_DestroyContext(context);
			context = 0L;
		}
		if (window != 0L) {
			SDL_DestroyWindow(window);
			window = 0L;
		}
		handle = 0L;
	}

	@Override
	String describe() {
		return "SDL " + driver + (captureExcluded ? ", excluded from capture" : "") + (shown ? ", showing" : ", hidden");
	}
}
//?}
