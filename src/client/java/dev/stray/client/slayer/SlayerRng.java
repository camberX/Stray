package dev.stray.client.slayer;

import dev.stray.client.util.Text;
import dev.stray.client.config.SlayerSettings;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.SkyblockItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Slayer RNG meter: the stored XP from the chat line after each boss, the selected item (read
 * from the RNG meter menu or Maddox's slayer menu) and how many more bosses it takes.
 */
public final class SlayerRng {
	public record Snapshot(String slayer, String item, long meter, long needed, long gainPerBoss, String message) {
		public float fraction() {
			return needed <= 0 || meter < 0 ? 0f : (float) Math.min(1d, (double) meter / needed);
		}

		public long bossesLeft() {
			return needed <= 0 || meter < 0 || gainPerBoss <= 0 ? -1 : Math.max(1, (long) Math.ceil((double) (needed - meter) / gainPerBoss));
		}
	}

	private static final Pattern METER = Pattern.compile("^\\s*RNG Meter - ([\\d,]+) Stored XP");
	private static final Pattern SET_ITEM = Pattern.compile("^You set your .* RNG Meter to drop .*!");
	private static final Pattern MENU = Pattern.compile("^(.*) RNG Meter$");
	private static final Pattern BOOK = Pattern.compile("^Enchanted Book \\((.*)\\)$");
	private static long droppedAt;
	private static int scanTick;

	private SlayerRng() {
	}

	private static SlayerSettings settings() {
		return StrayConfig.get().slayer;
	}

	/** The RNG meter key: slayer name without tier, NEU's name for the Bloodfiend. */
	private static String slayerKey() {
		String name = SlayerApi.slayerName();
		return name.equals("Bloodfiend") ? "Riftstalker Bloodfiend" : name;
	}

	private static SlayerSettings.Rng storage() {
		String key = slayerKey();
		return key.isEmpty() ? null : settings().rngData.computeIfAbsent(key, k -> new SlayerSettings.Rng());
	}

	private static boolean selected(SlayerSettings.Rng rng) {
		return rng.item != null && !rng.item.isEmpty();
	}

	/** Returns false when the line should be hidden. */
	public static boolean onChat(String text) {
		if (!settings().rng) {
			return true;
		}
		if (settings().rngHideChat && SlayerApi.plausibleArea() && SET_ITEM.matcher(text).find()) {
			return false;
		}
		Matcher m = METER.matcher(text);
		SlayerSettings.Rng rng = m.find() ? storage() : null;
		if (rng == null) {
			return true;
		}
		long old = rng.meter;
		rng.meter = SlayerApi.parseShort(m.group(1));
		if (old < 0) {
			return !settings().rngHideChat;
		}
		if (!selected(rng) && settings().rngWarnEmpty) {
			SlayerAlerts.title("No RNG meter item!", 0xFF5555, 40);
			SlayerAlerts.chat("No slayer RNG meter item is selected!");
		}
		long diff = rng.meter - old;
		if (diff > 0) {
			rng.gainPerBoss = diff;
			return !settings().rngHideChat || !selected(rng);
		}
		// The meter emptied: the item dropped.
		double pct = rng.needed > 0 ? Math.min(1d, (double) old / rng.needed) * 100d : 0d;
		SlayerAlerts.chat(String.format("§dRNG meter §7dropped at §e%.2f%% §7XP (%,d/%,d)", pct, old, rng.needed));
		rng.meter = 0;
		droppedAt = System.currentTimeMillis();
		return true;
	}

	/** Polls open menus for the selected RNG item. */
	public static void tick(Minecraft client) {
		if (!settings().rng || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen) || ++scanTick % 10 != 0) {
			return;
		}
		String title = Text.strip(screen.getTitle().getString()).trim();
		Matcher menu = MENU.matcher(title);
		if (menu.find()) {
			if (!current(menu.group(1).trim())) {
				return;
			}
			for (Slot slot : screen.getMenu().slots) {
				ItemStack stack = slot.getItem();
				if (!stack.isEmpty() && SlayerTags.has(lore(stack), "SELECTED")) {
					setGoal(NeuIds.of(stack), Text.strip(stack.getHoverName().getString()));
					return;
				}
			}
			return;
		}
		if (title.equals("Slayer") && screen.getMenu().slots.size() > 35) {
			List<String> lore = lore(screen.getMenu().slots.get(35).getItem());
			int at = lore.indexOf("Selected Drop");
			if (at < 0 || at + 1 >= lore.size() || !current(lore.get(0))) {
				return;
			}
			String name = lore.get(at + 1);
			Matcher book = BOOK.matcher(name);
			boolean isBook = book.find();
			String plain = isBook ? book.group(1) : name;
			String id = SkyblockItems.idFromName(plain);
			setGoal(id == null && isBook ? bookId(plain) : id, plain);
		}
	}

	/** Whether a menu is about the slayer of the quest. */
	private static boolean current(String slayer) {
		return slayer.equals(slayerKey()) || slayer.equals(SlayerApi.slayerName());
	}

	private static String bookId(String name) {
		String[] parts = name.trim().split(" ");
		int level = SlayerData.ROMAN.indexOf(parts[parts.length - 1]) + 1;
		if (parts.length < 2 || level == 0) {
			return null;
		}
		return String.join("_", Arrays.copyOf(parts, parts.length - 1)).toUpperCase() + ";" + level;
	}

	private static List<String> lore(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		List<String> out = new ArrayList<>();
		if (lore == null) {
			return out;
		}
		for (Component line : lore.lines()) {
			out.add(Text.strip(line.getString()).trim());
		}
		return out;
	}

	private static void setGoal(String id, String name) {
		SlayerSettings.Rng rng = storage();
		if (rng == null) {
			return;
		}
		rng.item = id == null ? "" : id;
		rng.itemName = id == null ? "" : name;
		rng.needed = id == null ? -1 : SlayerData.rngScore(slayerKey(), id);
	}

	public static Snapshot snapshot() {
		SlayerSettings.Rng rng = storage();
		String slayer = slayerKey();
		if (rng == null) {
			return new Snapshot(slayer, "", -1, -1, -1, "No slayer quest");
		}
		if (rng.needed < 0 && selected(rng)) {
			rng.needed = SlayerData.rngScore(slayer, rng.item);
		}
		String message = null;
		if (!selected(rng)) {
			message = System.currentTimeMillis() - droppedAt < 4000 ? "RNG item dropped!" : "No RNG item selected";
		} else if (rng.meter < 0 || rng.gainPerBoss < 0) {
			message = "Kill the boss twice to start";
		}
		return new Snapshot(slayer, rng.itemName == null ? "" : rng.itemName, rng.meter, rng.needed, rng.gainPerBoss, message);
	}
}
