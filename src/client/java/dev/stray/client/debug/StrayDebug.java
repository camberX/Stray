package dev.stray.client.debug;

import dev.stray.client.item.ItemAppearance;
import dev.stray.client.util.Chat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The logging flags of the debug menu ({@link DebugTools}): off again after a restart. */
public final class StrayDebug {
	private static final int[] COMPOSTER_SLOTS = {2, 7};
	private static final Set<String> FLAGS = new HashSet<>();
	private static String lastComposterDump = "";

	private StrayDebug() {
	}

	public static void tick(Minecraft client) {
		if (!enabled("composter") || client.player == null) {
			lastComposterDump = "";
			return;
		}
		dumpComposter(false);
	}

	public static boolean enabled(String flag) {
		return FLAGS.contains(flag.toLowerCase(Locale.ROOT));
	}

	/** Turns a flag on or off, with what goes with it. */
	static void set(String flag, boolean on) {
		if (on) {
			FLAGS.add(flag);
		} else {
			FLAGS.remove(flag);
		}
		if (!on && "hotm".equals(flag)) {
			HotmRecorder.close();
		}
		if (on && "composter".equals(flag)) {
			lastComposterDump = "";
			dumpComposter(true);
		}
	}

	private static void dumpComposter(boolean force) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return;
		}
		if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
			if (force) {
				tell("Open a chest (Composter) so slots 2 and 7 can be dumped.");
			}
			lastComposterDump = "";
			return;
		}
		String title = clean(screen.getTitle());
		StringBuilder signature = new StringBuilder(title).append('\n');
		List<String> lines = new ArrayList<>();
		lines.add("title=" + quote(title)
			+ " slots=" + screen.getMenu().slots.size()
			+ " screen=" + screen.getClass().getSimpleName());
		for (int index : COMPOSTER_SLOTS) {
			describeSlot(screen, index, lines, signature);
		}
		String dump = signature.toString();
		if (!force && dump.equals(lastComposterDump)) {
			return;
		}
		lastComposterDump = dump;
		tell("Composter slots 2 and 7:");
		lines.forEach(StrayDebug::tell);
	}

	private static void describeSlot(AbstractContainerScreen<?> screen, int index, List<String> lines, StringBuilder signature) {
		List<Slot> slots = screen.getMenu().slots;
		if (index >= slots.size()) {
			lines.add("slot " + index + " missing (menu has " + slots.size() + ")");
			signature.append("missing ").append(index).append('\n');
			return;
		}
		ItemStack stack = slots.get(index).getItem();
		boolean prior = ItemAppearance.suppress();
		try {
			if (stack.isEmpty()) {
				lines.add("slot " + index + " empty");
				signature.append("empty ").append(index).append('\n');
				return;
			}
			String name = clean(stack.getHoverName());
			String customName = clean(stack.get(DataComponents.CUSTOM_NAME));
			ItemLore lore = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
			List<Component> loreLines = lore.lines();
			List<Component> styled = lore.styledLines();
			lines.add("slot " + index + " name=" + quote(name)
				+ (customName.isBlank() ? "" : " custom=" + quote(customName))
				+ " lore=" + loreLines.size()
				+ " styled=" + styled.size());
			signature.append(index).append('|').append(name).append('|').append(loreLines.size()).append('\n');
			if (loreLines.isEmpty() && styled.isEmpty()) {
				lines.add("  (no lore)");
				return;
			}
			int count = Math.max(loreLines.size(), styled.size());
			for (int i = 0; i < count; i++) {
				if (i < loreLines.size()) {
					String text = loreLines.get(i).getString();
					lines.add("  lore[" + i + "]=" + quote(text));
					signature.append(text).append('\n');
				}
				if (i < styled.size()) {
					String text = styled.get(i).getString();
					if (i >= loreLines.size() || !text.equals(loreLines.get(i).getString())) {
						lines.add("  styled[" + i + "]=" + quote(text));
						signature.append("s:").append(text).append('\n');
					}
				}
			}
		} finally {
			ItemAppearance.resume(prior);
		}
	}

	private static String clean(Component component) {
		return component == null ? "" : component.getString().replace('\u00A0', ' ').trim();
	}

	private static String quote(String value) {
		return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
	}

	public static void tell(String text) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null) {
			client.player.sendSystemMessage(Chat.line("Debug", text));
		}
	}
}
