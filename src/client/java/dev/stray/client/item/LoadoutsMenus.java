package dev.stray.client.item;

import dev.stray.client.util.Text;
import dev.stray.client.config.StrayConfig;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.Equippable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hypixel {@code /loadouts} is a 6-row chest: gear preview on the left,
 * a 3×4 loadout grid in columns 6–8 (ice / pet icons live there), paging
 * on the rim.
 */
public final class LoadoutsMenus {
	public enum Kind {
		HELMET,
		CHEST,
		LEGS,
		BOOTS,
		NECKLACE,
		CLOAK,
		BELT,
		GLOVES,
		PET,
		POWER,
		TUNING,
		HOTM,
		HOTF,
		LOADOUT,
		NEXT,
		PREV,
		CLOSE,
		OTHER
	}

	public record Piece(int slot, ItemStack stack, Kind kind, String name, boolean selected) {
		public Piece copy() {
			return new Piece(slot, copyStack(stack), kind, name, selected);
		}
	}

	public record Snapshot(
		String title,
		String page,
		List<Piece> loadouts,
		List<Piece> contents,
		Piece next,
		Piece prev,
		Piece close,
		ItemStack helmet,
		ItemStack chest,
		ItemStack legs,
		ItemStack boots,
		ItemStack pet,
		Component petName
	) {
		public static Snapshot empty() {
			return new Snapshot(
				"Loadouts",
				"",
				List.of(),
				List.of(),
				null,
				null,
				null,
				ItemStack.EMPTY,
				ItemStack.EMPTY,
				ItemStack.EMPTY,
				ItemStack.EMPTY,
				ItemStack.EMPTY,
				Component.empty()
			);
		}

		public Snapshot copy() {
			return new Snapshot(
				title,
				page,
				copyPieces(loadouts),
				copyPieces(contents),
				next == null ? null : next.copy(),
				prev == null ? null : prev.copy(),
				close == null ? null : close.copy(),
				copyStack(helmet),
				copyStack(chest),
				copyStack(legs),
				copyStack(boots),
				copyStack(pet),
				petName
			);
		}

		public Snapshot withSelectedSlot(int slot) {
			return new Snapshot(
				title,
				page,
				loadouts.stream().map(piece -> new Piece(piece.slot, piece.stack, piece.kind, piece.name, piece.slot == slot)).toList(),
				contents,
				next,
				prev,
				close,
				helmet,
				chest,
				legs,
				boots,
				pet,
				petName
			);
		}

		public boolean hasLoadouts() {
			return !loadouts.isEmpty();
		}

		/** True when the snapshot has real items, not just empty loadout wells. */
		public boolean hasItems() {
			return !helmet.isEmpty() || !chest.isEmpty() || !legs.isEmpty() || !boots.isEmpty() || !pet.isEmpty()
				|| hasFilled(loadouts) || hasFilled(contents);
		}
	}

	private static final Pattern PAGE = Pattern.compile("\\((\\d+)\\s*/\\s*(\\d+)\\)");
	/** Hypixel chest title: {@code (1/3) Loadouts}. The page numbers change. */
	private static final Pattern TITLE = Pattern.compile(
		"[(\\uFF08]\\s*\\d+\\s*[/\\u2044\\u2215]\\s*\\d+\\s*[)\\uFF09]\\s*Loadouts",
		Pattern.CASE_INSENSITIVE
	);
	private static final Pattern PET_NAME = Pattern.compile("\\[\\s*lvl\\s*\\d+\\s*]\\s*(.+)", Pattern.CASE_INSENSITIVE);
	private static final int COLS = 9;
	private static final int LOADOUT_COL0 = 5;
	private static final int LOADOUT_COLS = 3;
	private static final int LOADOUT_ROW0 = 1;
	private static final int LOADOUT_ROWS = 4;

	private LoadoutsMenus() {
	}

	public static boolean enabled() {
		return StrayConfig.get().loadoutsEnabled && StrayConfig.get().loadoutsMenuEnabled;
	}

	public static boolean matches(Component title) {
		return title != null && matches(title.getString());
	}

	public static boolean matches(String title) {
		return TITLE.matcher(strip(title)).find();
	}

	public static boolean matches(AbstractContainerMenu menu, Component title) {
		return menu != null && matches(title);
	}

