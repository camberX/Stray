package dev.stray.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.item.ItemAppearance;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mixin.AbstractContainerScreenInvoker;
import dev.stray.client.render.GuiDraw;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Your pets menu as cards. Hypixel's menu stays open underneath: a click on a card or a button is
 * the same click on that item in it, one for one, and nothing is clicked by itself.
 */
public final class PetsScreen extends Screen {
	/** "Pets", "(1/3) Pets", "Pets (1/3)": not someone else's pets or a search. */
	private static final Pattern TITLE = Pattern.compile("(?:\\(\\d+/\\d+\\) )?Pets(?: \\(\\d+/\\d+\\))?");
	/** "⭐ [Lvl 200] [94✦] Golden Dragon". */
	private static final Pattern NAME = Pattern.compile("(⭐ ?)?\\[Lvl (\\d+)] (?:\\[[^]]*] )?(.+)");
	private static final Pattern PROGRESS = Pattern.compile("Progress to Level \\d+: ([\\d.]+)%");

	private static final int COLUMNS = 7;
	private static final float CARD_W = 66f;
	private static final float CARD_H = 72f;
	private static final float GAP = 4f;
	private static final float PAD = 10f;
	private static final float HEADER = 30f;
	private static final float FOOTER = 26f;
	private static final float HEAD = 32f;
	private static final float SEARCH_W = 116f;

	/** Hypixel's own menu was asked for: leave it alone until it closes. */
	private static boolean showVanilla;
	/** A page turn can close the menu for a moment: the next page then goes on from this one. */
	private static final long TURN_NS = 1_500_000_000L;
	private static PetsScreen turned;
	private static long turnedAt;

	private record Pet(int slot, ItemStack stack, String name, int level, boolean favorite, boolean active, float progress, int color) {
	}

	private record Button(int slot, ItemStack stack) {
	}

	private record Hit(float x, float y, float w, float h, Runnable left, int slot) {
	}

	private AbstractContainerScreen<?> vanilla;
	private AbstractContainerMenu menu;
	private boolean attaching;
	private boolean handingOff;
	private boolean closing;

	private final List<ItemStack> read = new ArrayList<>();
	private final List<Pet> pets = new ArrayList<>();
	private final List<Button> buttons = new ArrayList<>();
	private int prev = -1;
	private int next = -1;
	/** Only grows while the menu is open, so the arrows stay put on a short last page. */
	private int rows = 1;

	private final List<Hit> hits = new ArrayList<>();
	private String query = "";
	private boolean typing;
	private float scale = 1f;
	private float cx;
	private float cy;
	private ItemEntityRenderState spin;
	private ItemStack spinOf = ItemStack.EMPTY;

	private PetsScreen(AbstractContainerScreen<?> vanilla) {
		super(vanilla.getTitle());
		this.vanilla = vanilla;
		this.menu = vanilla.getMenu();
		if (turned != null && System.nanoTime() - turnedAt < TURN_NS) {
			rows = turned.rows;
			query = turned.query;
			typing = turned.typing;
		}
		turned = null;
	}

	// ------------------------------------------------------------------ in place of the chest

	public static Screen wrap(Screen screen) {
		if (!matches(screen) || showVanilla || !StrayConfig.get().petsMenu) {
			return screen;
		}
		AbstractContainerScreen<?> chest = (AbstractContainerScreen<?>) screen;
		if (Minecraft.getInstance().gui.screen() instanceof PetsScreen open) {
			open.attach(chest);
			return open;
		}
		return new PetsScreen(chest);
	}

	private static boolean matches(Screen screen) {
		return screen instanceof AbstractContainerScreen<?> chest
			&& SkyblockLocation.inSkyblock
			&& chest.getMenu().slots.size() > 36
			&& TITLE.matcher(OdinClicks.noControlCodes(chest.getTitle().getString()).trim()).matches();
	}

	public static void tick(Minecraft client) {
		if (showVanilla && !matches(client.gui.screen())) {
			showVanilla = false;
		}
		if (client.gui.screen() instanceof PetsScreen pets && client.player != null && client.player.containerMenu != pets.menu) {
			// The server closed it.
			pets.closing = true;
			client.gui.setScreen(null);
		}
	}

	/** Another page came: stay up and show that one. */
	private void attach(AbstractContainerScreen<?> chest) {
		attaching = true;
		AbstractContainerScreen<?> old = vanilla;
		vanilla = chest;
		menu = chest.getMenu();
		read.clear();
		if (old != chest) {
			old.removed();
		}
	}

