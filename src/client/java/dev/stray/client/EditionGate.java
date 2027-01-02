package dev.stray.client;

import dev.stray.Edition;
import dev.stray.client.combat.AutoClicker;
import dev.stray.client.editor.WorldEditor;
import dev.stray.client.movement.Freecam;
import dev.stray.client.ui.LoadoutsScreen;
import dev.stray.client.ui.PetsScreen;
import dev.stray.client.ui.WardrobeScreen;
import net.minecraft.client.gui.screens.Screen;

/**
 * Calls into features that Stray Legit leaves out. Each body is behind
 * {@code if (!Edition.LEGIT)}, a compile-time constant, so the legit build has no
 * reference to those classes and the jar can ship without them.
 */
public final class EditionGate {
	private EditionGate() {
	}

	/** True while the world editor is open. */
	public static boolean editorActive() {
		return WorldEditor.active();
	}

	/** The world editor is in both editions: it only changes what you see. */
	public static void openEditor() {
		WorldEditor.enable();
	}

	/** Scroll changes the freecam speed while it is on. */
	public static boolean freecamScroll(double amount) {
		return Freecam.scroll(amount);
	}

	/** True while the auto clicker holds left click. */
	public static boolean autoClickerLeftHeld() {
		return !Edition.LEGIT && AutoClicker.leftHeld();
	}

	public static boolean loadoutsScreen(Screen screen) {
		return !Edition.LEGIT && screen instanceof LoadoutsScreen;
	}

	/** Stray's loadouts menu replacing Hypixel's chest: the chest is not drawn. */
	public static boolean hideDefaultChest(Screen screen) {
		return !Edition.LEGIT && LoadoutsScreen.hideDefaultChest(screen);
	}

	/** Swaps Hypixel's loadouts / wardrobe / pets chest for Stray's menu. */
	public static Screen wrapScreen(Screen screen) {
		return Edition.LEGIT ? screen : PetsScreen.wrap(WardrobeScreen.wrap(LoadoutsScreen.wrap(screen)));
	}
}
