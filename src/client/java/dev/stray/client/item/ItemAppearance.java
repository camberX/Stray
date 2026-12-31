package dev.stray.client.item;

import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

public final class ItemAppearance {
	private static final List<Skin> SKINS = new ArrayList<>();
	private static final ThreadLocal<Boolean> APPLYING = ThreadLocal.withInitial(() -> false);
	private static final IdentityHashMap<ItemStack, Boolean> OURS = new IdentityHashMap<>();
	private static final IdentityHashMap<ItemStack, ItemStack> VISUAL = new IdentityHashMap<>();
	private static int oursTick = Integer.MIN_VALUE;

	private ItemAppearance() {
	}

	public static boolean suppress() {
		boolean prior = Boolean.TRUE.equals(APPLYING.get());
		APPLYING.set(true);
		return prior;
	}

	public static void resume(boolean prior) {
		APPLYING.set(prior);
	}

	public static ItemStack visual(ItemStack stack) {
		if (stack == null || stack.isEmpty() || SKINS.isEmpty() || Boolean.TRUE.equals(APPLYING.get())) {
			return stack;
		}
		rotateOurs();
		ItemStack cached = VISUAL.get(stack);
		if (cached != null) {
			return cached;
		}
		Skin skin = find(stack);
		if (skin == null || skin.display.isEmpty()) {
			VISUAL.put(stack, stack);
			return stack;
		}
		if (skin.display.getCount() != stack.getCount()) {
			skin.display.setCount(Math.max(1, stack.getCount()));
		}
		VISUAL.put(stack, skin.display);
		return skin.display;
	}

	public static String displayId(ItemStack stack) {
		Skin skin = find(stack);
		return skin == null ? null : skin.displayId;
	}

	public static void set(Player player, ItemStack real, ItemStack display, String displayId) {
		if (player == null || real == null || real.isEmpty() || display == null || display.isEmpty()) {
			return;
		}
		String canonical = displayId == null ? "" : displayId.trim();
		String originalId = ItemIds.idOf(real);
		if (canonical.isEmpty() || canonical.equalsIgnoreCase(originalId)) {
			clear(player, real);
			return;
		}
		boolean offhand = isOffhand(player, real);
		int slot = offhand ? Inventory.SLOT_OFFHAND : player.getInventory().getSelectedSlot();
		String key = keyOf(real, offhand, slot);
		Skin existing = byKey(key);
		if (existing == null) {
			existing = new Skin();
			SKINS.add(existing);
		} else if (canonical.equalsIgnoreCase(existing.displayId)) {
			return;
		}
		existing.key = key;
		existing.originalId = originalId;
		existing.displayId = canonical;
		existing.slot = slot;
		existing.offhand = offhand;
		existing.display = display.copy();
		persist();
		playSwap(player, offhand);
	}

	public static void clear(Player player, ItemStack real) {
		if (real == null || real.isEmpty()) {
			return;
		}
		boolean offhand = player != null && isOffhand(player, real);
		int slot = player == null ? 0 : (offhand ? Inventory.SLOT_OFFHAND : player.getInventory().getSelectedSlot());
		String key = keyOf(real, offhand, slot);
		if (SKINS.removeIf(skin -> skin.key.equals(key))) {
			persist();
			if (player != null) {
				playSwap(player, offhand);
			}
		}
	}

	public static void revertModel(Player player, ItemStack real) {
		clear(player, real);
	}

	public static void reload() {
		SKINS.clear();
		StrayConfig config = StrayConfig.get();
		if (config.itemSkins == null) {
			config.itemSkins = new ArrayList<>();
			return;
		}
		for (StrayConfig.ItemSkin entry : config.itemSkins) {
			if (entry == null || entry.displayId == null || entry.displayId.isBlank()) {
				continue;
			}
			ItemIds.Preview preview;
			try {
				preview = ItemIds.resolve(entry.displayId);
			} catch (RuntimeException ignored) {
				continue;
			}
			if (preview.stack().isEmpty()) {
				continue; // unknown, or nothing
			}
			Skin skin = new Skin();
			skin.key = entry.key == null ? "" : entry.key;
			skin.originalId = entry.originalId == null ? "" : entry.originalId;
			skin.displayId = preview.canonical();
			skin.slot = entry.slot;
			skin.offhand = entry.offhand;
			skin.display = preview.stack().copy();
			SKINS.add(skin);
		}
	}

