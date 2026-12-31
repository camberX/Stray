package dev.stray.client.ui;

import dev.stray.client.StrayClient;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.item.WardrobeMenus;
import dev.stray.client.mixin.AbstractContainerScreenInvoker;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.PlayerPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Custom Stray chrome for Hypixel wardrobe ({@code (1/3) Armor Sets}).
 * One 3D armor model per slot — clicks go through the real chest's {@code slotClicked}.
 */
public class WardrobeScreen extends Screen {
	private static WardrobeMenus.Snapshot cache = WardrobeMenus.Snapshot.empty();
	private static final List<QueuedClick> QUEUE = new ArrayList<>();
	private static final long SUPPRESS_NS = 3_000_000_000L;
	private static boolean silentFlush;
	private static boolean cancelIncoming;
	private static boolean skipCustomThisOpen;
	private static long suppressUntil;

	private AbstractContainerScreen<?> vanilla;
	private AbstractContainerMenu menu;
	private final List<Hit> hits = new ArrayList<>();
	private OutfitBar bar;
	/** The card slides from tile to tile; NaN until it is first drawn. */
	private float cardX = Float.NaN;
	private float viewScale = 1f;
	private float viewCx;
	private float viewCy;
	private float viewLift;
	private boolean closingMenu;
	private boolean attaching;
	private boolean handingOff;
	private long lastNs = System.nanoTime();
	private float dt = 0.016f;
	private float appear;
	private ItemStack tooltip = ItemStack.EMPTY;
	private WardrobeMenus.Snapshot snapshot = WardrobeMenus.Snapshot.empty();
	private float yaw = -22f;
	private boolean rotating;
	private int focusIndex = -1;

	public WardrobeScreen(AbstractContainerScreen<?> vanilla) {
		super(vanilla.getTitle());
		this.vanilla = vanilla;
		this.menu = vanilla.getMenu();
	}

	private WardrobeScreen(WardrobeMenus.Snapshot cached) {
		super(Component.literal(cached.title().isBlank() ? "Armor Sets" : cached.title()));
		this.vanilla = null;
		this.menu = null;
		this.snapshot = cached;
	}

	public static Screen wrap(Screen screen) {
		if (screen instanceof WardrobeScreen || screen instanceof LoadoutsScreen) {
			return screen;
		}
		// A resend to drop (after a swap): close it as the packet arrives, also with the custom
		// menu off, never later at tick end.
		if (screen instanceof AbstractContainerScreen<?> resent && !skipCustomThisOpen
			&& WardrobeMenus.matches(resent.getMenu(), resent.getTitle()) && shouldDiscardIncoming()) {
			return discardIncoming(resent);
		}
		if (!(screen instanceof AbstractContainerScreen<?> chest)
			|| !WardrobeMenus.enabled()
			|| !WardrobeMenus.matches(chest.getMenu(), chest.getTitle())) {
			return screen;
		}
		if (skipCustomThisOpen) {
			return screen;
		}
		if (shouldDiscardIncoming()) {
			return discardIncoming(chest);
		}
		Minecraft client = Minecraft.getInstance();
		if (client.gui.screen() instanceof WardrobeScreen existing) {
			existing.attach(chest);
			return existing;
		}
		return new WardrobeScreen(chest);
	}

	public static boolean hasCache() {
		return cache.hasSets();
	}

	public static WardrobeScreen fromCache() {
		allowReopen();
		return new WardrobeScreen(cache.copy());
	}

	public static void allowReopen() {
		suppressUntil = 0L;
		cancelIncoming = false;
		skipCustomThisOpen = false;
	}

	public static void resetPending() {
		QUEUE.clear();
		silentFlush = false;
		cancelIncoming = false;
		suppressUntil = 0L;
		skipCustomThisOpen = false;
	}

