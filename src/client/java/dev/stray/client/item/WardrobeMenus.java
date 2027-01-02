package dev.stray.client.item;

import dev.stray.client.config.StrayConfig;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Hypixel wardrobe is a 6-row chest titled {@code (1/3) Armor Sets}:
 * each column is one armor set (helmet / chest / legs / boots), with
 * equip and paging on the bottom rim.
 */
public final class WardrobeMenus {
	public record Piece(int slot, ItemStack stack) {
		public Piece copy() {
			return new Piece(slot, LoadoutsMenus.copyStack(stack));
		}
	}

	public record ArmorSet(
		int index,
		int slot,
		ItemStack helmet,
		ItemStack chest,
		ItemStack legs,
		ItemStack boots,
		ItemStack icon,
		boolean selected,
		boolean locked,
		String name
	) {
		public ArmorSet copy() {
			return new ArmorSet(
				index,
				slot,
				LoadoutsMenus.copyStack(helmet),
				LoadoutsMenus.copyStack(chest),
				LoadoutsMenus.copyStack(legs),
				LoadoutsMenus.copyStack(boots),
				LoadoutsMenus.copyStack(icon),
				selected,
				locked,
				name
			);
		}

		public boolean hasArmor() {
			return !LoadoutsMenus.isFiller(helmet) || !LoadoutsMenus.isFiller(chest)
				|| !LoadoutsMenus.isFiller(legs) || !LoadoutsMenus.isFiller(boots);
		}
	}

	public record Snapshot(String title, String page, List<ArmorSet> sets, Piece next, Piece prev, Piece close) {
		public static Snapshot empty() {
			return new Snapshot("Armor Sets", "", List.of(), null, null, null);
		}

		public Snapshot copy() {
			return new Snapshot(
				title,
				page,
				sets.stream().map(ArmorSet::copy).toList(),
				next == null ? null : next.copy(),
				prev == null ? null : prev.copy(),
				close == null ? null : close.copy()
			);
		}

		public boolean hasSets() {
			return !sets.isEmpty();
		}
	}

	/** Hypixel titles: {@code (1/3) Armor Sets}, older {@code Wardrobe (1/2)}. */
	private static final Pattern TITLE = Pattern.compile(
		"[(\\uFF08]\\s*\\d+\\s*[/\\u2044\\u2215]\\s*\\d+\\s*[)\\uFF09]\\s*(?:Armor Sets|Wardrobe)"
			+ "|(?:Armor Sets|Wardrobe)\\s*[(\\uFF08]\\s*\\d+\\s*[/\\u2044\\u2215]\\s*\\d+\\s*[)\\uFF09]"
			+ "|^\\s*(?:Armor Sets|Wardrobe)\\s*$",
		Pattern.CASE_INSENSITIVE
	);
	private static final int COLS = 9;

	private WardrobeMenus() {
	}

	public static boolean enabled() {
		return StrayConfig.get().wardrobeEnabled && StrayConfig.get().wardrobeMenuEnabled;
	}

	public static boolean matches(Component title) {
		return title != null && matches(title.getString());
	}

	public static boolean matches(String title) {
		return TITLE.matcher(LoadoutsMenus.strip(title)).find();
	}

	public static boolean matches(AbstractContainerMenu menu, Component title) {
		return menu != null && matches(title);
	}

