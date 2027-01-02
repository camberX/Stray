package dev.stray.client.ui;

import dev.stray.client.item.custom.CustomItems;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.util.Chat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Item customization editor for the held item. Every item gets a name, a
 * model (another Minecraft item's texture), glint and a tint, which for armor
 * is its dye color; trimmable armor gets a trim, heads a skin. Dyes, skulls and models are
 * picked from a scrolling list with previews. Changes apply live and save
 * on close. Options follow SkyOcean's customization
 * (https://github.com/meowdding/SkyOcean, MIT).
 */
public final class CustomizeScreen extends Screen implements ScaledScreen {
	private static final int W = 390;
	private static final int H = 272;
	private static final int ROW = 22;
	private static final int SIDE = 128;
	private static final int ITEM_H = 14;
	private static final String[] COLOR_MODES = {"None", "Hex", "Gradient", "Dye", "Animated", "Armor"};
	private static final String[] SKIN_MODES = {"None", "Skins", "SkyBlock", "Texture"};

	private enum ListKind { NONE, DYE, ANIMATED_DYE, ARMOR_COLOR, SKULL, MODEL }

	private final ItemStack stack;
	private final CustomItems.Data data;
	private final boolean head;
	private final boolean dyeable;
	private final boolean trimmable;
	private final EquipmentSlot slot;
	private final boolean shared;
	private final List<String> patterns = new ArrayList<>();
	private final List<String> materials = new ArrayList<>();
	private final Map<String, ItemStack> icons = new HashMap<>();
	private ArmorStand stand;

	private int left;
	private int top;
	private int colorMode;
	private int skinMode;
	private int patternIndex;
	private int materialIndex;
	private EditBox nameBox;
	private EditBox modelBox;
	private EditBox colorBox;
	private EditBox skinBox;
	private Button setButton;

	private ListKind listKind = ListKind.NONE;
	private List<String> listItems = List.of();
	private float listScroll;
	private int listX;
	private int listY;
	private int listW;
	private int listH;

	public CustomizeScreen(ItemStack stack) {
		super(Component.literal("Customize item"));
		this.stack = stack;
		this.data = CustomItems.getOrCreate(stack);
		this.head = stack.is(Items.PLAYER_HEAD);
		Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
		EquipmentSlot equipSlot = equippable == null ? null : equippable.slot();
		boolean armorSlot = equipSlot != null && equipSlot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR;
		this.slot = armorSlot ? equipSlot : null;
		// Every armor piece takes a color: leather the vanilla way, the rest (iron, gold,
		// diamond...) tinted over their own texture (CustomItems.anyArmorTint).
		this.dyeable = armorSlot && !head;
		this.trimmable = armorSlot && !head && stack.is(ItemTags.TRIMMABLE_ARMOR);
		this.shared = CustomItems.sharedKey(CustomItems.keyOf(stack));
		CustomItems.ColorSpec color = color();
		if (color != null) {
			colorMode = switch (color.type == null ? "" : color.type) {
				case "static" -> color.fromArmor() ? 5 : 1;
				case "gradient" -> 2;
				case "dye" -> 3;
				case "animated" -> 4;
				default -> 0;
			};
		}
		if (data.skin != null) {
			skinMode = switch (data.skin.type == null ? "" : data.skin.type) {
				case "animated" -> 1;
				case "skyblock" -> 2;
				case "texture" -> 3;
				default -> 0;
			};
		}
		Minecraft client = Minecraft.getInstance();
		if (client.level != null) {
			var access = client.level.registryAccess();
			access.lookupOrThrow(Registries.TRIM_PATTERN).listElementIds()
				.map(key -> key.identifier().toString()).sorted().forEach(patterns::add);
			access.lookupOrThrow(Registries.TRIM_MATERIAL).listElementIds()
				.map(key -> key.identifier().toString()).sorted().forEach(materials::add);
			if (slot != null) {
				// Item icons draw one generic trim overlay for every pattern, so
				// show the armor worn on a stand where patterns and dyes are real.
				stand = new ArmorStand(EntityTypes.ARMOR_STAND, client.level);
				// Never added to the level, so it gets no id; 26.3 reads the id while drawing held/worn items.
				stand.setId(-1_000_001);
				stand.setSilent(true);
				stand.setItemSlot(slot, stack.copy());
			}
		}
		patternIndex = data.trimPattern == null ? 0 : patterns.indexOf(data.trimPattern) + 1;
		materialIndex = data.trimMaterial == null ? 0 : Math.max(0, materials.indexOf(data.trimMaterial));
	}

	/** Opens the editor for the held item, or explains why it can't. */
	public static int openForHeld() {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return 0;
		}
		ItemStack held = client.player.getMainHandItem();
		if (held.isEmpty()) {
			say("Hold an item to customize it.");
			return 0;
		}
		if (CustomItems.keyOf(held) == null) {
			say("This item can't be customized (it has no SkyBlock id).");
			return 0;
		}
		if (CustomItems.sharedKey(CustomItems.keyOf(held))) {
			say("This item has no UUID, so changes apply to every item with the same id.");
		}
		client.execute(() -> client.gui.setScreen(new CustomizeScreen(held)));
		return 1;
	}

	public static int resetHeld() {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return 0;
		}
		ItemStack held = client.player.getMainHandItem();
		say(CustomItems.reset(held) ? "Removed this item's customization." : "This item isn't customized.");
		return 1;
	}

	private static void say(String message) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null) {
			client.player.sendSystemMessage(Chat.line(message));
		}
	}

	/** What the color row edits: armor has its dye color, every other item a tint. */
	private CustomItems.ColorSpec color() {
		return dyeable ? data.color : data.tint;
	}

	private String colorName() {
		return dyeable ? "Color" : "Tint";
	}

	private void color(CustomItems.ColorSpec spec) {
		if (dyeable) {
			data.color = spec;
		} else {
			data.tint = spec;
		}
	}

	@Override
	protected void init() {
		left = (width - W) / 2;
		top = (height - H) / 2;
		int x = left + SIDE;
		int fieldX = x + 48;
		int fieldW = W - SIDE - 12 - 48;
		int y = top + 26;

		nameBox = box(fieldX, y, fieldW, "Name", "Use & for colors", data.name == null ? "" : data.name);
		nameBox.setResponder(value -> data.name = value.isBlank() ? null : value);
		y += ROW;

		modelBox = box(fieldX, y, fieldW, "Model", "Minecraft id, e.g. diamond_sword", data.model == null ? "" : data.model);
		modelBox.setResponder(value -> {
			data.model = CustomItems.item(value) != null ? value.trim().toLowerCase(Locale.ROOT) : null;
			showList(ListKind.MODEL, value);
		});
		y += ROW;

		addRenderableWidget(Button.builder(Component.literal(COLOR_MODES[colorMode]), button -> {
			// Copying an armor color only goes with armor.
			colorMode = (colorMode + 1) % (dyeable ? COLOR_MODES.length : COLOR_MODES.length - 1);
			button.setMessage(Component.literal(COLOR_MODES[colorMode]));
			colorBox.setValue("");
			applyColor("");
			colorBox.setHint(Component.literal(colorHint()));
			showList(colorList(), "");
			layoutColor();
		}).bounds(fieldX, y, 70, 18).build());
		colorBox = box(fieldX + 74, y, fieldW - 74, colorName(), colorHint(), colorText());
		colorBox.setResponder(value -> {
			applyColor(value);
			if (colorList() != ListKind.NONE) {
				showList(colorList(), value);
			}
		});
		setButton = addRenderableWidget(Button.builder(Component.literal("Whole set"), button -> {
			int pieces = color() == null || !color().fromArmor() ? 0 : CustomItems.applyArmorSet(stack, slot, color().id);
			button.setMessage(Component.literal(pieces == 1 ? "1 piece" : pieces + " pieces"));
		}).bounds(fieldX + fieldW - 62, y, 62, 18)
			.tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
				"Gives every piece of this set you wear or carry the matching piece's color.")))
			.build());
		layoutColor();
		y += ROW;

		if (trimmable) {
			int half = (fieldW - 4) / 2;
			addRenderableWidget(Button.builder(Component.literal(patternLabel()), button -> {
				patternIndex = (patternIndex + 1) % (patterns.size() + 1);
				button.setMessage(Component.literal(patternLabel()));
				applyTrim();
			}).bounds(fieldX, y, half, 18).build());
			addRenderableWidget(Button.builder(Component.literal(materialLabel()), button -> {
				materialIndex = materials.isEmpty() ? 0 : (materialIndex + 1) % materials.size();
				button.setMessage(Component.literal(materialLabel()));
				applyTrim();
			}).bounds(fieldX + half + 4, y, half, 18).build());
			y += ROW;
		}

		if (head) {
			addRenderableWidget(Button.builder(Component.literal(SKIN_MODES[skinMode]), button -> {
				skinMode = (skinMode + 1) % SKIN_MODES.length;
				button.setMessage(Component.literal(SKIN_MODES[skinMode]));
				skinBox.setValue("");
				applySkin("");
				showList(skinMode == 1 ? ListKind.SKULL : ListKind.NONE, "");
			}).bounds(fieldX, y, 70, 18).build());
			skinBox = box(fieldX + 74, y, fieldW - 74, "Skin", "Search skulls", data.skin == null || data.skin.value == null ? "" : data.skin.value);
			skinBox.setMaxLength(32767);
			skinBox.setResponder(value -> {
				applySkin(value);
				if (skinMode == 1) {
					showList(ListKind.SKULL, value);
				}
			});
			y += ROW;
		}

		addRenderableWidget(Button.builder(Component.literal(glintLabel()), button -> {
			data.glint = data.glint == null ? Boolean.TRUE : data.glint ? Boolean.FALSE : null;
			button.setMessage(Component.literal(glintLabel()));
		}).bounds(fieldX, y, 70, 18).build());
		y += ROW + 4;

		listX = x;
		listY = y;
		listW = W - SIDE - 12;
		listH = top + H - 32 - y;

		int bottom = top + H - 26;
		addRenderableWidget(Button.builder(Component.literal("Reset all"), button -> {
			CustomItems.reset(stack);
			onClose();
		}).bounds(left + 12, bottom, 96, 18).build());
		addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
			.bounds(left + W - 12 - 96, bottom, 96, 18).build());
		// Dyes and head skins of the armor you wear, for every Stray user to see.
		int shareW = Math.max(60, W - 24 - 96 * 2 - 12);
		addRenderableWidget(Button.builder(Component.literal(shareLabel()), button -> {
			dev.stray.client.config.StrayConfig config = dev.stray.client.config.StrayConfig.get();
			config.customizeShare = !config.customizeShare;
			config.save();
			button.setMessage(Component.literal(shareLabel()));
		}).bounds(left + W / 2 - shareW / 2, bottom, shareW, 18)
			.tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
				"Other Stray users see the dyes and head skins of the armor you wear.")))
			.build());

		if (listKind == ListKind.NONE) {
			if (colorList() != ListKind.NONE) {
				showList(colorList(), "");
			} else if (head && skinMode == 1) {
				showList(ListKind.SKULL, "");
			}
		}
	}

	/** The list that goes with the color mode. */
	private ListKind colorList() {
		return switch (colorMode) {
			case 3 -> ListKind.DYE;
			case 4 -> ListKind.ANIMATED_DYE;
			case 5 -> ListKind.ARMOR_COLOR;
			default -> ListKind.NONE;
		};
	}

	/** The search box makes room for "Whole set", which only goes with armor colors. */
	private void layoutColor() {
		int fieldW = W - SIDE - 12 - 48;
		setButton.visible = colorMode == 5;
		setButton.setMessage(Component.literal("Whole set"));
		colorBox.setWidth(fieldW - 74 - (setButton.visible ? 66 : 0));
	}

	private EditBox box(int x, int y, int w, String name, String hint, String value) {
		EditBox box = new EditBox(font, x, y, w, 18, Component.literal(name));
		box.setMaxLength(256);
		box.setHint(Component.literal(hint));
		box.setValue(value);
		addRenderableWidget(box);
		return box;
	}

	// ------------------------------------------------------------ applying

	private void applyColor(String raw) {
		String value = raw == null ? "" : raw.trim();
		switch (colorMode) {
			case 1 -> {
				Integer rgb = CustomItems.hex(value);
				color(rgb == null ? null : CustomItems.ColorSpec.hex(rgb));
			}
			case 2 -> {
				List<Integer> colors = new ArrayList<>();
				int time = 40;
				for (String part : value.split("[,\\s|]+")) {
					if (part.isEmpty()) {
						continue;
					}
					Integer rgb = CustomItems.hex(part);
					if (rgb != null) {
						colors.add(rgb);
					} else {
						try {
							time = Math.max(2, Integer.parseInt(part));
						} catch (NumberFormatException ignored) {
						}
					}
				}
				color(colors.size() < 2 ? null : CustomItems.ColorSpec.gradient(colors, time));
			}
			case 3, 4, 5 -> {
				// The list sets the dye; typing only filters it.
			}
			default -> color(null);
		}
	}

	private void pickDye(String id, boolean animated) {
		color(CustomItems.ColorSpec.dye(id, animated));
	}

	private void applyTrim() {
		if (patternIndex == 0 || materials.isEmpty()) {
			data.trimPattern = null;
			data.trimMaterial = null;
			return;
		}
		data.trimPattern = patterns.get(patternIndex - 1);
		data.trimMaterial = materials.get(materialIndex);
	}

	private void applySkin(String raw) {
		String value = raw == null ? "" : raw.trim();
		switch (skinMode) {
			case 2 -> data.skin = value.isEmpty() ? null : CustomItems.SkinSpec.of("skyblock", value.toUpperCase(Locale.ROOT));
			case 3 -> data.skin = value.isEmpty() ? null : CustomItems.SkinSpec.of("texture", value);
			case 1 -> {
				// Picked from the list.
			}
			default -> data.skin = null;
		}
	}

	private String colorHint() {
		return switch (colorMode) {
			case 1 -> "#RRGGBB";
			case 2 -> "#a #b #c, then ticks per loop";
			case 3, 4 -> "Search dyes";
			case 5 -> "Search";
			default -> "";
		};
	}

	private String colorText() {
		CustomItems.ColorSpec color = color();
		if (color == null) {
			return "";
		}
		return switch (colorMode) {
			case 1 -> String.format(Locale.ROOT, "#%06X", color.rgb);
			case 2 -> {
				StringBuilder out = new StringBuilder();
				for (int rgb : color.colors) {
					out.append(String.format(Locale.ROOT, "#%06X ", rgb));
				}
				yield out.append(color.time).toString();
			}
			default -> "";
		};
	}

	// ----------------------------------------------------------------- list

	private void showList(ListKind kind, String typed) {
		listKind = kind;
		listScroll = 0f;
		List<String> pool = switch (kind) {
			case DYE -> CustomItems.staticDyes();
			case ANIMATED_DYE -> CustomItems.animatedDyes();
			case ARMOR_COLOR -> CustomItems.armorColors(slot);
			case SKULL -> CustomItems.animatedSkulls();
			case MODEL -> CustomItems.itemIds();
			default -> List.of();
		};
		String needle = typed == null ? "" : typed.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
		if (kind == ListKind.MODEL && (needle.isEmpty() || CustomItems.item(needle) != null && pool.contains(withNamespace(needle)))) {
			listKind = needle.isEmpty() ? ListKind.NONE : listKind;
		}
		List<String> hits = new ArrayList<>();
		for (String id : pool) {
			String hay = id.toLowerCase(Locale.ROOT);
			if (needle.isEmpty() || hay.contains(needle) || kind == ListKind.ARMOR_COLOR && CustomItems.armorColor(id).name().toLowerCase(Locale.ROOT).contains(needle.replace('_', ' '))
				|| CustomItems.displayName(id).toLowerCase(Locale.ROOT).contains(needle.replace('_', ' '))) {
				hits.add(id);
			}
		}
		listItems = hits;
		if (kind == ListKind.ARMOR_COLOR && needle.isEmpty() && color() != null && color().fromArmor()) {
			// A long list: start at the picked piece.
			listScroll = Math.max(0, hits.indexOf(color().id) / columns()) * (ITEM_H + 2f);
		}
	}

	private static String withNamespace(String id) {
		return id.contains(":") ? id : "minecraft:" + id;
	}

	private int columns() {
		return listKind == ListKind.MODEL || listKind == ListKind.SKULL || listKind == ListKind.ARMOR_COLOR ? 2 : 3;
	}

	private boolean selected(String id) {
		return switch (listKind) {
			case DYE -> color() != null && "dye".equals(color().type) && id.equals(color().id);
			case ANIMATED_DYE -> color() != null && "animated".equals(color().type) && id.equals(color().id);
			case ARMOR_COLOR -> color() != null && color().fromArmor() && id.equals(color().id);
			case SKULL -> data.skin != null && "animated".equals(data.skin.type) && id.equals(data.skin.value);
			case MODEL -> data.model != null && withNamespace(data.model).equals(id);
			default -> false;
		};
	}

	private void pick(String id) {
		switch (listKind) {
			case DYE -> pickDye(id, false);
			case ANIMATED_DYE -> pickDye(id, true);
			case ARMOR_COLOR -> {
				color(CustomItems.ColorSpec.armor(CustomItems.armorColor(id)));
				setButton.setMessage(Component.literal("Whole set"));
			}
			case SKULL -> data.skin = CustomItems.SkinSpec.of("animated", id);
			case MODEL -> {
				data.model = id;
				modelBox.setValue(id);
			}
			default -> {
			}
		}
	}

	private void drawList(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (listKind == ListKind.NONE || listH < ITEM_H) {
			return;
		}
		int cols = columns();
		int cellW = (listW - (cols - 1) * 3) / cols;
		int rows = (listItems.size() + cols - 1) / cols;
		float content = rows * (ITEM_H + 2f);
		listScroll = Math.max(0f, Math.min(listScroll, Math.max(0f, content - listH)));
		SignatureLook.control(graphics, listX - 3, listY - 3, listW + 6, listH + 6, false, false);
		if (listItems.isEmpty()) {
			label(graphics, "No matches", listX + 4, listY + 3, Theme.MUTED);
			return;
		}
		boolean clip = GuiDraw.scissor(graphics, listX - 2, listY - 2, listW + 4, listH + 4);
		int ink = Theme.TEXT;
		int accent = Theme.ACCENT;
		for (int i = 0; i < listItems.size(); i++) {
			int col = i % cols;
			int row = i / cols;
			float cx = listX + col * (cellW + 3);
			float cy = listY + row * (ITEM_H + 2f) - listScroll;
			if (cy + ITEM_H < listY || cy > listY + listH) {
				continue;
			}
			String id = listItems.get(i);
			boolean on = selected(id);
			boolean hot = mouseX >= cx && mouseX < cx + cellW && mouseY >= cy && mouseY < cy + ITEM_H
				&& mouseY >= listY && mouseY < listY + listH;
			if (on || hot) {
				GuiDraw.rounded(graphics, cx, cy, cellW, ITEM_H, SignatureLook.CONTROL_R, on
					? (Theme.withAlpha(Theme.ACCENT, 90))
					: (Theme.CARD_HOVER));
			}
			float tx = cx + 4;
			switch (listKind) {
				case DYE, ANIMATED_DYE, ARMOR_COLOR -> {
					Integer rgb = listKind == ListKind.ARMOR_COLOR ? Integer.valueOf(CustomItems.armorColor(id).rgb()) : listKind == ListKind.DYE ? CustomItems.staticDye(id) : CustomItems.animatedDyePreview(id);
					GuiDraw.rounded(graphics, cx + 3, cy + 2, 10, 10, 2f, 0xFF000000 | (rgb == null ? 0 : rgb));
					tx = cx + 17;
				}
				case SKULL, MODEL -> {
					ItemStack icon = icons.computeIfAbsent(listKind + id, k -> listKind == ListKind.SKULL ? CustomItems.skullIcon(id) : iconFor(id));
					graphics.pose().pushMatrix();
					graphics.pose().translate(cx + 2, cy + 1);
					graphics.pose().scale(0.75f, 0.75f);
					graphics.item(icon, 0, 0);
					graphics.pose().popMatrix();
					tx = cx + 17;
				}
				default -> {
				}
			}
			String name = listKind == ListKind.MODEL ? shortId(id) : listKind == ListKind.ARMOR_COLOR ? armorLabel(CustomItems.armorColor(id)) : CustomItems.displayName(id);
			label(graphics, fit(name, (int) (cx + cellW - tx - 2)), (int) tx, (int) (cy + 3), on ? accent : ink);
		}
		if (clip) {
			GuiDraw.disableScissor(graphics);
		}
	}

	/** "Goldor's" for the slot being edited (its list only holds chestplates), else the full name. */
	private String armorLabel(CustomItems.ArmorColor piece) {
		String name = piece.name();
		if (piece.slot() == slot) {
			for (String word : new String[]{" Helmet", " Chestplate", " Leggings", " Boots"}) {
				if (name.endsWith(word)) {
					return name.substring(0, name.length() - word.length());
				}
			}
		}
		return name;
	}

	private static ItemStack iconFor(String id) {
		Item item = CustomItems.item(id);
		return item == null ? ItemStack.EMPTY : new ItemStack(item);
	}

	private String fit(String text, int max) {
		if (font.width(text) <= max) {
			return text;
		}
		String trimmed = text;
		while (trimmed.length() > 1 && font.width(trimmed + ".") > max) {
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}
		return trimmed + ".";
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (dev.stray.client.input.MouseButtons.left(event) && listKind != ListKind.NONE
			&& event.x() >= listX && event.x() < listX + listW && event.y() >= listY && event.y() < listY + listH) {
			int cols = columns();
			int cellW = (listW - (cols - 1) * 3) / cols;
			int col = (int) ((event.x() - listX) / (cellW + 3));
			int row = (int) ((event.y() - listY + listScroll) / (ITEM_H + 2f));
			int index = row * cols + Math.min(cols - 1, col);
			if (index >= 0 && index < listItems.size()) {
				pick(listItems.get(index));
				return true;
			}
		}
		return super.mouseClicked(event, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (listKind != ListKind.NONE && mouseX >= listX && mouseX < listX + listW && mouseY >= listY && mouseY < listY + listH) {
			listScroll = Math.max(0f, listScroll - (float) scrollY * (ITEM_H + 2f) * 2f);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	private String patternLabel() {
		return patternIndex == 0 ? "No trim" : CustomItems.displayName(patterns.get(patternIndex - 1));
	}

	private String materialLabel() {
		return materials.isEmpty() ? "-" : CustomItems.displayName(materials.get(materialIndex));
	}

	private String glintLabel() {
		return data.glint == null ? "Default" : data.glint ? "On" : "Off";
	}

	private static String shortId(String id) {
		int colon = id.indexOf(':');
		return colon >= 0 ? id.substring(colon + 1) : id;
	}

	// ------------------------------------------------------------- drawing

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		Theme.refresh();
		SignatureLook.window(graphics, left, top, W, H, 1f);
		int ink = Theme.TEXT;
		int muted = Theme.MUTED;
		label(graphics, "Customize", left + 12, top + 9, Theme.TEXT);

		// preview: armor on a stand (shows trims and dyes), anything else as a big icon
		int px = left + 12;
		int py = top + 26;
		int pw = SIDE - 24;
		int ph = 128;
		SignatureLook.control(graphics, px, py, pw, ph, false, false);
		if (stand != null) {
			// Entities are drawn in plain GUI units, not through this screen's own scale.
			float k = MenuScale.wholeUnit();
			graphics.pose().pushMatrix();
			graphics.pose().scale(1f / k, 1f / k);
			InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, Math.round(px * k), Math.round((py + 4) * k),
				Math.round((px + pw) * k), Math.round((py + ph - 4) * k), Math.round(46 * k), 0.0625f, mouseX * k, mouseY * k, stand);
			graphics.pose().popMatrix();
		} else {
			graphics.pose().pushMatrix();
			graphics.pose().translate(px + (pw - 64) / 2f, py + (ph - 64) / 2f);
			graphics.pose().scale(4f, 4f);
			graphics.item(stack, 0, 0);
			graphics.pose().popMatrix();
		}
		graphics.text(font, Component.literal(fit(stack.getStyledHoverName().getString(), pw)).withStyle(stack.getStyledHoverName().getStyle()), px, py + ph + 6, ink, true);
		if (shared) {
			label(graphics, "Applies to every", px, py + ph + 20, muted);
			label(graphics, "item with this id", px, py + ph + 30, muted);
		}

		int x = left + SIDE;
		int y = top + 31;
		label(graphics, "Name", x, y, muted);
		y += ROW;
		label(graphics, "Model", x, y, muted);
		y += ROW;
		label(graphics, colorName(), x, y, muted);
		Integer swatch = dyeable ? CustomItems.color(stack, data) : CustomItems.tint(stack);
		if (swatch != null) {
			GuiDraw.rounded(graphics, x + 32, y - 1, 10, 10, 2f, 0xFF000000 | swatch);
		}
		y += ROW;
		if (trimmable) {
			label(graphics, "Trim", x, y, muted);
			y += ROW;
		}
		if (head) {
			label(graphics, "Skin", x, y, muted);
			y += ROW;
		}
		label(graphics, "Glint", x, y, muted);
		drawList(graphics, mouseX, mouseY);
		super.extractRenderState(graphics, mouseX, mouseY, delta);
	}

	private static String shareLabel() {
		return "Share: " + (dev.stray.client.config.StrayConfig.get().customizeShare ? "On" : "Off");
	}

	private void label(GuiGraphicsExtractor graphics, String text, int x, int y, int color) {
		GuiDraw.menu(graphics, font, text, x, y, color);
	}

	@Override
	public void onClose() {
		CustomItems.save();
		super.onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
