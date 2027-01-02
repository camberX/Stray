package dev.stray.client.ui;

import dev.stray.client.StrayClient;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.LoadoutsMenus;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.PlayerPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Custom Stray chrome for Hypixel {@code /loadouts}. The real chest stays
 * open; every click is sent through that screen's own {@code slotClicked}.
 */
public class LoadoutsScreen extends LoadoutsScreenBase {
	private static final MenuGate GATE = new MenuGate(LoadoutsMenus::enabled, LoadoutsMenus::matches, LoadoutsScreen::new);
	private static LoadoutsMenus.Snapshot cache = LoadoutsMenus.Snapshot.empty();
	private static int pendingEquipIndex = -1;

	private LoadoutsMenus.Snapshot snapshot;
	private int selectedSlot = -1;
	private int pendingSelectSlot = -1;

	private LoadoutsScreen(AbstractContainerScreen<?> vanilla) {
		this(vanilla.getTitle(), vanilla, LoadoutsMenus.Snapshot.empty());
	}

	private LoadoutsScreen(Component title, AbstractContainerScreen<?> vanilla, LoadoutsMenus.Snapshot snapshot) {
		super(GATE, title, vanilla, StrayConfig.LOADOUTS_PER_PAGE, 6, 84f);
		this.snapshot = snapshot;
		syncSelectedSlot();
	}

	public static Screen wrap(Screen screen) {
		return GATE.wrap(screen);
	}

	public static boolean hasCache() {
		return cache.hasItems();
	}

	public static LoadoutsScreen fromCache() {
		allowReopen();
		return new LoadoutsScreen(Component.literal(cache.title()), null, cache.copy());
	}

	public static void allowReopen() {
		GATE.allowReopen();
	}

