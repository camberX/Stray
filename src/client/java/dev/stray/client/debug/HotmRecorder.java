package dev.stray.client.debug;

import dev.stray.Stray;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * "/stray debug hotm": records what happens in the Heart of the Mountain menu (every click, yours
 * or Auto HOTM tree's, every slot the server changes, menu opens/closes and chat) with timings,
 * to a text file on the desktop.
 */
public final class HotmRecorder {
	private static final String TITLE = "Heart of the Mountain";
	private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
	private static final DateTimeFormatter LINE_TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

	private static BufferedWriter out;
	private static Path file;
	private static long startMs;
	private static String lastTitle = "";
	private static int lastContainer = -1;
	private static final Map<Integer, String> slots = new HashMap<>();

	private HotmRecorder() {
	}

	private static boolean on() {
		return StrayDebug.enabled("hotm");
	}

	/** Called when "/stray debug hotm" is turned off. */
	public static void close() {
		if (out != null) {
			write("=== recording stopped ===");
			try {
				out.close();
			} catch (IOException ignored) {
			}
		}
		out = null;
		file = null;
		slots.clear();
		lastTitle = "";
		lastContainer = -1;
	}

	public static void tick(Minecraft client) {
		if (!on()) {
			if (out != null) {
				close();
			}
			return;
		}
		String title = client.gui.screen() instanceof AbstractContainerScreen<?> screen
			? Text.strip(screen.getTitle().getString()).trim() : "";
		if (!title.equals(lastTitle)) {
			if (title.equals(TITLE) || lastTitle.equals(TITLE)) {
				write(title.isEmpty() ? "MENU closed (was \"" + lastTitle + "\")" : "MENU open \"" + title + "\"");
			}
			lastTitle = title;
			slots.clear();
		}
		if (!title.equals(TITLE) || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
			return;
		}
		AbstractContainerMenu menu = screen.getMenu();
		boolean fresh = menu.containerId != lastContainer;
		if (fresh) {
			lastContainer = menu.containerId;
			slots.clear();
			write("PAGE container=" + menu.containerId + " (full dump follows)");
		}
		int end = Math.max(0, menu.slots.size() - 36);
		for (int i = 0; i < end; i++) {
			String now = describe(menu.slots.get(i).getItem());
			String before = slots.put(i, now);
			if (before == null && now.isEmpty()) {
				continue;
			}
			if (before == null ? !now.isEmpty() : !before.equals(now)) {
				write((fresh || before == null ? "  slot " : "CHANGE slot ") + i + ": " + (now.isEmpty() ? "(empty)" : now));
			}
		}
	}

	/** Every container click the client sends, from the game-mode mixin. */
	public static void onClick(int containerId, int slot, int button, ContainerInput type) {
		if (!on()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
			|| !Text.strip(screen.getTitle().getString()).trim().equals(TITLE)) {
			return;
		}
		AbstractContainerMenu menu = screen.getMenu();
		String item = slot >= 0 && slot < menu.slots.size() ? name(menu.slots.get(slot).getItem()) : "-";
		boolean auto = !dev.stray.Edition.LEGIT && dev.stray.client.mining.HotmPresets.running();
		write("CLICK by " + (auto ? "AUTO" : "YOU") + " slot=" + slot + " button=" + button + " type=" + type
			+ " container=" + containerId + " item=\"" + item + "\"");
	}

	public static void onChat(String plain) {
		if (on() && out != null && plain != null && !plain.isBlank()) {
			write("CHAT " + plain);
		}
	}

	private static String name(ItemStack stack) {
		return stack.isEmpty() ? "" : Text.strip(stack.getHoverName().getString()).trim();
	}

	private static String describe(ItemStack stack) {
		if (stack.isEmpty()) {
			return "";
		}
		StringBuilder text = new StringBuilder(name(stack));
		text.append(" x").append(stack.getCount());
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null) {
			List<String> lines = new ArrayList<>();
			for (Component line : lore.lines()) {
				String plain = Text.strip(line.getString()).trim();
				if (!plain.isEmpty()) {
					lines.add(plain);
				}
			}
			if (!lines.isEmpty()) {
				text.append(" | ").append(String.join(" / ", lines));
			}
		}
		return text.toString();
	}

	private static void write(String line) {
		Minecraft client = Minecraft.getInstance();
		try {
			if (out == null) {
				file = desktop().resolve("stray-hotm-debug_" + LocalDateTime.now().format(FILE_TIME) + ".txt");
				out = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
				startMs = System.currentTimeMillis();
				out.write("Stray HOTM debug recording, started " + LocalDateTime.now() + "\n");
				out.write("Columns: clock time | ms since start | client tick\n\n");
				if (client.player != null) {
					client.player.sendSystemMessage(Component.literal("§bStray §8» §7Recording HOTM menu to §f" + file));
				}
			}
			int tick = client.player == null ? -1 : client.player.tickCount;
			out.write(LocalDateTime.now().format(LINE_TIME) + " | +" + (System.currentTimeMillis() - startMs) + "ms | t" + tick + " | " + line + "\n");
			out.flush();
		} catch (IOException exception) {
			Stray.LOGGER.warn("HOTM debug: could not write {}", file, exception);
		}
	}

	/** The desktop (OneDrive's on Windows if that's where it lives), else the game folder. */
	private static Path desktop() {
		Path home = Path.of(System.getProperty("user.home", "."));
		for (Path candidate : List.of(home.resolve("OneDrive").resolve("Desktop"), home.resolve("Desktop"))) {
			if (Files.isDirectory(candidate)) {
				return candidate;
			}
		}
		return Minecraft.getInstance().gameDirectory.toPath();
	}
}