	public static void tickSwap(Minecraft client) {
		if (client == null) {
			return;
		}
		if (skipCustomThisOpen) {
			if (client.gui.screen() instanceof WardrobeScreen wardrobe) {
				wardrobe.followServer();
				return;
			}
			boolean vanillaChest = client.gui.screen() instanceof AbstractContainerScreen<?> chest
				&& WardrobeMenus.matches(chest.getMenu(), chest.getTitle());
			if (!vanillaChest) {
				skipCustomThisOpen = false;
			}
			return;
		}
		if (shouldDiscardIncoming()
			&& client.gui.screen() instanceof AbstractContainerScreen<?> chest
			&& WardrobeMenus.matches(chest.getMenu(), chest.getTitle())) {
			discardIncoming(chest);
			client.gui.setScreen(null);
			return;
		}
		if (client.gui.screen() instanceof WardrobeScreen wardrobe) {
			wardrobe.followServer();
			return;
		}
		if (client.gui.screen() instanceof LoadoutsScreen || !WardrobeMenus.enabled() || shouldDiscardIncoming()) {
			return;
		}
		if (client.gui.screen() instanceof AbstractContainerScreen<?> chest
			&& WardrobeMenus.matches(chest.getMenu(), chest.getTitle())) {
			client.gui.setScreen(new WardrobeScreen(chest));
		}
	}

	/**
	 * The title of the page that's open now. This screen can start from the cache or stay up
	 * through a page turn, so the title it was made with can name another page.
	 */
	@Override
	public Component getTitle() {
		return vanilla != null ? vanilla.getTitle() : super.getTitle();
	}

	private void attach(AbstractContainerScreen<?> chest) {
		attaching = true;
		AbstractContainerScreen<?> prior = this.vanilla;
		this.vanilla = chest;
		this.menu = chest.getMenu();
		if (prior != null && prior != chest) {
			prior.removed();
		}
	}

	private void followServer() {
		if (minecraft == null || minecraft.player == null || vanilla == null || menu == null) {
			return;
		}
		if (minecraft.player.containerMenu == menu) {
			return;
		}
		if (minecraft.player.containerMenu == minecraft.player.inventoryMenu) {
			closingMenu = true;
			rememberCache();
			suppressReopen();
			minecraft.gui.setScreen(null);
		}
	}

	@Override
	protected void init() {
		super.init();
		Theme.refresh();
		if (vanilla != null) {
			vanilla.init(width, height);
		}
		if (menu != null) {
			snapshot = WardrobeMenus.read(menu, vanilla != null ? vanilla.getTitle() : getTitle());
			rememberCache();
		}
		if (attaching) {
			attaching = false;
			flushQueue();
			return;
		}
		appear = StrayConfig.get().loadoutsOpenAnim ? 0.08f : 1f;
	}

	@Override
	public void resize(int width, int height) {
		super.resize(width, height);
		if (vanilla != null) {
			vanilla.resize(width, height);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean isInGameUi() {
		return true;
	}

	/** Only the dim behind the bar: the world stays sharp. */
	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		tickAnim();
		hits.clear();
		tooltip = ItemStack.EMPTY;
		if (menu != null) {
			snapshot = WardrobeMenus.read(menu, vanilla != null ? vanilla.getTitle() : getTitle());
		}
		Font font = minecraft.font;
		layout();

		GuiDraw.fill(graphics, 0, 0, width, height, Anim.fade(0x8C000000, appear));

		// Slides up from the edge of the screen when Open animation is on.
		viewLift = (1f - appear) * 30f;
		viewCx = bar.x + bar.w * 0.5f;
		viewCy = bar.y + bar.height * 0.5f;
		int localMx = Math.round(localX(mouseX));
		int localMy = Math.round(localY(mouseY));

		graphics.pose().pushMatrix();
		graphics.pose().translate(viewCx, viewCy + viewLift);
		graphics.pose().scale(viewScale, viewScale);
		graphics.pose().translate(-viewCx, -viewCy);

		drawBar(graphics, font, localMx, localMy);
		drawCard(graphics, font, localMx, localMy);

		graphics.pose().popMatrix();

		if (!tooltip.isEmpty()) {
			graphics.setTooltipForNextFrame(font, tooltip, mouseX, mouseY);
		}
	}

	static String pageLabel(String page, String title) {
		String src = page == null || page.isBlank() ? (title == null ? "" : title) : page;
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)\\s*/\\s*(\\d+)").matcher(src);
		return m.find() ? m.group(1) + " / " + m.group(2) : "";
	}