	public static void resetPending() {
		GATE.reset();
		pendingEquipIndex = -1;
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

	/** How many resent menus were dropped so far. */
	public static int dropped() {
		return GATE.dropped;
	}

	public static int selectedIndex() {
		LoadoutsMenus.Snapshot snap = Minecraft.getInstance().gui.screen() instanceof LoadoutsScreen screen ? screen.snapshot : cache;
		return selected(snap.loadouts(), -1);
	}

	/** The index of the loadout in chest slot {@code slot}, or of the one the menu shows as picked when that is -1; -1 for none. */
	private static int selected(List<LoadoutsMenus.Piece> loadouts, int slot) {
		for (int i = 0; i < loadouts.size(); i++) {
			if (slot >= 0 ? loadouts.get(i).slot() == slot : loadouts.get(i).selected()) {
				return i;
			}
		}
		return -1;
	}

	/** Keybind swap: click the chest when it arrives and never show the menu. */
	public static void armHidden(int index) {
		if (index < 0 || index >= StrayConfig.LOADOUTS_PER_PAGE) {
			return;
		}
		allowReopen();
		pendingEquipIndex = index;
		GATE.silentSwap = true;
		GATE.skipCustomThisOpen = true;
	}

	public static boolean hidingSwap() {
		return GATE.silentSwap && StrayConfig.get().loadoutHideDefault;
	}

	public static boolean hideDefaultChest(Screen screen) {
		return hidingSwap() && GATE.chest(screen) != null;
	}

	public static void cancelSilent() {
		GATE.silentSwap = false;
		pendingEquipIndex = -1;
		GATE.skipCustomThisOpen = false;
		Minecraft client = Minecraft.getInstance();
		if (client.player != null && GATE.chest(client.gui.screen()) != null) {
			client.player.closeContainer();
		}
	}

	/**
	 * Clicks the armed loadout before this tick's movement packet.
	 * Returns true once the click has been sent.
	 */
	public static boolean clickSilentNow(Minecraft client) {
		if (!GATE.silentSwap || pendingEquipIndex < 0 || client.player == null) {
			return false;
		}
		AbstractContainerScreen<?> chest = client.gui.screen() instanceof LoadoutsScreen screen ? screen.vanilla : GATE.chest(client.gui.screen());
		if (chest == null || client.player.containerMenu != chest.getMenu()) {
			return false;
		}
		LoadoutsMenus.Snapshot snap = LoadoutsMenus.read(chest.getMenu(), chest.getTitle());
		if (snap.loadouts().size() <= pendingEquipIndex) {
			return false;
		}
		int slot = snap.loadouts().get(pendingEquipIndex).slot();
		pendingEquipIndex = -1;
		GATE.silentSwap = false;
		new QueuedClick(slot, 0).send(chest);
		if (snap.hasItems()) {
			cache = snap.withSelectedSlot(slot);
		}
		GATE.suppressReopen();
		GATE.skipCustomThisOpen = true;
		client.player.closeContainer();
		if (client.gui.screen() instanceof LoadoutsScreen) {
			client.gui.setScreen(null);
		}
		return true;
	}

	@Override
	protected void adoptMenu() {
		if (menu == null) {
			return;
		}
		LoadoutsMenus.Snapshot next = LoadoutsMenus.read(menu, getTitle());
		if (next.hasItems() || !snapshot.hasItems()) {
			snapshot = next;
			syncSelectedSlot();
		}
		rememberCache();
		tryPendingEquip();
	}

	@Override
	protected void tryPendingEquip() {
		if (pendingEquipIndex >= 0 && pendingEquipIndex < snapshot.loadouts().size()) {
			int index = pendingEquipIndex;
			pendingEquipIndex = -1;
			equip(index);
		}
	}

	@Override
	protected void storeCache() {
		if (snapshot.hasItems() && LoadoutsMenus.matches(snapshot.title())) {
			cache = snapshot.copy();
		}
	}

	private static int slotOf(LoadoutsMenus.Piece piece) {
		return piece == null ? -1 : piece.slot();
	}

	@Override
	protected void drawMenu() {
		drawBar("Loadouts", snapshot.page(), snapshot.title(), slotOf(snapshot.prev()), slotOf(snapshot.next()), slotOf(snapshot.close()));
		drawCard();
	}

	@Override
	protected int count() {
		return snapshot.loadouts().size();
	}

	@Override
	protected int tooltipY(int mouseY) {
		return bar.tooltipY(tooltip, mouseY);
	}

	/** The loadout you have on: Hypixel's menu only shows the gear of that one. */
	private void drawCard() {
		int index = selected(snapshot.loadouts(), selectedSlot);
		if (index >= tiles() || !snapshot.hasItems()) {
			return;
		}
		float w = 246f;
		float tx = card(w, Math.max(0, index), loadoutName(index),
			new PlayerPreview.Gear(snapshot.helmet(), snapshot.chest(), snapshot.legs(), snapshot.boots()));
		float maxW = cardRoom(w);
		float ty = bar.y + 31;
		Component petName = snapshot.petName();
		if (petName != null && !petName.getString().isBlank()) {
			fitted(petName, tx, ty, maxW);
		} else {
			GuiDraw.menu(graphics, font, "No pet", tx, ty, StageUi.FAINT);
		}
		ty += 14;

		float well = 20f;
		float gap = 4f;
		float cx = tx;
		LoadoutsMenus.Kind lastGroup = null;
		for (LoadoutsMenus.Piece piece : labeledContents()) {
			LoadoutsMenus.Kind group = groupOf(piece.kind());
			if (lastGroup != null && group != lastGroup || cx + well > tx + maxW) {
				cx = tx;
				ty += well + gap;
			}
			lastGroup = group;
			if (ty + well > bar.y + OutfitBar.CARD_H - 5) {
				break;
			}
			boolean hover = hovered(cx, ty, well, well);
			StageUi.well(graphics, cx, ty, well, hover);
			drawItem(piece.stack(), cx + 2, ty + 2, 1f);
			hit(cx, ty, well, well, Action.SLOT, piece.slot());
			if (hover) {
				tooltip = piece.stack();
			}
			cx += well + gap;
		}
	}

	private static LoadoutsMenus.Kind groupOf(LoadoutsMenus.Kind kind) {
		return switch (kind) {
			case HELMET, CHEST, LEGS, BOOTS -> LoadoutsMenus.Kind.HELMET;
			case NECKLACE, CLOAK, BELT, GLOVES -> LoadoutsMenus.Kind.NECKLACE;
			default -> LoadoutsMenus.Kind.OTHER;
		};
	}

	private String loadoutName(int index) {
		if (index < 0) {
			return "Loadout";
		}
		LoadoutsMenus.Piece piece = snapshot.loadouts().get(index);
		if (!piece.name().isBlank()) {
			String n = piece.name().replaceFirst("(?i)^\\s*loadout\\s*\\d+\\s*[:\\-–]\\s*", "").trim();
			return n.isBlank() ? piece.name() : n;
		}
		return piece.stack().isEmpty() ? "Loadout " + (index + 1) : piece.stack().getHoverName().getString();
	}

	@Override
	protected void drawTile(int index, float x, float y, boolean hover) {
		List<LoadoutsMenus.Piece> loadouts = snapshot.loadouts();
		LoadoutsMenus.Piece piece = index < loadouts.size() ? loadouts.get(index) : null;
		boolean filled = piece != null && !piece.stack().isEmpty();
		bar.tile(graphics, font, x, y, MenuSlotBinds.keyName(index), filled ? loadoutName(index) : "Empty", piece != null && loadoutSelected(piece), hover, !filled);
		if (filled) {
			drawItem(piece.stack(), x + (bar.tileW - 20) * 0.5f, y + 9, 20f / 16f);
			if (hover) {
				tooltip = piece.stack();
			}
		}
		hit(x, y, bar.tileW, OutfitBar.TILE_H, piece == null ? Action.NONE : Action.SLOT, slotOf(piece));
	}

	/** What the loadout holds, in the order of the kinds. */
	private List<LoadoutsMenus.Piece> labeledContents() {
		List<LoadoutsMenus.Piece> out = new ArrayList<>();
		for (LoadoutsMenus.Kind kind : LoadoutsMenus.Kind.values()) {
			for (LoadoutsMenus.Piece piece : snapshot.contents()) {
				if (piece.kind() == kind && !piece.stack().isEmpty() && !LoadoutsMenus.isFiller(piece.stack())) {
					out.add(piece);
				}
			}
		}
		return out;
	}

	@Override
	protected boolean menuKey(KeyEvent event) {
		return StrayClient.loadoutsKey(event);
	}

	@Override
	protected void equip(int index) {
		adoptMenu();
		if (index < snapshot.loadouts().size()) {
			int slot = snapshot.loadouts().get(index).slot();
			markSelected(slot);
			queueClickAndClose(slot);
		}
	}

	private boolean loadoutSelected(LoadoutsMenus.Piece piece) {
		return selectedSlot >= 0 ? piece.slot() == selectedSlot : piece.selected();
	}

	@Override
	protected void markSelected(int slot) {
		if (snapshot.loadouts().stream().noneMatch(piece -> piece.slot() == slot)) {
			return;
		}
		selectedSlot = slot;
		pendingSelectSlot = slot;
		snapshot = snapshot.withSelectedSlot(slot);
		rememberCache();
	}

	private void syncSelectedSlot() {
		List<LoadoutsMenus.Piece> loadouts = snapshot.loadouts();
		int index = selected(loadouts, pendingSelectSlot);
		boolean shown = index >= 0 && loadouts.get(index).selected();
		if (pendingSelectSlot >= 0) {
			selectedSlot = pendingSelectSlot;
			if (shown) {
				pendingSelectSlot = -1;
			} else {
				snapshot = snapshot.withSelectedSlot(pendingSelectSlot);
			}
		} else if (shown) {
			selectedSlot = loadouts.get(index).slot();
		}
	}
}
