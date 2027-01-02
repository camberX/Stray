package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.mixin.AbstractContainerScreenInvoker;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.PlayerPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the loadouts and wardrobe menus share: the bar of slot tiles with the player's card over it
 * ({@link OutfitBar}), and passing clicks on to the real chest, which stays open behind it.
 */
abstract class LoadoutsScreenBase extends Screen {
	private static final float MODEL_W = 84f;
	private static final Pattern PAGE = Pattern.compile("(\\d+)\\s*/\\s*(\\d+)");

	/** What a click on a {@link Hit} does; its value is the chest slot. */
	protected enum Action { NONE, SLOT, ROTATE, VANILLA, CLOSE }

	private final MenuGate gate;
	private final int maxTiles;
	private final int perRow;
	private final float tileW;
	protected AbstractContainerScreen<?> vanilla;
	protected AbstractContainerMenu menu;
	private final List<Hit> hits = new ArrayList<>();

	/** This frame's drawing state; the mouse is in the bar's coordinates. */
	protected GuiGraphicsExtractor graphics;
	private int mouseX;
	private int mouseY;
	protected ItemStack tooltip = ItemStack.EMPTY;
	protected OutfitBar bar;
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
	private float dt;
	private float appear;
	private float yaw = -22f;
	private boolean rotating;

	/** {@code vanilla} is null for a screen that starts from the cache; at most {@code maxTiles} tiles {@code tileW} wide. */
	protected LoadoutsScreenBase(MenuGate gate, Component title, AbstractContainerScreen<?> vanilla, int maxTiles, int perRow, float tileW) {
		super(title);
		this.gate = gate;
		this.vanilla = vanilla;
		this.menu = vanilla == null ? null : vanilla.getMenu();
		this.maxTiles = maxTiles;
		this.perRow = perRow;
		this.tileW = tileW;
	}

	// ------------------------------------------------------------------ subclass hooks

	/** Reads what the open menu, if there is one, shows now. Runs every frame. */
	protected abstract void adoptMenu();

	/** {@link #adoptMenu} for a screen that just opened or got another chest. */
	protected void openMenu() {
		adoptMenu();
	}

	/** Equips the loadout a keybind asked for before the menu was there. */
	protected void tryPendingEquip() {
	}

	/** Keeps the current contents for the next time the menu opens, if they are any good. */
	protected abstract void storeCache();

	/** How many entries there are on this page. */
	protected abstract int count();

	/** Draws the bar and the card. */
	protected abstract void drawMenu();

	/** One tile at ({@code x}, {@code y}). */
	protected abstract void drawTile(int index, float x, float y, boolean hover);

	/** Where a tooltip goes with the mouse at {@code mouseY}. */
	protected int tooltipY(int mouseY) {
		return mouseY;
	}

	/** The key of slot {@code index} was pressed. */
	protected abstract void equip(int index);

	/** Whether the key that opens this menu was pressed. */
	protected abstract boolean menuKey(KeyEvent event);

	/** A left click on a chest slot, before it is sent. */
	protected void markSelected(int slot) {
	}