	private int tiles() {
		return Math.max(1, Math.min(9, snapshot.sets().size()));
	}

	/** The set the card shows: the last one hovered, else the one you wear. -1 when there is none. */
	private int shownIndex() {
		List<WardrobeMenus.ArmorSet> sets = snapshot.sets();
		if (focusIndex >= 0 && focusIndex < tiles() && focusIndex < sets.size() && !sets.get(focusIndex).locked()) {
			return focusIndex;
		}
		for (int i = 0; i < sets.size() && i < tiles(); i++) {
			if (sets.get(i).selected()) {
				return i;
			}
		}
		return -1;
	}

	private void drawBar(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		bar.draw(graphics, font, "Wardrobe", WardrobeScreen.pageLabel(snapshot.page(), snapshot.title()));
		float[][] buttons = bar.buttons();
		float[] v = buttons[0];
		float[] c = buttons[1];
		OutfitBar.button(graphics, font, v, "Vanilla", GuiDraw.hovered(mouseX, mouseY, v[0], v[1], v[2], v[3]));
		OutfitBar.button(graphics, font, c, "Close", GuiDraw.hovered(mouseX, mouseY, c[0], c[1], c[2], c[3]));
		hits.add(new Hit(v[0], v[1], v[2], v[3], -1, false, false, true));
		hits.add(new Hit(c[0], c[1], c[2], c[3], snapshot.close() == null ? -2 : snapshot.close().slot(), false, snapshot.close() == null));
		arrow(graphics, font, bar.prevX(), bar.tileY(0), false, snapshot.prev(), mouseX, mouseY);
		arrow(graphics, font, bar.nextX(), bar.tileY(0), true, snapshot.next(), mouseX, mouseY);
		List<WardrobeMenus.ArmorSet> sets = snapshot.sets();
		for (int i = 0; i < tiles(); i++) {
			WardrobeMenus.ArmorSet set = i < sets.size() ? sets.get(i) : null;
			float x = bar.tileX(i);
			float y = bar.tileY(i);
			boolean locked = set == null || set.locked();
			boolean armor = !locked && set.hasArmor();
			boolean hover = armor && GuiDraw.hovered(mouseX, mouseY, x, y, bar.tileW, OutfitBar.TILE_H);
			if (hover) {
				focusIndex = i;
			}
			bar.tile(graphics, font, x, y, MenuSlotBinds.keyName(i), locked ? "Locked" : setName(set, i + 1), !locked && set.selected(), hover, !armor);
			if (armor) {
				ItemStack[] pieces = {set.helmet(), set.chest(), set.legs(), set.boots()};
				float icon = 13f;
				float px = x + (bar.tileW - icon * 4) * 0.5f;
				for (int k = 0; k < 4; k++) {
					drawItem(graphics, pieces[k], px + k * icon, y + 15, icon / 16f);
				}
			}
			hits.add(new Hit(x, y, bar.tileW, OutfitBar.TILE_H, armor ? set.slot() : -1, false, false));
		}
	}

	/** Moves the card towards its place over a tile. */
	private float slideCard(float cardW, int index) {
		float want = bar.cardX(cardW, index);
		cardX = Float.isNaN(cardX) ? want : cardX + (want - cardX) * (1f - (float) Math.exp(-22f * dt));
		if (Math.abs(want - cardX) < 0.3f) {
			cardX = want;
		}
		return cardX;
	}