	public static Snapshot read(AbstractContainerMenu menu, Component title) {
		if (!matches(menu, title)) {
			return Snapshot.empty();
		}
		int chest = Math.max(0, menu.slots.size() - 36);
		List<Piece> loadouts = new ArrayList<>();
		List<Piece> contents = new ArrayList<>();
		Piece next = null;
		Piece prev = null;
		Piece close = null;
		Map<Kind, ItemStack> first = new EnumMap<>(Kind.class);
		for (int i = 0; i < chest; i++) {
			ItemStack stack = menu.slots.get(i).getItem();
			boolean inGrid = loadoutIndex(i);
			if (inGrid && stack.isEmpty()) {
				loadouts.add(new Piece(i, ItemStack.EMPTY, Kind.LOADOUT, "Loadout " + (loadouts.size() + 2), false));
				continue;
			}
			if (!inGrid && isFiller(stack)) {
				continue;
			}
			String blob = blob(stack);
			String name = nameOf(stack);
			Kind kind = classify(stack, blob, inGrid);
			Piece piece = new Piece(i, stack, kind, name, selected(blob, name));
			switch (kind) {
				case LOADOUT -> loadouts.add(piece);
				case NEXT -> next = piece;
				case PREV -> prev = piece;
				case CLOSE -> close = piece;
				default -> {
					contents.add(piece);
					first.putIfAbsent(kind, stack);
				}
			}
		}
		ItemStack pet = first.getOrDefault(Kind.PET, ItemStack.EMPTY);
		if (pet.isEmpty()) {
			pet = firstPet(contents, false);
		}
		if (pet.isEmpty()) {
			pet = firstPet(loadouts, true);
		}
		if (pet.isEmpty()) {
			pet = firstPet(loadouts, false);
		}
		return new Snapshot(
			strip(title.getString()),
			pageLabel(title.getString()),
			List.copyOf(loadouts),
			List.copyOf(contents),
			next,
			prev,
			close,
			first.getOrDefault(Kind.HELMET, ItemStack.EMPTY),
			first.getOrDefault(Kind.CHEST, ItemStack.EMPTY),
			first.getOrDefault(Kind.LEGS, ItemStack.EMPTY),
			first.getOrDefault(Kind.BOOTS, ItemStack.EMPTY),
			pet,
			petName(pet)
		);
	}

	private static ItemStack firstPet(List<Piece> pieces, boolean selected) {
		for (Piece piece : pieces) {
			if ((piece.selected || !selected) && looksLikePet(piece.name, piece.stack)) {
				return piece.stack;
			}
		}
		return ItemStack.EMPTY;
	}

	private static Kind classify(ItemStack stack, String blob, boolean inGrid) {
		return isClose(stack, blob) ? Kind.CLOSE
			: isNext(blob) ? Kind.NEXT
			: isPrev(blob) ? Kind.PREV
			: inGrid ? Kind.LOADOUT
			: looksLikePet(blob, stack) ? Kind.PET
			: contains(blob, "heart of the mountain", "hotm tree", "hotm slot") ? Kind.HOTM
			: contains(blob, "heart of the forest", "hotf tree", "hotf slot") ? Kind.HOTF
			: contains(blob, "tuning point", "magical power tuning", "tuning template") ? Kind.TUNING
			: contains(blob, "accessory power", "power stone", "selected power") ? Kind.POWER
			: contains(blob, "necklace", "pendant", "talisman") ? Kind.NECKLACE
			: blob.contains("cloak") && !blob.contains("power") ? Kind.CLOAK
			: blob.contains("belt") ? Kind.BELT
			: contains(blob, "glove", "gauntlet", "bracelet") ? Kind.GLOVES
			: armorSlot(stack, blob);
	}

	/** Which armour piece the item is, {@link Kind#OTHER} when it isn't one. */
	static Kind armorSlot(ItemStack stack, String blob) {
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
		return contains(blob, "helmet", " circlet", "crown", "hood", "mask", "hat") ? Kind.HELMET
			: contains(blob, "chestplate", "tunic") ? Kind.CHEST
			: contains(blob, "leggings", "pants") ? Kind.LEGS
			: blob.contains("boots") ? Kind.BOOTS
			: Kind.OTHER;
	}