	/**
	 * Reskins only apply to the local player's own stacks. Chest GUIs like HOTM
	 * have huge Skyblock NBT; never copy tags or walk lore on those items.
	 */
	private static Skin find(ItemStack stack) {
		if (SKINS.isEmpty()) {
			return null;
		}
		Player player = Minecraft.getInstance().player;
		if (player == null) {
			return null;
		}
		rotateOurs();
		if (!OURS.containsKey(stack)) {
			return null;
		}
		String uuid = ItemIds.uuidOf(stack);
		if (uuid != null) {
			Skin byUuid = byKey("uuid:" + uuid);
			if (byUuid != null) {
				return byUuid;
			}
		}
		for (Skin skin : SKINS) {
			ItemStack bound = bound(player, skin);
			if (bound == stack) {
				return stillValid(bound, skin) ? skin : null;
			}
		}
		return null;
	}

	private static void rotateOurs() {
		Player player = Minecraft.getInstance().player;
		int tick = player == null ? -2 : player.tickCount;
		if (tick == oursTick) {
			return;
		}
		oursTick = tick;
		OURS.clear();
		VISUAL.clear();
		if (player == null) {
			return;
		}
		// Armour and offhand are among the inventory's slots.
		Inventory inventory = player.getInventory();
		int size = inventory.getContainerSize();
		for (int i = 0; i < size; i++) {
			ItemStack item = inventory.getItem(i);
			if (!item.isEmpty()) {
				OURS.put(item, Boolean.TRUE);
			}
		}
	}

	private static boolean stillValid(ItemStack bound, Skin skin) {
		if (bound.isEmpty()) {
			return false;
		}
		if (skin.key.startsWith("uuid:")) {
			return skin.key.equals("uuid:" + ItemIds.uuidOf(bound));
		}
		return skin.originalId.isEmpty() || skin.originalId.equalsIgnoreCase(ItemIds.idOf(bound));
	}

	private static final EquipmentSlot[] ARMOR = {
		EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
	};

	private static ItemStack bound(Player player, Skin skin) {
		Inventory inventory = player.getInventory();
		ItemStack held = skin.offhand ? inventory.getItem(Inventory.SLOT_OFFHAND)
			: skin.slot >= 0 && skin.slot <= 8 ? inventory.getItem(skin.slot) : ItemStack.EMPTY;
		if (stillValid(held, skin)) {
			return held;
		}
		for (EquipmentSlot slot : ARMOR) {
			ItemStack worn = player.getItemBySlot(slot);
			if (stillValid(worn, skin)) {
				return worn;
			}
		}
		return held;
	}

	private static boolean isOffhand(Player player, ItemStack real) {
		ItemStack main = player.getMainHandItem();
		if (main == real) {
			return false;
		}
		ItemStack off = player.getOffhandItem();
		return off == real || (!off.isEmpty() && main.isEmpty());
	}

	private static String keyOf(ItemStack real, boolean offhand, int slot) {
		String uuid = ItemIds.uuidOf(real);
		if (uuid != null) {
			return "uuid:" + uuid;
		}
		String id = ItemIds.idOf(real);
		return offhand ? "offhand:" + id : "slot:" + slot + ":" + id;
	}

	private static Skin byKey(String key) {
		for (Skin skin : SKINS) {
			if (skin.key.equals(key)) {
				return skin;
			}
		}
		return null;
	}

	private static void persist() {
		StrayConfig config = StrayConfig.get();
		SKINS.removeIf(skin -> skin.displayId == null || skin.displayId.isBlank());
		List<StrayConfig.ItemSkin> out = new ArrayList<>();
		for (Skin skin : SKINS) {
			StrayConfig.ItemSkin entry = new StrayConfig.ItemSkin();
			entry.key = skin.key;
			entry.displayId = skin.displayId;
			entry.originalId = skin.originalId;
			entry.slot = skin.slot;
			entry.offhand = skin.offhand;
			out.add(entry);
		}
		config.itemSkins = out;
		config.save();
	}

	private static void playSwap(Player player, boolean offhand) {
		Minecraft client = Minecraft.getInstance();
		//? if >=26.3 {
		if (client.player == null || player != client.player) {
		//?} else {
		/*if (client.gameRenderer == null || client.gameRenderer.itemInHandRenderer == null) {*///?}
			return;
		}
		//? if >=26.3 {
		client.player.itemUsed(offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
		//?} else {
		/*if (player != client.player) {
			return;
		}
		client.gameRenderer.itemInHandRenderer.itemUsed(offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);*///?}
	}

	private static final class Skin {
		String key = "";
		String originalId = "";
		String displayId = "";
		int slot;
		boolean offhand;
		ItemStack display = ItemStack.EMPTY;
	}
}