	private void drawCard(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		int index = shownIndex();
		if (index < 0) {
			return;
		}
		WardrobeMenus.ArmorSet set = snapshot.sets().get(index);
		float w = 262f;
		float h = OutfitBar.CARD_H;
		float x = slideCard(w, index);
		float y = bar.y;
		StageUi.dock(graphics, x, y, w, h);
		hits.add(new Hit(x, y, w, h, -1, false, false));

		float modelW = 84f;
		PlayerPreview.View view = new PlayerPreview.View(viewScale, viewCx, viewCy, viewLift);
		StageUi.floor(graphics, x + 6 + modelW * 0.5f, PlayerPreview.equippedFeet(y - 14, h + 24, 60f), 34);
		PlayerPreview.drawEquipped(graphics, x + 6, y - 14, modelW, h + 24, yaw, 0f, view, new PlayerPreview.Gear(set.helmet(), set.chest(), set.legs(), set.boots()), 60f);
		hits.add(new Hit(x + 6, y, modelW, h, -1, true, false));

		float tx = x + modelW + 14;
		float maxW = x + w - 10 - tx;
		float ty = y + 14;
		StageUi.title(graphics, font, Component.literal(OutfitBar.clip(font, setName(set, index + 1), maxW * 0.62f)), tx, ty, maxW);
		ty += 17;
		if (set.selected()) {
			GuiDraw.menu(graphics, font, "Worn, click to take off", tx, ty, SignatureLook.accent());
		} else {
			GuiDraw.menu(graphics, font, "Click to wear", tx, ty, SignatureLook.SOFT);
		}
		ty += 14;
		for (ItemStack stack : new ItemStack[] {set.helmet(), set.chest(), set.legs(), set.boots()}) {
			if (stack == null || stack.isEmpty()) {
				continue;
			}
			float rowH = 20f;
			boolean hover = GuiDraw.hovered(mouseX, mouseY, tx, ty, maxW, rowH);
			if (hover) {
				GuiDraw.roundedFine(graphics, tx - 3, ty, maxW + 6, rowH, SignatureLook.CONTROL_R, SignatureLook.PICKED);
				tooltip = stack;
			}
			drawItem(graphics, stack, tx, ty + 3, 0.875f);
			fitted(graphics, font, stack.getHoverName(), tx + 18, ty + 6f, maxW - 18);
			ty += rowH + 1;
		}
	}

	/** A name in its own colours, cut off where the card ends. */
	static void fitted(GuiGraphicsExtractor graphics, Font font, Component name, float x, float y, float maxW) {
		// Full size if it fits, a little smaller if that makes it fit, else cut off.
		float scale = Math.max(0.85f, Math.min(1f, maxW / Math.max(1f, font.width(name))));
		Component shown = name;
		if (font.width(name) * scale > maxW + 0.5f) {
			net.minecraft.network.chat.MutableComponent cut = Component.empty();
			for (net.minecraft.network.chat.FormattedText part : List.of(font.substrByWidth(name, Math.round(maxW / scale) - font.width("…")))) {
				part.visit((style, text) -> {
					cut.append(Component.literal(text).withStyle(style));
					return java.util.Optional.empty();
				}, net.minecraft.network.chat.Style.EMPTY);
			}
			shown = cut.append("…");
		}
		GuiDraw.text(graphics, font, shown, x, y, scale, StageUi.TEXT, false);
	}

	private static String setName(WardrobeMenus.ArmorSet set, int number) {
		if (set.name() != null && !set.name().isBlank()
			&& !set.name().matches("(?i)^\\s*(slot|set)\\s*\\d+\\b.*")) {
			return set.name();
		}
		// The chestplate names the set best; helmets are often from somewhere else.
		for (ItemStack stack : new ItemStack[] {set.chest(), set.legs(), set.boots(), set.helmet()}) {
			if (stack != null && !stack.isEmpty()) {
				String name = OutfitBar.armorName(stack);
				if (!name.isBlank()) {
					return name;
				}
			}
		}
		return set.hasArmor() ? "Set " + number : "Empty";
	}

	private void arrow(GuiGraphicsExtractor graphics, Font font, float x, float y, boolean next, WardrobeMenus.Piece piece, int mouseX, int mouseY) {
		boolean live = piece != null;
		bar.arrow(graphics, font, x, y, next, live, live && GuiDraw.hovered(mouseX, mouseY, x, y, OutfitBar.ARROW, bar.tilesH));
		if (live) {
			hits.add(new Hit(x, y, OutfitBar.ARROW, bar.tilesH, piece.slot(), false, false));
		}
	}

