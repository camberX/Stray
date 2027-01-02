package dev.stray.client.ui;

import dev.stray.client.StrayClient;
import dev.stray.client.item.WardrobeMenus;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.PlayerPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Custom Stray chrome for Hypixel wardrobe ({@code (1/3) Armor Sets}).
 * One 3D armor model per slot — clicks go through the real chest's {@code slotClicked}.
 */
public class WardrobeScreen extends LoadoutsScreenBase {
	private static final MenuGate GATE = new MenuGate(WardrobeMenus::enabled, WardrobeMenus::matches, WardrobeScreen::new);
	private static WardrobeMenus.Snapshot cache = WardrobeMenus.Snapshot.empty();

	private WardrobeMenus.Snapshot snapshot;
	/** The last hovered set. */
	private int focusIndex = -1;

	private WardrobeScreen(AbstractContainerScreen<?> vanilla) {
		this(vanilla.getTitle(), vanilla, WardrobeMenus.Snapshot.empty());
	}

	private WardrobeScreen(Component title, AbstractContainerScreen<?> vanilla, WardrobeMenus.Snapshot snapshot) {
		super(GATE, title, vanilla, 9, 9, 56f);
		this.snapshot = snapshot;
	}

	public static Screen wrap(Screen screen) {
		return GATE.wrap(screen);
	}

	public static boolean hasCache() {
		return cache.hasSets();
	}

	public static WardrobeScreen fromCache() {
		allowReopen();
		return new WardrobeScreen(Component.literal(cache.title()), null, cache.copy());
	}

	public static void allowReopen() {
		GATE.allowReopen();
	}

	public static void resetPending() {
		GATE.reset();
	}

	public static void tickSwap(Minecraft client) {
		GATE.tick(client);
	}

	/**
	 * Another feature just clicked a set in this menu and closed it (Auto rag / Auto crit):
	 * drop Hypixel's late resend of the menu for a while, the same way picking one here does.
	 */
	public static void blockReopen() {
		GATE.suppressReopen();
	}

	@Override
	protected void adoptMenu() {
		if (menu != null) {
			snapshot = WardrobeMenus.read(menu, getTitle());
		}
	}

	@Override
	protected void openMenu() {
		if (menu != null) {
			adoptMenu();
			rememberCache();
		}
	}

	@Override
	protected void storeCache() {
		if (snapshot.hasSets() && WardrobeMenus.matches(snapshot.title())) {
			cache = snapshot.copy();
		}
	}

	private static int slotOf(WardrobeMenus.Piece piece) {
		return piece == null ? -1 : piece.slot();
	}

	@Override
	protected void drawMenu() {
		drawBar("Wardrobe", snapshot.page(), snapshot.title(), slotOf(snapshot.prev()), slotOf(snapshot.next()), slotOf(snapshot.close()));
		drawCard();
	}

	@Override
	protected int count() {
		return snapshot.sets().size();
	}

	/** The set the card shows: the last one hovered, else the one you wear. -1 when there is none. */
	private int shownIndex() {
		List<WardrobeMenus.ArmorSet> sets = snapshot.sets();
		int count = Math.min(tiles(), sets.size());
		if (focusIndex >= 0 && focusIndex < count && !sets.get(focusIndex).locked()) {
			return focusIndex;
		}
		for (int i = 0; i < count; i++) {
			if (sets.get(i).selected()) {
				return i;
			}
		}
		return -1;
	}

	private static ItemStack[] pieces(WardrobeMenus.ArmorSet set) {
		return new ItemStack[] {set.helmet(), set.chest(), set.legs(), set.boots()};
	}

	private void drawCard() {
		int index = shownIndex();
		if (index < 0) {
			return;
		}
		WardrobeMenus.ArmorSet set = snapshot.sets().get(index);
		float w = 262f;
		float tx = card(w, index, setName(set, index + 1), new PlayerPreview.Gear(set.helmet(), set.chest(), set.legs(), set.boots()));
		float maxW = cardRoom(w);
		float ty = bar.y + 31;
		GuiDraw.menu(graphics, font, set.selected() ? "Worn, click to take off" : "Click to wear", tx, ty, set.selected() ? SignatureLook.accent() : SignatureLook.SOFT);
		ty += 14;
		for (ItemStack stack : pieces(set)) {
			if (stack.isEmpty()) {
				continue;
			}
			float rowH = 20f;
			if (hovered(tx, ty, maxW, rowH)) {
				GuiDraw.roundedFine(graphics, tx - 3, ty, maxW + 6, rowH, SignatureLook.CONTROL_R, SignatureLook.PICKED);
				tooltip = stack;
			}
			drawItem(stack, tx, ty + 3, 0.875f);
			fitted(stack.getHoverName(), tx + 18, ty + 6f, maxW - 18);
			ty += rowH + 1;
		}
	}

	private static String setName(WardrobeMenus.ArmorSet set, int number) {
		if (!set.name().isBlank() && !set.name().matches("(?i)^\\s*(slot|set)\\s*\\d+\\b.*")) {
			return set.name();
		}
		// The chestplate names the set best; helmets are often from somewhere else.
		for (ItemStack stack : new ItemStack[] {set.chest(), set.legs(), set.boots(), set.helmet()}) {
			String name = stack.isEmpty() ? "" : OutfitBar.armorName(stack);
			if (!name.isBlank()) {
				return name;
			}
		}
		return set.hasArmor() ? "Set " + number : "Empty";
	}

	@Override
	protected void drawTile(int index, float x, float y, boolean hover) {
		List<WardrobeMenus.ArmorSet> sets = snapshot.sets();
		WardrobeMenus.ArmorSet set = index < sets.size() ? sets.get(index) : null;
		boolean locked = set == null || set.locked();
		boolean armor = !locked && set.hasArmor();
		if (hover && armor) {
			focusIndex = index;
		}
		bar.tile(graphics, font, x, y, MenuSlotBinds.keyName(index), locked ? "Locked" : setName(set, index + 1), !locked && set.selected(), hover && armor, !armor);
		if (armor) {
			ItemStack[] pieces = pieces(set);
			float icon = 13f;
			float px = x + (bar.tileW - icon * 4) * 0.5f;
			for (int k = 0; k < 4; k++) {
				drawItem(pieces[k], px + k * icon, y + 15, icon / 16f);
			}
		}
		hit(x, y, bar.tileW, OutfitBar.TILE_H, armor ? Action.SLOT : Action.NONE, armor ? set.slot() : -1);
	}

	@Override
	protected boolean menuKey(KeyEvent event) {
		return StrayClient.wardrobeKey(event);
	}

	@Override
	protected void equip(int index) {
		adoptMenu();
		List<WardrobeMenus.ArmorSet> sets = snapshot.sets();
		if (index < sets.size() && !sets.get(index).locked()) {
			queueClickAndClose(sets.get(index).slot());
		}
	}
}
