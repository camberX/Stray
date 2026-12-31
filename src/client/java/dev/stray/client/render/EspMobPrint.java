package dev.stray.client.render;

import dev.stray.client.item.ItemIds;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * After {@code /vm esp} sees one named mob, remember its type and armor so
 * other copies can glow at render distance before their hologram appears.
 * Samples stay in memory for the current world only.
 */
public final class EspMobPrint {
	private static final EquipmentSlot[] SLOTS = {
		EquipmentSlot.HEAD,
		EquipmentSlot.CHEST,
		EquipmentSlot.LEGS,
		EquipmentSlot.FEET,
		EquipmentSlot.MAINHAND,
		EquipmentSlot.OFFHAND
	};
	private static final int MAX_PER_NEEDLE = 8;
	private static final int MAX_TOTAL = 64;
	private static final List<Saved> samples = new CopyOnWriteArrayList<>();

	/** How a named mob looks: its type and what it wears, slot by slot. */
	private record Saved(String needle, String type, boolean baby, List<String> gear) {
	}

	private EspMobPrint() {
	}

	public static void clear() {
		samples.clear();
	}

	public static void learn(String needle, LivingEntity entity) {
		Saved sample = capture(needle, entity);
		if (sample == null || samples.contains(sample)) {
			return;
		}
		List<Saved> next = new ArrayList<>();
		int forNeedle = 0;
		for (Saved existing : samples) {
			if (!needle.equals(existing.needle) || ++forNeedle < MAX_PER_NEEDLE) {
				next.add(existing);
			}
		}
		next.add(sample);
		while (next.size() > MAX_TOTAL) {
			next.remove(0);
		}
		samples.clear();
		samples.addAll(next);
	}

	public static boolean matches(String needle, LivingEntity entity) {
		return !samples.isEmpty() && samples.contains(capture(needle, entity));
	}

	public static void drop(String needle) {
		samples.removeIf(sample -> sample.needle.equals(needle));
	}

	public static void forget(String needle, LivingEntity entity) {
		if (!samples.isEmpty()) {
			Saved look = capture(needle, entity);
			samples.removeIf(sample -> sample.equals(look));
		}
	}

	public static int learned(String needle) {
		int n = 0;
		for (Saved sample : samples) {
			if (needle.equals(sample.needle)) {
				n++;
			}
		}
		return n;
	}

	private static Saved capture(String needle, LivingEntity entity) {
		if (needle == null || needle.isBlank() || entity == null) {
			return null;
		}
		Identifier type = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
		if (type == null || entity.getType() == EntityTypes.PLAYER) {
			return null;
		}
		List<String> gear = new ArrayList<>();
		for (EquipmentSlot slot : SLOTS) {
			gear.add(gearOf(entity.getItemBySlot(slot)));
		}
		return new Saved(needle.toLowerCase(Locale.ROOT).trim(), type.toString(), entity.isBaby(), gear);
	}

	private static String gearOf(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return "";
		}
		String skyblock = ItemIds.skyblockId(stack);
		Identifier item = BuiltInRegistries.ITEM.getKey(stack.getItem());
		String id = skyblock != null ? "sb:" + skyblock : item == null ? "unknown" : item.toString();
		DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);
		if (dyed != null) {
			id += "#" + Integer.toHexString(dyed.rgb() & 0xFFFFFF);
		}
		Identifier model = stack.get(DataComponents.ITEM_MODEL);
		if (model != null) {
			id += "@" + model;
		}
		return id.toLowerCase(Locale.ROOT);
	}
}
