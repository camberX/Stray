package dev.stray.client.mining.fx;

import dev.stray.client.render.PovCapture;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

import java.nio.file.Path;

/**
 * Feeds the pristine procs and the proc tracker. Both only watch (chat and blocks changing) and draw or play
 * sounds for you; nothing is sent, aimed or clicked.
 */
public final class MiningFx {
	private static boolean packsLoaded;

	private MiningFx() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(MiningFx::tick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> FxStats.save());
		ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> {
			if (FxConfig.get().on()) {
				PristineFx.onBlockBroken(pos);
				ProcTracker.onBlockBroken(pos, state);
			}
		});
		LevelRenderEvents.END_EXTRACTION.register(context -> {
			if (context.camera() == null || !PristineFx.hasActive() || PovCapture.capturing()) {
				return;
			}
			try (Gizmos.TemporaryCollection ignored = context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
				PristineFx.draw(context.camera());
			}
		});
	}

	private static void tick(Minecraft client) {
		FxConfig config = FxConfig.get();
		if (client.level == null) {
			PristineFx.clear();
			return;
		}
		// Previews from the menu play even with everything off.
		PristineFx.tick(client);
		if (config.on()) {
			loadPacks();
			ProcTracker.tick();
		}
	}

	/** Your sound and picture folders, read once something here is used. */
	public static void loadPacks() {
		if (!packsLoaded) {
			reloadPacks();
		}
	}

	public static void reloadPacks() {
		packsLoaded = true;
		CustomSounds.reload();
		CustomTextures.reload();
	}

	/** Every system message as the server sent it, before anything hides or changes it. */
	public static void onChat(Component message) {
		if (message == null || !Minecraft.getInstance().isSameThread() || !FxConfig.get().on()) {
			return;
		}
		PristineFx.onMessage(message);
	}

	/** Any block that changed on your side. */
	public static void onBlockChanged(BlockPos pos, BlockState before, BlockState after) {
		if (!FxConfig.get().on() || before == null || after == null || before == after || !Minecraft.getInstance().isSameThread()) {
			return;
		}
		ProcTracker.onBlockChanged(pos, before, after);
	}

	/** Whether a sound about to play is replaced by one of ours. */
	public static boolean replaces(SoundInstance sound) {
		return FxConfig.get().on() && Minecraft.getInstance().isSameThread() && PristineFx.replaceBreakSound(sound);
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.gui.hud.isHidden()) {
			return;
		}
		ProcTracker.render(graphics, null);
	}

	/** Closes the menu and shows something on the block you look at. */
	public static void preview(Runnable show) {
		Minecraft client = Minecraft.getInstance();
		loadPacks();
		client.gui.setScreen(null);
		show.run();
	}

	public static void openFolder(Path folder) {
		reloadPacks();
		//? if >=26.3 {
		com.mojang.blaze3d.Blaze3D.openPath(folder);
		//?} else {
		/*net.minecraft.util.Util.getPlatform().openPath(folder);*///?}
	}

	/** The next of the packs after this one; "" (none) comes after the last. Sounds are read right away. */
	public static String nextPack(String current, String[] names) {
		String next = "";
		if (current.isEmpty()) {
			next = names.length == 0 ? "" : names[0];
		} else {
			for (int i = 0; i < names.length - 1; i++) {
				if (names[i].equals(current)) {
					next = names[i + 1];
				}
			}
		}
		if (names.length > 0) {
			CustomSounds.preload(next);
		}
		return next;
	}
}
