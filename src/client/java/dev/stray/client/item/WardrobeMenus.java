package dev.stray.client.item;

import dev.stray.client.util.Text;
import dev.stray.client.config.StrayConfig;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.Equippable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hypixel wardrobe is a 6-row chest titled {@code (1/3) Armor Sets}:
 * each column is one armor set (helmet / chest / legs / boots), with
 * equip and paging on the bottom rim.
 */
public final class WardrobeMenus {
	public record Piece(int slot, ItemStack stack) {
		public Piece copy() {
			return new Piece(slot, copyStack(stack));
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
				copyStack(helmet),
				copyStack(chest),
				copyStack(legs),
				copyStack(boots),
				copyStack(icon),
				selected,
				locked,
				name
			);
		}

		public boolean hasArmor() {
			return !empty(helmet) || !empty(chest) || !empty(legs) || !empty(boots);
		}
	}

	public record Snapshot(String title, String page, List<ArmorSet> sets, Piece next, Piece prev, Piece close) {
		public static Snapshot empty() {
			return new Snapshot("Armor Sets", "", List.of(), null, null, null);
		}

		public Snapshot copy() {
			List<ArmorSet> copied = new ArrayList<>(sets.size());
			for (ArmorSet set : sets) {
				copied.add(set.copy());
			}
			return new Snapshot(
				title,
				page,
				List.copyOf(copied),
				next == null ? null : next.copy(),
				prev == null ? null : prev.copy(),
				close == null ? null : close.copy()
			);
		}

		public boolean hasSets() {
			return sets != null && !sets.isEmpty();
		}

		public ArmorSet selected() {
			if (sets == null) {
				return null;
			}
			for (ArmorSet set : sets) {
				if (set.selected()) {
					return set;
				}
			}
			return null;
		}
	}

	private static final Pattern PAGE = Pattern.compile("\\((\\d+)\\s*/\\s*(\\d+)\\)");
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
		return matches(title == null ? "" : title.getString());
	}

	public static boolean matches(String title) {
		String plain = strip(title);
		return !plain.isEmpty() && TITLE.matcher(plain).find();
	}

	public static boolean matches(AbstractContainerMenu menu, Component title) {
		return menu != null && matches(title);
	}

	public static Snapshot read(AbstractContainerMenu menu, Component title) {
		if (!matches(menu, title)) {
			return Snapshot.empty();
		}
		String raw = title == null ? "" : title.getString();
		int chest = Math.max(0, menu.slots.size() - 36);
		int rows = chest / COLS;
		Piece next = null;
		Piece prev = null;
		Piece close = null;
		ArmorSet[] columns = new ArmorSet[COLS];
		for (int col = 0; col < COLS; col++) {
			ItemStack helmet = ItemStack.EMPTY;
			ItemStack chestPiece = ItemStack.EMPTY;
			ItemStack legs = ItemStack.EMPTY;
			ItemStack boots = ItemStack.EMPTY;
			int action = equipSlot(menu, chest, rows, col);
			boolean selected = false;
			boolean locked = false;
			boolean useful = action >= 0;
			String name = "Set " + (col + 1);
			for (int row = 0; row < rows; row++) {
				int index = col + row * COLS;
				if (index < 0 || index >= chest) {
					continue;
				}
				ItemStack stack = stackAt(menu, index);
				if (stack.isEmpty()) {
					continue;
				}
				String blob = blob(stack);
				String stackName = nameOf(stack);
				if (isClose(stack, blob)) {
					close = new Piece(index, stack);
					continue;
				}
				if (isNext(stack, blob)) {
					next = new Piece(index, stack);
					continue;
				}
				if (isPrev(stack, blob)) {
					prev = new Piece(index, stack);
					continue;
				}
				if (row >= 4) {
					if (isLocked(stack, blob)) {
						locked = true;
					}
					selected = selected || equippedButton(stack, blob, stackName);
					useful = true;
					if (!stackName.isBlank()) {
						name = stackName;
					}
					continue;
				}
				if (LoadoutsMenus.isFiller(stack)) {
					continue;
				}
				Kind kind = armorKind(stack, blob);
				if (kind == Kind.OTHER) {
					continue;
				}
				if (kind == Kind.HELMET && helmet.isEmpty()) {
					helmet = stack;
				} else if (kind == Kind.CHEST && chestPiece.isEmpty()) {
					chestPiece = stack;
				} else if (kind == Kind.LEGS && legs.isEmpty()) {
					legs = stack;
				} else if (kind == Kind.BOOTS && boots.isEmpty()) {
					boots = stack;
				}
				useful = true;
			}
			if (!useful && chest < COLS) {
				continue;
			}
			ItemStack icon = firstArmor(helmet, chestPiece, legs, boots);
			columns[col] = new ArmorSet(
				col,
				action >= 0 ? action : col,
				helmet,
				chestPiece,
				legs,
				boots,
				icon,
				selected,
				locked,
				name
			);
		}
		List<ArmorSet> sets = new ArrayList<>();
		for (ArmorSet set : columns) {
			if (set != null) {
				sets.add(set);
			}
		}
		return new Snapshot(
			raw.isBlank() ? "Armor Sets" : strip(raw),
			pageLabel(raw),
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
	private static int equipSlot(AbstractContainerMenu menu, int chest, int rows, int col) {
		if (rows >= 5) {
			int well = col + 4 * COLS;
			if (well < chest && !isNav(stackAt(menu, well))) {
				return well;
			}
		}
		for (int row = Math.min(rows, 5) - 1; row >= 4; row--) {
			int index = col + row * COLS;
			if (index < 0 || index >= chest || isNav(stackAt(menu, index))) {
				continue;
			}
			return index;
		}
		return col < chest ? col : -1;
	}

	private static boolean isNav(ItemStack stack) {
		String blob = blob(stack);
		return isClose(stack, blob) || isNext(stack, blob) || isPrev(stack, blob);
	}

	private enum Kind {
		HELMET,
		CHEST,
		LEGS,
		BOOTS,
		OTHER
	}

	private static Kind armorKind(ItemStack stack, String blob) {
		Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
		if (equippable != null) {
			return switch (equippable.slot()) {
				case HEAD -> Kind.HELMET;
				case CHEST -> Kind.CHEST;
				case LEGS -> Kind.LEGS;
				case FEET -> Kind.BOOTS;
				default -> Kind.OTHER;
			};
		}
		if (contains(blob, "helmet", " circlet", "crown", "hood", "mask", "hat")) {
			return Kind.HELMET;
		}
		if (contains(blob, "chestplate", "tunic")) {
			return Kind.CHEST;
		}
		if (contains(blob, "leggings", "pants")) {
			return Kind.LEGS;
		}
		if (contains(blob, "boots")) {
			return Kind.BOOTS;
		}
		return Kind.OTHER;
	}

	private static ItemStack firstArmor(ItemStack helmet, ItemStack chest, ItemStack legs, ItemStack boots) {
		if (!empty(helmet)) {
			return helmet;
		}
		if (!empty(chest)) {
			return chest;
		}
		if (!empty(legs)) {
			return legs;
		}
		if (!empty(boots)) {
			return boots;
		}
		return ItemStack.EMPTY;
	}

	private static ItemStack stackAt(AbstractContainerMenu menu, int index) {
		if (index < 0 || index >= menu.slots.size()) {
			return ItemStack.EMPTY;
		}
		Slot slot = menu.slots.get(index);
		ItemStack stack = slot.getItem();
		return stack == null ? ItemStack.EMPTY : stack;
	}

	private static boolean isClose(ItemStack stack, String blob) {
		return stack.is(Items.BARRIER) && contains(blob, "close", "go back", "exit", "close menu")
			|| contains(blob, "close menu", "click to close", "go back");
	}

	private static boolean isNext(ItemStack stack, String blob) {
		return contains(blob, "next page", "next →", "→") && !contains(blob, "previous");
	}

	private static boolean isPrev(ItemStack stack, String blob) {
		return contains(blob, "previous page", "prev page", "←") && !contains(blob, "next page");
	}

	private static boolean isLocked(ItemStack stack, String blob) {
		if (contains(blob, "not unlocked", "unlock this", "requires rank", "purchase this slot", "click to unlock")) {
			return true;
		}
		return hasWord(blob, "locked") && !hasWord(blob, "unlocked");
	}

	private static boolean equippedButton(ItemStack stack, String blob, String name) {
		if (contains(blob, "not equipped", "click to equip", "empty slot")) {
			return false;
		}
		if (Boolean.TRUE.equals(stack.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE))) {
			return true;
		}
		return contains(blob, "currently equipped", "currently wearing", "you are wearing", "this set is equipped", "click to unequip", "equipped!")
			|| hasWord(blob, "equipped")
			|| name.contains("✔")
			|| name.contains("✓");
	}

	private static boolean hasWord(String blob, String word) {
		if (blob == null || word == null || word.isEmpty()) {
			return false;
		}
		int from = 0;
		while (from < blob.length()) {
			int at = blob.indexOf(word, from);
			if (at < 0) {
				return false;
			}
			boolean left = at == 0 || !Character.isLetter(blob.charAt(at - 1));
			boolean right = at + word.length() >= blob.length() || !Character.isLetter(blob.charAt(at + word.length()));
			if (left && right) {
				return true;
			}
			from = at + word.length();
		}
		return false;
	}

	private static String blob(ItemStack stack) {
		boolean prior = ItemAppearance.suppress();
		try {
			StringBuilder out = new StringBuilder(nameOf(stack));
			ItemLore lore = stack.get(DataComponents.LORE);
			if (lore != null) {
				for (Component line : lore.lines()) {
					out.append(' ').append(line.getString());
				}
			}
			return strip(out.toString()).toLowerCase(Locale.ROOT);
		} finally {
			ItemAppearance.resume(prior);
		}
	}

	private static String nameOf(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return "";
		}
		boolean prior = ItemAppearance.suppress();
		try {
			return strip(stack.getHoverName().getString());
		} finally {
			ItemAppearance.resume(prior);
		}
	}

	private static String pageLabel(String title) {
		Matcher match = PAGE.matcher(strip(title));
		if (match.find()) {
			return match.group(1) + "/" + match.group(2);
		}
		return "";
	}

	private static boolean contains(String blob, String... needles) {
		if (blob == null || blob.isEmpty()) {
			return false;
		}
		for (String needle : needles) {
			if (blob.contains(needle)) {
				return true;
			}
		}
		return false;
	}

	private static String strip(String value) {
		if (value == null || value.isEmpty()) {
			return "";
		}
		return Text.strip(value).replace('\u00A0', ' ').trim();
	}

	private static boolean empty(ItemStack stack) {
		return stack == null || stack.isEmpty() || LoadoutsMenus.isFiller(stack);
	}

	private static ItemStack copyStack(ItemStack stack) {
		return stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
	}
}