	/** The open page's title: other features tell the menu by it. */
	@Override
	public Component getTitle() {
		return vanilla.getTitle();
	}

	@Override
	protected void init() {
		super.init();
		Theme.refresh();
		vanilla.init(width, height);
		attaching = false;
	}

	@Override
	public void resize(int width, int height) {
		super.resize(width, height);
		vanilla.resize(width, height);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean isInGameUi() {
		return true;
	}

	@Override
	public void onClose() {
		if (!closing && minecraft.player != null && minecraft.player.containerMenu == menu) {
			closing = true;
			minecraft.player.closeContainer();
		}
		super.onClose();
	}

	@Override
	public void removed() {
		if (!attaching && !handingOff) {
			vanilla.removed();
		}
	}

	private void openVanilla() {
		showVanilla = true;
		handingOff = true;
		minecraft.gui.setScreen(vanilla);
	}

	// ------------------------------------------------------------------ reading the menu

	private void read() {
		// A clicked item sits on the cursor until the server answers: keep showing the page.
		if (!read.isEmpty() && !menu.getCarried().isEmpty()) {
			return;
		}
		int size = menu.slots.size() - 36;
		boolean same = read.size() == size;
		for (int i = 0; same && i < size; i++) {
			same = read.get(i) == menu.slots.get(i).getItem();
		}
		if (same) {
			return;
		}
		read.clear();
		pets.clear();
		buttons.clear();
		prev = -1;
		next = -1;
		boolean prior = ItemAppearance.suppress();
		try {
			for (int i = 0; i < size; i++) {
				ItemStack stack = menu.slots.get(i).getItem();
				read.add(stack);
				if (!stack.isEmpty()) {
					sort(i, stack);
				}
			}
		} finally {
			ItemAppearance.resume(prior);
		}
		if (!pets.isEmpty()) {
			rows = Math.max(rows, (pets.size() + COLUMNS - 1) / COLUMNS);
		}
	}

	private void sort(int slot, ItemStack stack) {
		String name = OdinClicks.noControlCodes(stack.getHoverName().getString()).trim();
		Matcher pet = NAME.matcher(name);
		if (pet.matches()) {
			String lore = lore(stack);
			Matcher progress = PROGRESS.matcher(lore);
			float part = progress.find() ? Math.min(1f, Float.parseFloat(progress.group(1)) / 100f) : 1f;
			String shown = pet.group(3).replace("✦", "").trim();
			pets.add(new Pet(slot, stack, shown, Integer.parseInt(pet.group(2)), pet.group(1) != null,
				lore.toLowerCase(Locale.ROOT).contains("click to despawn"), part, color(stack.getHoverName())));
		} else if (name.equalsIgnoreCase("Previous Page")) {
			prev = slot;
		} else if (name.equalsIgnoreCase("Next Page")) {
			next = slot;
		} else if (!name.isEmpty() && !name.equalsIgnoreCase("Close")) {
			buttons.add(new Button(slot, stack));
		}
	}

	private static String lore(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) {
			return "";
		}
		StringBuilder text = new StringBuilder();
		for (Component line : lore.lines()) {
			text.append(OdinClicks.noControlCodes(line.getString())).append('\n');
		}
		return text.toString();
	}

	/** The rarity's colour: the one the pet's own name is written in, after its level. */
	private static int color(Component name) {
		int[] found = {0xFFFFFFFF};
		boolean[] done = {false};
		StringBuilder before = new StringBuilder();
		name.visit((style, text) -> {
			Integer rgb = style.getColor() == null ? null : style.getColor().getValue();
			for (int i = 0; i < text.length() && !done[0]; i++) {
				char at = text.charAt(i);
				if (at == '§' && i + 1 < text.length()) {
					ChatFormatting code = ChatFormatting.getByCode(text.charAt(++i));
					Integer legacy = code == null ? null : net.minecraft.network.chat.TextColor.fromLegacyFormat(code) == null ? null
						: net.minecraft.network.chat.TextColor.fromLegacyFormat(code).getValue();
					rgb = legacy == null ? rgb : legacy;
					continue;
				}
				String so = before.append(at).toString();
				int level = so.indexOf("[Lvl ");
				if (level >= 0 && so.indexOf(']', level) >= 0 && so.lastIndexOf('[') < so.lastIndexOf(']') && Character.isLetter(at)) {
					found[0] = rgb == null ? 0xFFFFFFFF : readable(0xFF000000 | rgb);
					done[0] = true;
				}
			}
			return done[0] ? Optional.of(true) : Optional.empty();
		}, Style.EMPTY);
		return found[0];
	}

