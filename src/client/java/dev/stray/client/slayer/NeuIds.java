package dev.stray.client.slayer;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.client.item.ItemIds;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.List;
import java.util.Locale;

/**
 * NEU-style internal names ("SMITE;6", "ZOMBIE_SLAYER_RUNE;1", "GHOUL;3"), which the slayer drop
 * lists, RNG meter scores and price lists use, from a SkyBlock item.
 */
public final class NeuIds {
	private static final List<String> RARITIES = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC");

	private NeuIds() {
	}

	public static String of(ItemStack stack) {
		String id = ItemIds.skyblockId(stack);
		if (id == null) {
			return null;
		}
		id = id.toUpperCase(Locale.ROOT);
		CompoundTag tag = extra(stack);
		if (tag == null) {
			return id;
		}
		String found = switch (id) {
			case "ENCHANTED_BOOK" -> only(tag, "enchantments", "%s;%d");
			case "RUNE", "UNIQUE_RUNE" -> only(tag, "runes", "%s_RUNE;%d");
			case "ATTRIBUTE_SHARD" -> only(tag, "attributes", "ATTRIBUTE_SHARD_%s;1");
			case "PET" -> pet(tag.getStringOr("petInfo", ""));
			default -> null;
		};
		return found == null ? id : found;
	}

	/** The name and level of the one entry in a list of enchantments, runes or attributes; null when there are more or none. */
	private static String only(CompoundTag tag, String list, String format) {
		CompoundTag entries = tag.getCompoundOrEmpty(list);
		if (entries.size() != 1) {
			return null;
		}
		String key = entries.keySet().iterator().next();
		return String.format(Locale.ROOT, format, key.toUpperCase(Locale.ROOT), entries.getIntOr(key, 1));
	}

	private static String pet(String info) {
		try {
			JsonObject pet = JsonParser.parseString(info).getAsJsonObject();
			int tier = RARITIES.indexOf(pet.get("tier").getAsString().toUpperCase(Locale.ROOT));
			return pet.get("type").getAsString().toUpperCase(Locale.ROOT) + ";" + Math.max(0, tier);
		} catch (RuntimeException ignored) {
			return null;
		}
	}

	private static CompoundTag extra(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || data.isEmpty()) {
			return null;
		}
		CompoundTag tag = data.copyTag();
		CompoundTag nested = tag.getCompoundOrEmpty("ExtraAttributes");
		return nested.isEmpty() ? tag : nested;
	}

	/** The enchantment level on an item (0 when absent), e.g. "champion". */
	public static int enchant(ItemStack stack, String name) {
		if (stack == null || stack.isEmpty()) {
			return 0;
		}
		CompoundTag tag = extra(stack);
		return tag == null ? 0 : tag.getCompoundOrEmpty("enchantments").getIntOr(name, 0);
	}
}