	// ------------------------------------------------------------------ screen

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
		AbstractContainerScreen<?> prior = vanilla;
		vanilla = chest;
		menu = chest.getMenu();
		if (prior != null && prior != chest) {
			prior.removed();
		}
	}

	private void followServer() {
		LocalPlayer player = minecraft.player;
		if (player != null && vanilla != null && player.containerMenu != menu && player.containerMenu == player.inventoryMenu) {
			closingMenu = true;
			rememberCache();
			gate.suppressReopen();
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
		openMenu();
		if (attaching) {
			attaching = false;
			if (attached()) {
				gate.flush(vanilla);
			}
		} else {
			appear = StrayConfig.get().loadoutsOpenAnim ? 0.08f : 1f;
		}
		tryPendingEquip();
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
		adoptMenu();
		bar = new OutfitBar(tiles(), perRow, tileW, width, height);

		GuiDraw.fill(graphics, 0, 0, width, height, Anim.fade(0x8C000000, appear));

		viewScale = bar.scale;
		viewCx = bar.x + bar.w * 0.5f;
		viewCy = bar.y + bar.height * 0.5f;
		// Slides up from the edge of the screen when Open animation is on.
		viewLift = (1f - appear) * 30f;
		this.graphics = graphics;
		this.mouseX = Math.round(localX(mouseX));
		this.mouseY = Math.round(localY(mouseY));

		graphics.pose().pushMatrix();
		graphics.pose().translate(viewCx, viewCy + viewLift);
		graphics.pose().scale(viewScale, viewScale);
		graphics.pose().translate(-viewCx, -viewCy);

		drawMenu();

		graphics.pose().popMatrix();

		if (!tooltip.isEmpty()) {
			graphics.setTooltipForNextFrame(font, tooltip, mouseX, tooltipY(mouseY));
		}
	}

	protected int tiles() {
		return Math.max(1, Math.min(maxTiles, count()));
	}

	private void tickAnim() {
		long now = System.nanoTime();
		dt = Mth.clamp((now - lastNs) / 1_000_000_000f, 0.008f, 0.05f);
		lastNs = now;
		if (!StrayConfig.get().loadoutsOpenAnim || Math.abs(1f - appear) < 0.003f) {
			appear = 1f;
		} else {
			appear += (1f - appear) * (1f - (float) Math.exp(-14f * dt));
		}
	}

	private float localX(double mx) {
		return (float) ((mx - viewCx) / viewScale + viewCx);
	}

	private float localY(double my) {
		return (float) ((my - viewCy - viewLift) / viewScale + viewCy);
	}

	// ------------------------------------------------------------------ components

	static String pageLabel(String page, String title) {
		Matcher pages = PAGE.matcher(page.isBlank() ? title : page);
		return pages.find() ? pages.group(1) + " / " + pages.group(2) : "";
	}

	/** The bar with its tiles; the slots of the arrows and the close button are -1 when the chest has none. */
	protected void drawBar(String name, String page, String title, int prev, int next, int close) {
		bar.draw(graphics, font, name, pageLabel(page, title));
		float[][] buttons = bar.buttons();
		button(buttons[0], "Vanilla", Action.VANILLA, -1);
		button(buttons[1], "Close", close < 0 ? Action.CLOSE : Action.SLOT, close);
		arrow(bar.prevX(), false, prev);
		arrow(bar.nextX(), true, next);
		for (int i = 0; i < tiles(); i++) {
			float x = bar.tileX(i);
			float y = bar.tileY(i);
			drawTile(i, x, y, hovered(x, y, bar.tileW, OutfitBar.TILE_H));
		}
	}

	private void button(float[] box, String label, Action action, int value) {
		OutfitBar.button(graphics, font, box, label, hovered(box[0], box[1], box[2], box[3]));
		hit(box[0], box[1], box[2], box[3], action, value);
	}

	private void arrow(float x, boolean next, int slot) {
		float y = bar.tileY(0);
		boolean live = slot >= 0;
		bar.arrow(graphics, font, x, y, next, live, live && hovered(x, y, OutfitBar.ARROW, bar.tilesH));
		if (live) {
			hit(x, y, OutfitBar.ARROW, bar.tilesH, Action.SLOT, slot);
		}
	}

	/** The card over tile {@code index} with the player model you can turn and the entry's name; returns where its text starts. */
	protected float card(float w, int index, String name, PlayerPreview.Gear gear) {
		float want = bar.cardX(w, index);
		cardX = Float.isNaN(cardX) ? want : cardX + (want - cardX) * (1f - (float) Math.exp(-22f * dt));
		if (Math.abs(want - cardX) < 0.3f) {
			cardX = want;
		}
		float x = cardX;
		float y = bar.y;
		float h = OutfitBar.CARD_H;
		StageUi.dock(graphics, x, y, w, h);
		hit(x, y, w, h, Action.NONE, -1);
		PlayerPreview.View view = new PlayerPreview.View(viewScale, viewCx, viewCy, viewLift);
		StageUi.floor(graphics, x + 6 + MODEL_W * 0.5f, PlayerPreview.equippedFeet(y - 14, h + 24, 60f), 34);
		PlayerPreview.drawEquipped(graphics, x + 6, y - 14, MODEL_W, h + 24, yaw, 0f, view, gear, 60f);
		hit(x + 6, y, MODEL_W, h, Action.ROTATE, -1);
		float tx = x + MODEL_W + 14;
		float maxW = cardRoom(w);
		StageUi.title(graphics, font, Component.literal(OutfitBar.clip(font, name, maxW * 0.62f)), tx, y + 14, maxW);
		return tx;
	}

	/** The text's width on a card {@code w} wide. */
	protected static float cardRoom(float w) {
		return w - 10 - (MODEL_W + 14);
	}

	/** A name in its own colours, cut off where the card ends. */
	protected void fitted(Component name, float x, float y, float maxW) {
		// Full size if it fits, a little smaller if that makes it fit, else cut off.
		float scale = Math.max(0.85f, Math.min(1f, maxW / Math.max(1f, font.width(name))));
		Component shown = name;
		if (font.width(name) * scale > maxW + 0.5f) {
			MutableComponent cut = Component.empty();
			font.substrByWidth(name, Math.round(maxW / scale) - font.width("…")).visit((style, text) -> {
				cut.append(Component.literal(text).withStyle(style));
				return Optional.empty();
			}, Style.EMPTY);
			shown = cut.append("…");
		}
		GuiDraw.text(graphics, font, shown, x, y, scale, StageUi.TEXT, false);
	}

	protected void drawItem(ItemStack stack, float x, float y, float scale) {
		if (stack.isEmpty()) {
			return;
		}
		LocalPlayer player = minecraft.player;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		if (player == null) {
			graphics.item(stack, 0, 0);
		} else {
			graphics.item(player, stack, 0, 0, 1);
		}
		graphics.pose().popMatrix();
	}

	protected boolean hovered(float x, float y, float w, float h) {
		return GuiDraw.hovered(mouseX, mouseY, x, y, w, h);
	}

	protected void hit(float x, float y, float w, float h, Action action, int value) {
		hits.add(new Hit(x, y, w, h, action, value));
	}

	// ------------------------------------------------------------------ clicks and keys

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		double lx = localX(event.x());
		double ly = localY(event.y());
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit hit = hits.get(i);
			if (GuiDraw.hovered(lx, ly, hit.x, hit.y, hit.w, hit.h)) {
				click(hit, event);
				break;
			}
		}
		return true;
	}

	private void click(Hit hit, MouseButtonEvent event) {
		boolean left = MouseButtons.left(event);
		if (hit.action == Action.ROTATE) {
			rotating = left;
		} else if (hit.action == Action.SLOT && MouseButtons.right(event)) {
			clickSlot(hit.value, event);
		} else if (left) {
			switch (hit.action) {
				case CLOSE -> onClose();
				case VANILLA -> showVanillaMenu();
				case SLOT -> {
					markSelected(hit.value);
					clickSlot(hit.value, event);
				}
				default -> {
				}
			}
		}
	}

	private void clickSlot(int slot, MouseButtonEvent event) {
		QueuedClick click = new QueuedClick(slot, MouseButtons.containerButton(event));
		if (attached()) {
			click.send(vanilla);
		} else {
			gate.queue.add(click);
		}
	}

	private void showVanillaMenu() {
		gate.skipCustomThisOpen = true;
		if (vanilla != null) {
			handingOff = true;
			minecraft.gui.setScreen(vanilla);
		}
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
		if (minecraft.options.keyInventory.matches(event) || menuKey(event)) {
			onClose();
			return true;
		}
		int index = MenuSlotBinds.index(event.key());
		if (index >= 0) {
			equip(index);
			return true;
		}
		return super.keyPressed(event);
	}

	// ------------------------------------------------------------------ the chest behind it

	private boolean attached() {
		return vanilla != null && minecraft.player != null && minecraft.player.containerMenu == menu;
	}

	protected void rememberCache() {
		if (vanilla == null || gate.chest(vanilla) != null) {
			storeCache();
		}
	}

	protected void queueClickAndClose(int slot) {
		gate.queue.add(new QueuedClick(slot, 0));
		gate.silentFlush = true;
		gate.suppressReopen();
		rememberCache();
		if (vanilla != null) {
			handingOff = true;
			minecraft.gui.setScreen(vanilla);
			return;
		}
		super.onClose();
	}

	@Override
	public void onClose() {
		if (!closingMenu) {
			rememberCache();
			gate.suppressReopen();
			if (attached()) {
				closingMenu = true;
				minecraft.player.closeContainer();
			} else if (vanilla == null && !gate.queue.isEmpty()) {
				gate.silentFlush = true;
			}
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

	protected record QueuedClick(int slot, int button) {
		void send(AbstractContainerScreen<?> chest) {
			AbstractContainerMenu target = chest.getMenu();
			if (target.isValidSlotIndex(slot)) {
				((AbstractContainerScreenInvoker) chest).stray$slotClicked(target.getSlot(slot), slot, button, ContainerInput.PICKUP);
			}
		}
	}

	private record Hit(float x, float y, float w, float h, Action action, int value) {
	}

	/** What one of the menus keeps between its screens: clicks for a chest that isn't there yet, and what to do with the next chest. */
	protected static final class MenuGate {
		private static final long SUPPRESS_NS = 3_000_000_000L;
		private final BooleanSupplier enabled;
		private final BiPredicate<AbstractContainerMenu, Component> matches;
		private final Function<AbstractContainerScreen<?>, LoadoutsScreenBase> open;
		private final List<QueuedClick> queue = new ArrayList<>();
		private boolean silentFlush;
		private long suppressUntil;
		boolean skipCustomThisOpen;
		/** A keybind swap is running that never shows the menu (loadouts only). */
		boolean silentSwap;
		/** How many resent menus were dropped so far. */
		int dropped;

		MenuGate(
			BooleanSupplier enabled,
			BiPredicate<AbstractContainerMenu, Component> matches,
			Function<AbstractContainerScreen<?>, LoadoutsScreenBase> open
		) {
			this.enabled = enabled;
			this.matches = matches;
			this.open = open;
		}

		/** {@code screen} when it is this menu's chest, else null. */
		AbstractContainerScreen<?> chest(Screen screen) {
			return screen instanceof AbstractContainerScreen<?> chest && matches.test(chest.getMenu(), chest.getTitle()) ? chest : null;
		}

		private LoadoutsScreenBase opened(Minecraft client) {
			return client.gui.screen() instanceof LoadoutsScreenBase screen && screen.gate == this ? screen : null;
		}

		Screen wrap(Screen screen) {
			AbstractContainerScreen<?> chest = skipCustomThisOpen || silentSwap ? null : chest(screen);
			if (chest == null) {
				return screen;
			}
			// A resend to drop (after a swap): close it as the packet arrives, also with the custom
			// menu off, never later at tick end.
			if (shouldDiscardIncoming()) {
				discardIncoming(chest);
				return null;
			}
			if (!enabled.getAsBoolean()) {
				return screen;
			}
			LoadoutsScreenBase existing = opened(Minecraft.getInstance());
			if (existing != null) {
				existing.attach(chest);
				return existing;
			}
			return open.apply(chest);
		}

		void tick(Minecraft client) {
			LoadoutsScreenBase existing = opened(client);
			if (existing != null) {
				existing.followServer();
				return;
			}
			if (skipCustomThisOpen || silentSwap) {
				if (!silentSwap && chest(client.gui.screen()) == null) {
					skipCustomThisOpen = false;
				}
				return;
			}
			boolean discard = shouldDiscardIncoming();
			AbstractContainerScreen<?> chest = discard || enabled.getAsBoolean() ? chest(client.gui.screen()) : null;
			if (chest == null) {
				return;
			}
			if (discard) {
				discardIncoming(chest);
				client.gui.setScreen(null);
			} else {
				client.gui.setScreen(open.apply(chest));
			}
		}

		void allowReopen() {
			suppressUntil = 0L;
			skipCustomThisOpen = false;
		}

		void reset() {
			queue.clear();
			silentFlush = false;
			allowReopen();
			silentSwap = false;
		}

		void suppressReopen() {
			suppressUntil = System.nanoTime() + SUPPRESS_NS;
		}

		private boolean shouldDiscardIncoming() {
			return silentFlush || System.nanoTime() < suppressUntil;
		}

		private void discardIncoming(AbstractContainerScreen<?> chest) {
			dropped++;
			Minecraft client = Minecraft.getInstance();
			if (silentFlush) {
				silentFlush = false;
				if (!queue.isEmpty()) {
					chest.init(client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
					flush(chest);
				}
			}
			if (client.player != null && client.player.containerMenu == chest.getMenu()) {
				client.player.closeContainer();
			}
			suppressReopen();
		}

		private void flush(AbstractContainerScreen<?> chest) {
			List<QueuedClick> pending = new ArrayList<>(queue);
			queue.clear();
			for (QueuedClick click : pending) {
				click.send(chest);
			}
		}
	}
}