	private static boolean loadoutIndex(int slot) {
		int col = slot % COLS;
		int row = slot / COLS;
		return col >= LOADOUT_COL0
			&& col < LOADOUT_COL0 + LOADOUT_COLS
			&& row >= LOADOUT_ROW0
			&& row < LOADOUT_ROW0 + LOADOUT_ROWS;
	}

	private static boolean isClose(ItemStack stack, String blob) {
		if (stack.is(Items.ARROW) && contains(blob, "close", "back")) {
			return contains(blob, "close", "go back", "exit");
		}
		return stack.is(Items.BARRIER) || contains(blob, "close menu", "go back", "click to close");
	}

	static boolean isNext(String blob) {
		return contains(blob, "next page", "→") && !blob.contains("previous");
	}

	static boolean isPrev(String blob) {
		return contains(blob, "previous page", "prev page", "←") && !blob.contains("next page");
	}

	private static boolean selected(String blob, String name) {
		if (contains(blob, "currently selected", "currently equipped", "currently active", "already selected")) {
			return true;
		}
		return !contains(blob, "click to select", "click to equip this", "left-click to equip")
			&& (contains(blob, "this loadout is selected", "this loadout is equipped", "this loadout is active", "click to deselect", "equipped!")
				|| contains(name, "✔", "✓"));
	}

	public static boolean isFiller(ItemStack stack) {
		if (stack == null || stack.isEmpty() || glassPane(stack)) {
			return true;
		}
		String id = ItemIds.skyblockId(stack);
		if (id != null && (id.contains("STAINED_GLASS") || id.endsWith("_GLASS_PANE") || id.equals("GLASS_PANE"))
			|| contains(blob(stack), "empty slot", "no item", "not equipped", "no accessory", "empty equipment")) {
			return true;
		}
		String name = nameOf(stack).toLowerCase(Locale.ROOT);
		return name.isBlank() || name.equals("empty");
	}

	private static boolean glassPane(ItemStack stack) {
		String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		return path.contains("glass_pane") || path.endsWith("stained_glass");
	}

	private static boolean looksLikePet(String blob, ItemStack stack) {
		if (PET_NAME.matcher(blob).find() || contains(blob, "[lvl", " summoned pet", "click to summon")) {
			return true;
		}
		String id = ItemIds.skyblockId(stack);
		return id != null && (id.equals("PET") || id.endsWith("_PET"));
	}

	private static Component petName(ItemStack stack) {
		if (stack.isEmpty()) {
			return Component.empty();
		}
		boolean prior = ItemAppearance.suppress();
		try {
			Component custom = stack.get(DataComponents.CUSTOM_NAME);
			return custom != null && !custom.getString().isBlank() ? custom : stack.getHoverName();
		} finally {
			ItemAppearance.resume(prior);
		}
	}

	/** The item's name and lore, plain and in lower case. */
	static String blob(ItemStack stack) {
		boolean prior = ItemAppearance.suppress();
		try {
			StringBuilder out = new StringBuilder(nameOf(stack));
			for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
				out.append(' ').append(line.getString());
			}
			return strip(out.toString()).toLowerCase(Locale.ROOT);
		} finally {
			ItemAppearance.resume(prior);
		}
	}

	static String nameOf(ItemStack stack) {
		if (stack.isEmpty()) {
			return "";
		}
		boolean prior = ItemAppearance.suppress();
		try {
			return strip(stack.getHoverName().getString());
		} finally {
			ItemAppearance.resume(prior);
		}
	}

	static String pageLabel(String title) {
		Matcher match = PAGE.matcher(strip(title));
		return match.find() ? match.group(1) + "/" + match.group(2) : "";
	}

	static boolean contains(String blob, String... needles) {
		for (String needle : needles) {
			if (blob.contains(needle)) {
				return true;
			}
		}
		return false;
	}

	static String strip(String value) {
		return Text.strip(value).replace('\u00A0', ' ').trim();
	}

	private static List<Piece> copyPieces(List<Piece> pieces) {
		return pieces.stream().map(Piece::copy).toList();
	}

	static ItemStack copyStack(ItemStack stack) {
		return stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
	}

	private static boolean hasFilled(List<Piece> pieces) {
		for (Piece piece : pieces) {
			if (!piece.stack.isEmpty()) {
				return true;
			}
		}
		return false;
	}
}
