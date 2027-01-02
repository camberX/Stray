package dev.stray.client.render.overlay.window;

//? if <26.3 {
/*import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryStack;

import java.nio.IntBuffer;
import java.util.Arrays;

// 26.2, X11 and Windows: a GLFW window with its own GL context (game on OpenGL or Vulkan).
final class GlfwOverlayWindow extends OverlayWindow {
	private long window;
	private GLCapabilities caps;
	private GLCapabilities gameCaps;
	private long gameContext;
	private int platform;
	private boolean captureExcluded;
	private int[] last = {};

	@Override
	String create() {
		long game = Minecraft.getInstance().getWindow().handle();
		long current = GLFW.glfwGetCurrentContext();
		platform = GLFW.glfwGetPlatform();
		boolean wayland = platform == GLFW.GLFW_PLATFORM_WAYLAND;
		boolean windows = platform == GLFW.GLFW_PLATFORM_WIN32;
		int[] g = gameRect(game);
		GLCapabilities before = GameWindow.caps();
		GLFW.glfwDefaultWindowHints();
		GLFW.glfwWindowHint(GLFW.GLFW_CLIENT_API, GLFW.GLFW_OPENGL_API);
		GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
		GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 3);
		GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
		GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_FORWARD_COMPAT, GLFW.GLFW_TRUE);
		GLFW.glfwWindowHint(GLFW.GLFW_TRANSPARENT_FRAMEBUFFER, GLFW.GLFW_TRUE);
		GLFW.glfwWindowHint(GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_RESIZABLE, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_MOUSE_PASSTHROUGH, GLFW.GLFW_TRUE);
		GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_ALPHA_BITS, 8);
		if (!windows && !wayland) {
			GLFW.glfwWindowHint(GLFW.GLFW_FLOATING, GLFW.GLFW_TRUE);
		}
		try {
			window = GLFW.glfwCreateWindow(Math.max(1, g[2]), Math.max(1, g[3]), HyprlandIpc.TITLE, 0L, 0L);
			if (window == 0L) {
				return "could not open the window";
			}
			GLFW.glfwMakeContextCurrent(window);
			GLFW.glfwSwapInterval(0);
			GameWindow.ensureGl(name -> GLFW.glfwGetProcAddress(name));
			caps = GL.createCapabilities();
		} finally {
			GLFW.glfwDefaultWindowHints();
			GLFW.glfwMakeContextCurrent(current);
			GL.setCapabilities(before);
		}
		if (windows) {
			try {
				captureExcluded = Win32Overlay.setup(GLFWNativeWin32.glfwGetWin32Window(window), GLFWNativeWin32.glfwGetWin32Window(game));
			} catch (Throwable ignored) {
			}
		}
		return null;
	}

	private static int[] gameRect(long game) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			IntBuffer x = stack.mallocInt(1);
			IntBuffer y = stack.mallocInt(1);
			IntBuffer w = stack.mallocInt(1);
			IntBuffer h = stack.mallocInt(1);
			if (GLFW.glfwGetPlatform() != GLFW.GLFW_PLATFORM_WAYLAND) {
				GLFW.glfwGetWindowPos(game, x, y);
			}
			GLFW.glfwGetWindowSize(game, w, h);
			return new int[]{x.get(0), y.get(0), w.get(0), h.get(0)};
		}
	}

	@Override
	boolean sync(boolean wanted) {
		long game = Minecraft.getInstance().getWindow().handle();
		boolean show = wanted && (ANY_FOCUS || GLFW.glfwGetWindowAttrib(game, GLFW.GLFW_FOCUSED) != 0) && GLFW.glfwGetWindowAttrib(game, GLFW.GLFW_ICONIFIED) == 0;
		if (platform != GLFW.GLFW_PLATFORM_WAYLAND) {
			int[] g = gameRect(game);
			if (!Arrays.equals(g, last)) {
				last = g;
				GLFW.glfwSetWindowSize(window, Math.max(1, g[2]), Math.max(1, g[3]));
				GLFW.glfwSetWindowPos(window, g[0], g[1]);
			}
		}
		if (show != shown) {
			shown = show;
			if (show) {
				GLFW.glfwShowWindow(window);
			} else {
				GLFW.glfwHideWindow(window);
			}
		}
		try (MemoryStack stack = MemoryStack.stackPush()) {
			IntBuffer w = stack.mallocInt(1);
			IntBuffer h = stack.mallocInt(1);
			GLFW.glfwGetFramebufferSize(window, w, h);
			pixelW = Math.max(1, w.get(0));
			pixelH = Math.max(1, h.get(0));
		}
		return show;
	}

	@Override
	void begin() {
		gameContext = GLFW.glfwGetCurrentContext();
		gameCaps = GameWindow.caps();
		GLFW.glfwMakeContextCurrent(window);
		GL.setCapabilities(caps);
	}

	@Override
	void end() {
		GLFW.glfwSwapBuffers(window);
		GLFW.glfwMakeContextCurrent(gameContext);
		GL.setCapabilities(gameCaps);
	}

	@Override
	void destroy() {
		if (window != 0L) {
			GLFW.glfwDestroyWindow(window);
			window = 0L;
		}
	}

	@Override
	String describe() {
		return "GLFW " + platform + (captureExcluded ? ", excluded from capture" : "") + (shown ? ", showing" : ", hidden");
	}
}
*///?}
