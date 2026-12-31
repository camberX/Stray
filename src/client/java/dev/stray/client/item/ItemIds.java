package dev.stray.client.item;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import dev.stray.client.location.SkyblockLocation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.client.Minecraft;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

public final class ItemIds {
	public enum Kind {
		EMPTY,
		VANILLA,
		SKYBLOCK,
		UNKNOWN
	}

	public record Preview(ItemStack stack, String canonical, Kind kind, String title) {
		public static Preview empty() {
			return new Preview(ItemStack.EMPTY, "", Kind.EMPTY, "Nothing");
		}

		public static Preview unknown(String canonical) {
			return new Preview(ItemStack.EMPTY, canonical, Kind.UNKNOWN, "Unknown id");
		}
	}

	private static final Map<String, ItemStack> SEEN = new HashMap<>();

	private ItemIds() {
	}

	public static boolean componentsReady() {
		try {
			Item paper = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace("paper"));
			return paper != null && !new ItemStack(paper).isEmpty();
		} catch (RuntimeException ignored) {
			return false;
		}
	}

	public static ItemStack held(Player player) {
		if (player == null) {
			return ItemStack.EMPTY;
		}
		ItemStack main = player.getMainHandItem();
		return main.isEmpty() ? player.getOffhandItem() : main;
	}

	public static void rememberInventory(Player player) {
		if (player == null) {
			return;
		}
		Inventory inventory = player.getInventory();
		int size = inventory.getContainerSize();
		for (int i = 0; i < size; i++) {
			remember(inventory.getItem(i));
		}
		remember(player.getItemBySlot(EquipmentSlot.HEAD));
		remember(player.getItemBySlot(EquipmentSlot.CHEST));
		remember(player.getItemBySlot(EquipmentSlot.LEGS));
		remember(player.getItemBySlot(EquipmentSlot.FEET));
	}

	public static void remember(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return;
		}
		String id = skyblockId(stack);
		if (id != null) {
			SEEN.put(id, stack.copy());
		}
	}

	private static final String MISSING = "";
	private static int nbtTick = Integer.MIN_VALUE;
	private static final Map<ItemStack, String> UUIDS = new IdentityHashMap<>();
	private static final Map<ItemStack, String> SKYBLOCK_IDS = new IdentityHashMap<>();

	private static void rotateNbtCache() {
		Minecraft client = Minecraft.getInstance();
		int tick = client.player == null ? -2 : client.player.tickCount;
		if (tick == nbtTick) {
			return;
		}
		nbtTick = tick;
		UUIDS.clear();
		SKYBLOCK_IDS.clear();
	}

	public static String idOf(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return "";
		}
		String skyblock = skyblockId(stack);
		return skyblock != null ? "sb:" + skyblock : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
	}

	public static String uuidOf(ItemStack stack) {
		return cached(UUIDS, stack, ItemIds::readUuid);
	}

	public static String skyblockId(ItemStack stack) {
		return cached(SKYBLOCK_IDS, stack, ItemIds::readId);
	}

	/** What {@code read} finds in the item's data, or null; remembered for the rest of the tick. */
	private static String cached(Map<ItemStack, String> cache, ItemStack stack, Function<CompoundTag, String> read) {
		if (stack == null || stack.isEmpty()) {
			return null;
		}
		rotateNbtCache();
		String cached = cache.get(stack);
		if (cached != null) {
			return cached.isEmpty() ? null : cached;
		}
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		String value = null;
		if (data != null && !data.isEmpty()) {
			CompoundTag tag = data.copyTag();
			value = read.apply(tag);
			if (value == null) {
				value = read.apply(tag.getCompoundOrEmpty("ExtraAttributes"));
			}
			if (value == null) {
				value = read.apply(tag.getCompoundOrEmpty("PublicBukkitValues"));
			}
		}
		cache.put(stack, value == null ? MISSING : value);
		return value;
	}

	public static Preview resolve(String query) {
		String raw = query == null ? "" : query.trim();
		if (raw.isEmpty()) {
			return Preview.empty();
		}
		String lower = raw.toLowerCase(Locale.ROOT);
		if (lower.startsWith("sb:") || lower.startsWith("skyblock:")) {
			return skyblock(raw.substring(lower.startsWith("sb:") ? 3 : 9));
		}
		if (looksLikeSkyblockId(raw) && SkyblockItems.has(raw)) {
			return skyblock(raw);
		}
		if (!lower.startsWith("minecraft:")) {
			SkyblockItems.Entry named = SkyblockItems.match(raw);
			if (named != null) {
				return skyblock(named.id());
			}
		}
		return vanilla(raw);
	}

	public static List<String> suggest(String query, int limit) {
		String raw = query == null ? "" : query.trim();
		if (raw.isEmpty()) {
			return List.of();
		}
		String lower = raw.toLowerCase(Locale.ROOT);
		if (lower.startsWith("sb:") || lower.startsWith("skyblock:")) {
			return suggestSkyblock(raw.substring(lower.startsWith("sb:") ? 3 : 9), limit);
		}
		boolean vanilla = lower.startsWith("minecraft:");
		List<String> out = vanilla || raw.length() < 2 ? new ArrayList<>() : suggestSkyblock(raw, limit);
		String path = vanilla ? lower.substring(10) : lower;
		if (path.length() >= 2) {
			BuiltInRegistries.ITEM.keySet().stream()
				.filter(id -> id.getPath().startsWith(path))
				.map(Identifier::toString)
				.filter(id -> !id.equals("minecraft:air"))
				.sorted()
				.limit(limit - out.size())
				.forEach(out::add);
		}
		return out;
	}

	private static List<String> suggestSkyblock(String prefix, int limit) {
		List<String> out = new ArrayList<>();
		for (String id : SkyblockItems.suggest(prefix, limit)) {
			out.add("sb:" + id);
		}
		return out;
	}

	private static Preview vanilla(String raw) {
		String path = raw.toLowerCase(Locale.ROOT);
		if (path.startsWith("minecraft:")) {
			path = path.substring(10);
		}
		path = path.replace(' ', '_');
		if (path.isEmpty() || path.equals("air")) {
			return Preview.empty();
		}
		Identifier id = Identifier.tryBuild("minecraft", path);
		if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
			return Preview.unknown("minecraft:" + path);
		}
		try {
			ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(id));
			return new Preview(stack, id.toString(), Kind.VANILLA, stack.getHoverName().getString());
		} catch (RuntimeException exception) {
			return Preview.unknown(id.toString());
		}
	}

	private static Preview skyblock(String raw) {
		String id = raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
		if (id.isEmpty()) {
			return Preview.unknown("sb:");
		}
		String canonical = "sb:" + id;
		ItemStack seen = SEEN.get(id);
		if (seen != null && !seen.isEmpty()) {
			return new Preview(seen.copy(), canonical, Kind.SKYBLOCK, seen.getHoverName().getString());
		}
		SkyblockItems.Entry entry = SkyblockItems.get(id);
		ItemStack catalog = entry == null ? ItemStack.EMPTY : fromCatalog(entry);
		return catalog.isEmpty() ? Preview.unknown(canonical) : new Preview(catalog, canonical, Kind.SKYBLOCK, entry.name());
	}

	/** The item as it looks in game, from the built-in item list; empty when that can't be built. */
	public static ItemStack catalogStack(SkyblockItems.Entry entry) {
		return fromCatalog(entry);
	}

	private static ItemStack fromCatalog(SkyblockItems.Entry entry) {
		try {
			Identifier itemId = entry.item();
			ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(
				BuiltInRegistries.ITEM.containsKey(itemId) ? itemId : Identifier.withDefaultNamespace("paper")));
			CompoundTag tag = new CompoundTag();
			tag.putString("id", entry.id());
			stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
			stack.set(DataComponents.CUSTOM_NAME, Component.literal(entry.name()).withStyle(tierColor(entry.rarity())));
			Rarity rarity = vanillaRarity(entry.rarity());
			if (rarity != Rarity.COMMON) {
				stack.set(DataComponents.RARITY, rarity);
			}
			if (entry.dyeRgb() >= 0) {
				stack.set(DataComponents.DYED_COLOR, new DyedItemColor(entry.dyeRgb()));
			}
			if (entry.model() != null && ("minecraft".equals(entry.model().getNamespace()) || SkyblockLocation.onHypixel)) {
				stack.set(DataComponents.ITEM_MODEL, entry.model());
			}
			if (entry.skinHash() != null && !entry.skinHash().isBlank()) {
				applySkull(stack, entry.id(), entry.skinHash());
			}
			return stack;
		} catch (RuntimeException exception) {
			return ItemStack.EMPTY;
		}
	}

	public static ItemStack skull(String id, String hash) {
		if (hash == null || hash.isBlank()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
		applySkull(stack, id == null ? hash : id, hash);
		return stack;
	}

	private static void applySkull(ItemStack stack, String id, String hash) {
		String json = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + hash + "\"}}}";
		String value = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
		PropertyMap properties = new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", value)));
		UUID uuid = UUID.nameUUIDFromBytes(("sb:" + id).getBytes(StandardCharsets.UTF_8));
		GameProfile profile = new GameProfile(uuid, "Stray", properties);
		stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(profile));
	}

	private static ChatFormatting tierColor(String rarity) {
		return switch (rarity == null ? "" : rarity.toUpperCase(Locale.ROOT)) {
			case "UNCOMMON" -> ChatFormatting.GREEN;
			case "RARE" -> ChatFormatting.BLUE;
			case "EPIC" -> ChatFormatting.DARK_PURPLE;
			case "LEGENDARY" -> ChatFormatting.GOLD;
			case "MYTHIC" -> ChatFormatting.LIGHT_PURPLE;
			case "DIVINE" -> ChatFormatting.AQUA;
			case "SPECIAL", "VERY_SPECIAL" -> ChatFormatting.RED;
			case "ULTIMATE" -> ChatFormatting.DARK_RED;
			default -> ChatFormatting.WHITE;
		};
	}

	private static Rarity vanillaRarity(String rarity) {
		return switch (rarity == null ? "" : rarity.toUpperCase(Locale.ROOT)) {
			case "UNCOMMON" -> Rarity.UNCOMMON;
			case "RARE" -> Rarity.RARE;
			case "EPIC", "LEGENDARY", "MYTHIC", "DIVINE", "SPECIAL", "VERY_SPECIAL", "ULTIMATE" -> Rarity.EPIC;
			default -> Rarity.COMMON;
		};
	}

	private static boolean looksLikeSkyblockId(String raw) {
		int letters = 0;
		int upper = 0;
		for (int i = 0; i < raw.length(); i++) {
			char c = raw.charAt(i);
			if (c >= 'A' && c <= 'Z') {
				letters++;
				upper++;
			} else if (c >= 'a' && c <= 'z') {
				letters++;
			} else if (c != '_' && c != '-' && (c < '0' || c > '9')) {
				return false;
			}
		}
		return letters > 0 && upper * 2 >= letters;
	}

	private static String readId(CompoundTag tag) {
		String id = tag.getStringOr("id", "");
		return id.isBlank() ? null : id.trim().toUpperCase(Locale.ROOT);
	}

	private static String readUuid(CompoundTag tag) {
		for (String key : new String[]{"uuid", "UUID", "uid"}) {
			String value = tag.getStringOr(key, "");
			if (!value.isBlank()) {
				return value.trim();
			}
		}
		return null;
	}
}
