package dev.stray.client.render.overlay.window;

/** The transparent, click-through window kept over the game window. */
abstract class OverlayWindow {
	/** Testing without a window manager (nothing hands focus back): -Dstray.overlay.anyFocus=true. */
	static final boolean ANY_FOCUS = Boolean.getBoolean("stray.overlay.anyFocus");
	/** The size to draw at. */
	int pixelW = 1;
	int pixelH = 1;
	boolean shown;

	/** Null when it worked, else why not. */
	abstract String create();

	/** Follow the game window; returns whether the overlay should show this frame. */
	abstract boolean sync(boolean wanted);

	/** Makes the overlay's GL context current. */
	abstract void begin();

	/** Shows the frame and gives the game its context back. */
	abstract void end();

	abstract void destroy();

	/** Short description for the debug command. */
	abstract String describe();

	static OverlayWindow make() {
		if (GameWindow.wayland()) {
			return new LayerOverlay();
		}
		//? if >=26.3 {
		return new SdlOverlayWindow();
		//?} else {
		/*return new GlfwOverlayWindow();*///?}
	}
}