	private void showVanillaMenu() {
		skipCustomThisOpen = true;
		if (vanilla == null || minecraft == null) {
			return;
		}
		handingOff = true;
		minecraft.gui.setScreen(vanilla);
	}

	private void drawItem(GuiGraphicsExtractor graphics, ItemStack stack, float x, float y, float scale) {
		if (stack == null || stack.isEmpty()) {
			return;
		}
		LocalPlayer player = minecraft.player;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		if (scale != 1f) {
			graphics.pose().scale(scale, scale);
		}
		if (player == null) {
			graphics.item(stack, 0, 0);
		} else {
			graphics.item(player, stack, 0, 0, 1);
		}
		graphics.pose().popMatrix();
	}

	private void layout() {
		bar = new OutfitBar(tiles(), 9, 56f, width, height);
		viewScale = bar.scale;
	}

	private void tickAnim() {
		long now = System.nanoTime();
		dt = Mth.clamp((now - lastNs) / 1_000_000_000f, 0.008f, 0.05f);
		lastNs = now;
		if (StrayConfig.get().loadoutsOpenAnim) {
			if (Math.abs(1f - appear) < 0.003f) {
				appear = 1f;
			} else {
				appear += (1f - appear) * (1f - (float) Math.exp(-14f * dt));
			}
		} else {
			appear = 1f;
		}
	}

	private float localX(double mx) {
		return (float) ((mx - viewCx) / viewScale + viewCx);
	}

	private float localY(double my) {
		return (float) ((my - viewCy - viewLift) / viewScale + viewCy);
	}

	private void clickSlot(int slot, int button) {
		if (slot == -2) {
			onClose();
			return;
		}
		if (slot < 0) {
			return;
		}
		if (!attached()) {
			QUEUE.add(new QueuedClick(slot, button));
			return;
		}
		sendClick(vanilla, menu, slot, button);
	}

	private boolean attached() {
		return vanilla != null
			&& menu != null
			&& minecraft != null
			&& minecraft.player != null
			&& minecraft.player.containerMenu == menu;
	}

	private void flushQueue() {
		if (!attached() || QUEUE.isEmpty()) {
			return;
		}
		List<QueuedClick> pending = new ArrayList<>(QUEUE);
		QUEUE.clear();
		for (QueuedClick click : pending) {
			sendClick(vanilla, menu, click.slot, click.button);
		}
	}