	public static Snapshot read(AbstractContainerMenu menu, Component title) {
		if (!matches(menu, title)) {
			return Snapshot.empty();
		}
		int chest = Math.max(0, menu.slots.size() - 36);
		int rows = chest / COLS;
		Piece next = null;
		Piece prev = null;
		Piece close = null;
		List<ArmorSet> sets = new ArrayList<>();
		for (int col = 0; col < Math.min(COLS, chest); col++) {
			Map<LoadoutsMenus.Kind, ItemStack> armor = new EnumMap<>(LoadoutsMenus.Kind.class);
			boolean selected = false;
			boolean locked = false;
			String name = "Set " + (col + 1);
			for (int row = 0; row < rows; row++) {
				int index = col + row * COLS;
				ItemStack stack = menu.slots.get(index).getItem();
				if (stack.isEmpty()) {
					continue;
				}
				String blob = LoadoutsMenus.blob(stack);
				if (isClose(stack, blob)) {
					close = new Piece(index, stack);
				} else if (LoadoutsMenus.isNext(blob)) {
					next = new Piece(index, stack);
				} else if (LoadoutsMenus.isPrev(blob)) {
					prev = new Piece(index, stack);
				} else if (row >= 4) {
					String stackName = LoadoutsMenus.nameOf(stack);
					locked |= isLocked(blob);
					selected |= equippedButton(stack, blob, stackName);
					if (!stackName.isBlank()) {
						name = stackName;
					}
				} else if (!LoadoutsMenus.isFiller(stack)) {
					LoadoutsMenus.Kind kind = LoadoutsMenus.armorSlot(stack, blob);
					if (kind != LoadoutsMenus.Kind.OTHER) {
						armor.putIfAbsent(kind, stack);
					}
				}
			}
			sets.add(new ArmorSet(
				col,
				equipSlot(menu, rows, col),
				armor.getOrDefault(LoadoutsMenus.Kind.HELMET, ItemStack.EMPTY),
				armor.getOrDefault(LoadoutsMenus.Kind.CHEST, ItemStack.EMPTY),
				armor.getOrDefault(LoadoutsMenus.Kind.LEGS, ItemStack.EMPTY),
				armor.getOrDefault(LoadoutsMenus.Kind.BOOTS, ItemStack.EMPTY),
				armor.values().stream().findFirst().orElse(ItemStack.EMPTY),
				selected,
				locked,
				name
			));
		}
		return new Snapshot(
			LoadoutsMenus.strip(title.getString()),
			LoadoutsMenus.pageLabel(title.getString()),
			List.copyOf(sets),
			next,
			prev,
			close
		);
	}

	/**
	 * Hypixel's click-to-equip well is the 5th chest row (slots 36-44),
	 * same as SkyHanni {@code inventorySlot}. The last row is Go Back / Next.
	 */
	private static int equipSlot(AbstractContainerMenu menu, int rows, int col) {
		int well = col + 4 * COLS;
		return rows >= 5 && !isNav(menu.slots.get(well).getItem()) ? well : col;
	}

	private static boolean isNav(ItemStack stack) {
		String blob = LoadoutsMenus.blob(stack);
		return isClose(stack, blob) || LoadoutsMenus.isNext(blob) || LoadoutsMenus.isPrev(blob);
	}

	private static boolean isClose(ItemStack stack, String blob) {
		return stack.is(Items.BARRIER) && LoadoutsMenus.contains(blob, "close", "exit")
			|| LoadoutsMenus.contains(blob, "close menu", "click to close", "go back");
	}

	private static boolean isLocked(String blob) {
		return LoadoutsMenus.contains(blob, "not unlocked", "unlock this", "requires rank", "purchase this slot", "click to unlock")
			|| hasWord(blob, "locked") && !hasWord(blob, "unlocked");
	}

	private static boolean equippedButton(ItemStack stack, String blob, String name) {
		return !LoadoutsMenus.contains(blob, "not equipped", "click to equip", "empty slot")
			&& (Boolean.TRUE.equals(stack.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE))
				|| LoadoutsMenus.contains(blob, "currently equipped", "currently wearing", "you are wearing", "this set is equipped", "click to unequip", "equipped!")
				|| hasWord(blob, "equipped")
				|| LoadoutsMenus.contains(name, "✔", "✓"));
	}

	private static boolean hasWord(String blob, String word) {
		int at = blob.indexOf(word);
		while (at >= 0) {
			int end = at + word.length();
			if ((at == 0 || !Character.isLetter(blob.charAt(at - 1)))
				&& (end >= blob.length() || !Character.isLetter(blob.charAt(end)))) {
				return true;
			}
			at = blob.indexOf(word, end);
		}
		return false;
	}
}