	/** Epic and rare are too dark to read on a card. */
	private static int readable(int color) {
		return switch (color) {
			case 0xFFAA00AA -> 0xFFC65CE6;
			case 0xFF5555FF -> 0xFF7C8CFF;
			default -> color;
		};
	}

	// ------------------------------------------------------------------ drawing

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		read();
		hits.clear();
		Font font = minecraft.font;
		float w = PAD * 2 + COLUMNS * CARD_W + (COLUMNS - 1) * GAP;
		float h = HEADER + rows * (CARD_H + GAP) + FOOTER + 4;
		scale = MenuScale.view(w, h, width, height, 1f);
		cx = width * 0.5f;
		// The top edge on a whole GUI pixel, or the accent along it gets cut away.
		cy = Math.round(height * 0.5f - h * 0.5f * scale) + h * 0.5f * scale;
		float x = cx - w * 0.5f;
		float y = cy - h * 0.5f;
		float mx = localX(mouseX);
		float my = localY(mouseY);

		GuiDraw.fill(graphics, 0, 0, width, height, 0x66000000);
		graphics.pose().pushMatrix();
		graphics.pose().translate(cx, cy);
		graphics.pose().scale(scale, scale);
		graphics.pose().translate(-cx, -cy);
		SignatureLook.window(graphics, x, y, w, h, 1f);
		header(graphics, font, x, y, w, mx, my);
		ItemStack tooltip = ItemStack.EMPTY;
		if (pets.isEmpty()) {
			String none = "No pets on this page";
			GuiDraw.menu(graphics, font, none, cx - GuiDraw.menuWidth(font, none) * 0.5f, cy - 4, StageUi.MUTED);
		}
		for (int i = 0; i < pets.size(); i++) {
			Pet pet = pets.get(i);
			float px = x + PAD + i % COLUMNS * (CARD_W + GAP);
			float py = y + HEADER + i / COLUMNS * (CARD_H + GAP);
			boolean hover = GuiDraw.hovered(mx, my, px, py, CARD_W, CARD_H);
			card(graphics, font, pet, px, py, hover);
			hits.add(new Hit(px, py, CARD_W, CARD_H, null, pet.slot));
			if (hover) {
				tooltip = pet.stack;
			}
		}
		ItemStack button = footer(graphics, font, x, y + h - FOOTER, w, mx, my);
		graphics.pose().popMatrix();
		tooltip = button.isEmpty() ? tooltip : button;
		if (!tooltip.isEmpty()) {
			graphics.setTooltipForNextFrame(font, tooltip, mouseX, mouseY);
		}
	}

	private void header(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, float mx, float my) {
		float by = y + 8;
		float bh = 16f;
		float text = GuiDraw.middle(by, bh);
		GuiDraw.menu(graphics, font, "Pets", x + PAD, text, StageUi.TEXT);
		float after = x + PAD + GuiDraw.menuWidth(font, "Pets") + 8;
		String page = WardrobeScreen.pageLabel("", getTitle().getString());
		if (!page.isEmpty()) {
			GuiDraw.menu(graphics, font, page, after, text, StageUi.MUTED);
		}
		float right = x + w - PAD;
		right = chip(graphics, font, "Close", right, by, bh, mx, my, this::onClose);
		right = chip(graphics, font, "Vanilla", right, by, bh, mx, my, this::openVanilla);
		float sx = right - SEARCH_W;
		SignatureLook.field(graphics, sx, by, SEARCH_W, bh, GuiDraw.hovered(mx, my, sx, by, SEARCH_W, bh), typing);
		boolean caret = typing && System.currentTimeMillis() / 500 % 2 == 0;
		String shown = query;
		while (GuiDraw.menuWidth(font, shown) > SEARCH_W - 14) {
			shown = shown.substring(shown.offsetByCodePoints(0, 1));
		}
		if (query.isEmpty() && !typing) {
			GuiDraw.menu(graphics, font, "Search this page", sx + 5, text, StageUi.FAINT);
		} else {
			GuiDraw.menu(graphics, font, shown, sx + 5, text, StageUi.TEXT);
			if (caret) {
				GuiDraw.fill(graphics, sx + 6 + GuiDraw.menuWidth(font, shown), by + 4, 1, bh - 8, SignatureLook.accent());
			}
		}
		hits.add(new Hit(sx, by, SEARCH_W, bh, () -> typing = true, -1));
	}

	/** A text button ending at {@code right}; gives back where the next one to its left ends. */
	private float chip(GuiGraphicsExtractor graphics, Font font, String label, float right, float y, float h, float mx, float my, Runnable click) {
		float w = GuiDraw.menuWidth(font, label) + 14;
		float x = right - w;
		OutfitBar.button(graphics, font, new float[] {x, y, w, h}, label, GuiDraw.hovered(mx, my, x, y, w, h));
		hits.add(new Hit(x, y, w, h, click, -1));
		return x - 5;
	}

	private void card(GuiGraphicsExtractor graphics, Font font, Pet pet, float x, float y, boolean hover) {
		boolean match = query.isBlank() || pet.name.toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT));
		y -= 2.5f * SignatureLook.spring("pet-card-" + pet.slot, hover);
		SignatureLook.control(graphics, x, y, CARD_W, CARD_H, hover, false);
		GuiDraw.roundedFine(graphics, x, y, CARD_W, CARD_H, StageUi.CONTROL_R, StageUi.fade(pet.color, hover ? 0.16f : 0.08f));
		GuiDraw.hairline(graphics, x, y, CARD_W, CARD_H, StageUi.CONTROL_R, pet.active ? SignatureLook.accent() : StageUi.fade(pet.color, hover ? 0.8f : 0.4f));
		float hx = x + (CARD_W - HEAD) * 0.5f;
		float hy = y + 6;
		if (pet.active) {
			GuiDraw.hairline(graphics, x + 1, y + 1, CARD_W - 2, CARD_H - 2, StageUi.CONTROL_R, SignatureLook.accent());
			StageUi.floor(graphics, x + CARD_W * 0.5f, hy + HEAD - 1, 18);
		}
		if (!pet.active || !match || !spinning(graphics, pet.stack, x + CARD_W * 0.5f, hy + HEAD * 0.5f)) {
			graphics.pose().pushMatrix();
			graphics.pose().translate(hx, hy);
			graphics.pose().scale(HEAD / 16f, HEAD / 16f);
			graphics.item(pet.stack, 0, 0);
			graphics.pose().popMatrix();
		}
		if (pet.favorite) {
			GuiDraw.text(graphics, font, "★", x + 4, y + 4, 1f, 0xFFFFD75E, false);
		}
		float room = CARD_W - 6;
		float size = Math.max(0.8f, Math.min(1f, room / Math.max(1f, GuiDraw.menuWidth(font, pet.name))));
		String name = OutfitBar.clip(font, pet.name, room / size);
		OutfitBar.ink(graphics, font, name, x + (CARD_W - GuiDraw.menuWidth(font, name) * size) * 0.5f, y + 42 + (1f - size) * 4, size, pet.color);
		String level = "Level " + pet.level;
		GuiDraw.menu(graphics, font, level, x + (CARD_W - GuiDraw.menuWidth(font, level)) * 0.5f, y + 53, SignatureLook.SOFT);
		GuiDraw.roundedFine(graphics, x + 7, y + CARD_H - 6, CARD_W - 14, 2.5f, 1.2f, SignatureLook.TRACK);
		if (pet.progress > 0.02f) {
			GuiDraw.roundedFine(graphics, x + 7, y + CARD_H - 6, (CARD_W - 14) * pet.progress, 2.5f, 1.2f, pet.color);
		}
		if (!match) {
			GuiDraw.roundedFine(graphics, x, y, CARD_W, CARD_H, StageUi.CONTROL_R, StageUi.fade(SignatureLook.BG, 0.78f));
		}
	}

	/** Your summoned pet's head, turning. The entity pass ignores the 2D pose, so it gets screen coordinates. */
	private boolean spinning(GuiGraphicsExtractor graphics, ItemStack stack, float x, float y) {
		if (minecraft.level == null) {
			return false;
		}
		if (spin == null || spinOf != stack) {
			spin = null;
			ItemEntity entity = new ItemEntity(minecraft.level, 0, 0, 0, stack.copyWithCount(1));
			// Never added to the world; the renderer only wants it to have an ID.
			entity.setId(-1);
			EntityRenderState state = minecraft.getEntityRenderDispatcher().extractEntity(entity, 1f);
			if (!(state instanceof ItemEntityRenderState item)) {
				return false;
			}
			item.shadowPieces.clear();
			item.outlineColor = 0;
			item.nameTag = null;
			item.lightCoords = 0xF000F0;
			item.ageInTicks = 0f;
			item.bobOffset = 0f;
			spin = item;
			spinOf = stack;
		}
		float half = HEAD * 0.75f * scale;
		float sx = (x - cx) * scale + cx;
		float sy = (y - cy) * scale + cy;
		float tilt = 0.45f;
		float yaw = (float) (System.nanoTime() / 1_000_000L % 7000L / 7000.0 * Math.PI * 2);
		Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI).rotateX(-tilt).rotateY(yaw);
		// A head on the ground is a quarter block, its middle 0.29 up.
		graphics.entity(spin, HEAD * 0.66f * 4f * scale, new Vector3f(0f, 0.29f * (float) Math.cos(tilt), 0f), pose, null,
			Math.round(sx - half), Math.round(sy - half), Math.round(sx + half), Math.round(sy + half));
		return true;
	}

	/** Page arrows at the sides, the menu's other buttons in the middle. Gives back the hovered one. */
	private ItemStack footer(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, float mx, float my) {
		ItemStack hovered = ItemStack.EMPTY;
		float size = 20f;
		float bw = 34f;
		for (int side = 0; side < 2; side++) {
			int slot = side == 0 ? prev : next;
			if (slot < 0) {
				continue;
			}
			float bx = side == 0 ? x + PAD : x + w - PAD - bw;
			boolean hover = GuiDraw.hovered(mx, my, bx, y, bw, size);
			String glyph = side == 0 ? "‹" : "›";
			SignatureLook.control(graphics, bx, y, bw, size, hover, false);
			GuiDraw.text(graphics, font, glyph, bx + (bw - font.width(glyph) * 1.8f) * 0.5f, y + (size - 9f * 1.8f) * 0.5f + 1.5f, 1.8f, hover ? StageUi.TEXT : SignatureLook.SOFT, false);
			hits.add(new Hit(bx, y, bw, size, null, slot));
		}
		float bx = cx - (buttons.size() * (size + GAP) - GAP) * 0.5f;
		for (Button button : buttons) {
			boolean hover = GuiDraw.hovered(mx, my, bx, y, size, size);
			SignatureLook.control(graphics, bx, y, size, size, hover, false);
			graphics.pose().pushMatrix();
			graphics.pose().translate(bx + 2, y + 2);
			graphics.item(button.stack, 0, 0);
			graphics.pose().popMatrix();
			hits.add(new Hit(bx, y, size, size, null, button.slot));
			if (hover) {
				hovered = button.stack;
			}
			bx += size + GAP;
		}
		return hovered;
	}

	private float localX(double x) {
		return (float) ((x - cx) / scale + cx);
	}

	private float localY(double y) {
		return (float) ((y - cy) / scale + cy);
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		boolean left = MouseButtons.left(event);
		if (!left && !MouseButtons.right(event)) {
			return true;
		}
		typing = false;
		float x = localX(event.x());
		float y = localY(event.y());
		for (Hit hit : hits) {
			if (!GuiDraw.hovered(x, y, hit.x, hit.y, hit.w, hit.h)) {
				continue;
			}
			if (hit.left != null) {
				if (left) {
					hit.left.run();
				}
			} else {
				click(hit.slot, MouseButtons.containerButton(event), event.hasShiftDown());
			}
			return true;
		}
		return true;
	}

	/** The click you made, on the same item in Hypixel's menu. */
	private void click(int slot, int button, boolean shift) {
		if (minecraft.player == null || minecraft.player.containerMenu != menu || !menu.isValidSlotIndex(slot)) {
			return;
		}
		turned = slot == prev || slot == next ? this : null;
		turnedAt = System.nanoTime();
		((AbstractContainerScreenInvoker) vanilla).stray$slotClicked(menu.getSlot(slot), slot, button, shift ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.hasControlDown() && event.key() == InputConstants.KEY_F) {
			typing = true;
			return true;
		}
		if (typing) {
			switch (event.key()) {
				case InputConstants.KEY_BACKSPACE -> query = query.isEmpty() || event.hasControlDown() ? "" : query.substring(0, query.offsetByCodePoints(query.length(), -1));
				case InputConstants.KEY_ESCAPE -> {
					query = "";
					typing = false;
				}
				case InputConstants.KEY_RETURN -> typing = false;
				default -> {
				}
			}
			return true;
		}
		if (minecraft.options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		String typed = event.codepointAsString();
		if (event.isAllowedChatCharacter() && query.length() < 30 && (typing || Character.isLetter(event.codepoint()))) {
			typing = true;
			query += typed;
		}
		return true;
	}
}