	private static void flushAgainst(AbstractContainerScreen<?> chest) {
		if (chest == null || QUEUE.isEmpty()) {
			QUEUE.clear();
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.getWindow() != null) {
			chest.init(client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
		}
		AbstractContainerMenu target = chest.getMenu();
		List<QueuedClick> pending = new ArrayList<>(QUEUE);
		QUEUE.clear();
		for (QueuedClick click : pending) {
			sendClick(chest, target, click.slot, click.button);
		}
	}

	private static void sendClick(AbstractContainerScreen<?> screen, AbstractContainerMenu target, int slot, int button) {
		if (screen == null || target == null || !target.isValidSlotIndex(slot)) {
			return;
		}
		Slot clicked = target.getSlot(slot);
		((AbstractContainerScreenInvoker) screen).stray$slotClicked(clicked, slot, button, ContainerInput.PICKUP);
	}

	private static void closeIncoming(AbstractContainerScreen<?> chest) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null && chest != null && client.player.containerMenu == chest.getMenu()) {
			client.player.closeContainer();
		}
	}

	private static boolean shouldDiscardIncoming() {
		long now = System.nanoTime();
		if (now >= suppressUntil) {
			cancelIncoming = false;
		}
		return silentFlush || cancelIncoming || now < suppressUntil;
	}

	private static void suppressReopen() {
		suppressUntil = System.nanoTime() + SUPPRESS_NS;
	}

	/**
	 * Another feature just clicked a set in this menu and closed it (Auto rag / Auto crit):
	 * drop Hypixel's late resend of the menu for a while, the same way picking one here does.
	 */
	public static void blockReopen() {
		suppressReopen();
	}

	private static Screen discardIncoming(AbstractContainerScreen<?> chest) {
		if (silentFlush) {
			silentFlush = false;
			flushAgainst(chest);
		}
		closeIncoming(chest);
		suppressReopen();
		return null;
	}

	private void rememberCache() {
		if (vanilla != null && !WardrobeMenus.matches(menu, vanilla.getTitle())) {
			return;
		}
		if (snapshot != null && snapshot.hasSets() && WardrobeMenus.matches(snapshot.title())) {
			cache = snapshot.copy();
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		double lx = localX(event.x());
		double ly = localY(event.y());
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit hit = hits.get(i);
			if (!hit.contains(lx, ly)) {
				continue;
			}
			if (hit.close) {
				if (MouseButtons.left(event)) {
					onClose();
				}
				return true;
			}
			if (hit.vanillaMenu) {
				if (MouseButtons.left(event)) {
					showVanillaMenu();
				}
				return true;
			}
			if (hit.rotate) {
				rotating = MouseButtons.left(event);
				return true;
			}
			if (hit.slot >= 0 && (MouseButtons.left(event) || MouseButtons.right(event))) {
				clickSlot(hit.slot, MouseButtons.containerButton(event));
				return true;
			}
			return true;
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (rotating) {
			yaw -= (float) dx / viewScale * 1.4f;
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		rotating = false;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (minecraft != null && (minecraft.options.keyInventory.matches(event) || StrayClient.wardrobeKey(event))) {
			onClose();
			return true;
		}
		int index = MenuSlotBinds.index(event.key());
		if (index >= 0) {
			equipAndClose(index);
			return true;
		}
		return super.keyPressed(event);
	}

	private void equipAndClose(int index) {
		if (menu != null) {
			snapshot = WardrobeMenus.read(menu, vanilla != null ? vanilla.getTitle() : getTitle());
		}
		List<WardrobeMenus.ArmorSet> sets = snapshot.sets();
		if (index < 0 || index >= sets.size()) {
			return;
		}
		WardrobeMenus.ArmorSet set = sets.get(index);
		if (set == null || set.slot() < 0 || set.locked()) {
			return;
		}
		queueClickAndClose(set.slot());
	}

	private void queueClickAndClose(int slot) {
		if (slot < 0) {
			return;
		}
		QUEUE.add(new QueuedClick(slot, 0));
		silentFlush = true;
		suppressReopen();
		rememberCache();
		if (vanilla != null && minecraft != null) {
			handingOff = true;
			minecraft.gui.setScreen(vanilla);
			return;
		}
		super.onClose();
	}

	@Override
	public void onClose() {
		if (closingMenu) {
			super.onClose();
			return;
		}
		rememberCache();
		suppressReopen();
		if (vanilla == null || menu == null) {
			if (!QUEUE.isEmpty()) {
				silentFlush = true;
			} else {
				cancelIncoming = true;
			}
			super.onClose();
			return;
		}
		if (minecraft != null && minecraft.player != null && minecraft.player.containerMenu == menu) {
			closingMenu = true;
			minecraft.player.closeContainer();
			super.onClose();
			return;
		}
		super.onClose();
	}

	@Override
	public void removed() {
		if (attaching || handingOff) {
			return;
		}
		rememberCache();
		if (vanilla != null && !closingMenu) {
			vanilla.removed();
		}
	}

	private record QueuedClick(int slot, int button) {
	}

	private static final class Hit {
		final float x, y, w, h;
		final int slot;
		final boolean rotate;
		final boolean close;
		final boolean vanillaMenu;

		Hit(float x, float y, float w, float h, int slot, boolean rotate, boolean close) {
			this(x, y, w, h, slot, rotate, close, false);
		}

		Hit(float x, float y, float w, float h, int slot, boolean rotate, boolean close, boolean vanillaMenu) {
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
			this.slot = slot;
			this.rotate = rotate;
			this.close = close;
			this.vanillaMenu = vanillaMenu;
		}

		boolean contains(double mx, double my) {
			return mx >= x && mx <= x + w && my >= y && my <= y + h;
		}
	}
}
