package dev.stray.client.farming;

import com.mojang.authlib.properties.Property;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Garden pest ESP using Skyblocker's armor-stand pest-head textures.
 * Tracers draw only while a held item's lore contains {@code VACUUM}.
 */
public final class PestEsp {
	private static final double RANGE_SQ = 96.0 * 96.0;
	/** Head and tail stands of one worm sit within this gap. */
	private static final double EARTHWORM_LINK = 1.5;
	private static final String EARTHWORM = "Earthworm";
	private static List<Mark> view = List.of();

	private PestEsp() {
	}

	public record Mark(AABB box, Vec3 center, String name) {
	}

	public static void tick(Minecraft client) {
		if (!active() || client.player == null || client.level == null) {
			view = List.of();
			return;
		}
		Vec3 camera = client.gameRenderer.mainCamera().position();
		List<Mark> next = new ArrayList<>();
		List<AABB> worms = new ArrayList<>();
		for (Entity entity : client.level.entitiesForRendering()) {
			if (!(entity instanceof ArmorStand stand) || entity.distanceToSqr(camera) > RANGE_SQ) {
				continue;
			}
			String name = pestName(stand);
			if (name.isEmpty()) {
				continue;
			}
			AABB box = stand.getBoundingBox();
			if (box.getXsize() < 0.35 || box.getYsize() < 0.35) {
				box = box.inflate(0.22);
			}
			if (EARTHWORM.equals(name)) {
				worms.add(box);
			} else {
				next.add(new Mark(box, box.getCenter(), name));
			}
		}
		next.addAll(mergeEarthworms(worms));
		view = List.copyOf(next);
	}

	public static void reset() {
		view = List.of();
	}

	public static boolean active() {
		return StrayConfig.get().pestEspEnabled && SkyblockLocation.inGarden();
	}

	public static List<Mark> snapshot() {
		return view;
	}

	/** Pest armor stand within range. Does not require the Pest ESP toggle. */
	public static boolean nearby(Minecraft client) {
		if (client.player == null || client.level == null) {
			return false;
		}
		Vec3 at = client.player.position();
		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof ArmorStand stand && stand.distanceToSqr(at) <= RANGE_SQ && !pestName(stand).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	/** One box and one name per worm. Head and tail are separate armor stands. */
	private static List<Mark> mergeEarthworms(List<AABB> parts) {
		List<Mark> marks = new ArrayList<>();
		while (!parts.isEmpty()) {
			AABB box = parts.removeFirst();
			for (int i = 0; i < parts.size(); i++) {
				if (box.inflate(EARTHWORM_LINK).intersects(parts.get(i))) {
					// The bigger box may now reach parts it missed before
					box = box.minmax(parts.remove(i));
					i = -1;
				}
			}
			marks.add(new Mark(box, box.getCenter(), EARTHWORM));
		}
		return marks;
	}

	public static boolean holdingVacuum(LocalPlayer player) {
		return player != null && (isVacuum(player.getMainHandItem()) || isVacuum(player.getOffhandItem()));
	}

	private static String pestName(ArmorStand stand) {
		String texture = headTexture(stand.getItemBySlot(EquipmentSlot.HEAD));
		return texture.isEmpty() ? "" : PestHeads.NAMES.getOrDefault(textureHash(texture), "");
	}

	private static boolean isVacuum(ItemStack stack) {
		return FarmingHud.loreContains(stack, "vacuum");
	}

	public static String headTexture(ItemStack stack) {
		if (stack == null || stack.isEmpty() || !stack.is(Items.PLAYER_HEAD)) {
			return "";
		}
		ResolvableProfile profile = stack.get(DataComponents.PROFILE);
		if (profile == null) {
			return "";
		}
		for (Property property : profile.partialProfile().properties().get("textures")) {
			String value = property.value();
			if (value != null && !value.isEmpty()) {
				return value;
			}
		}
		return "";
	}

	public static String textureHash(String texture) {
		try {
			String json = new String(Base64.getDecoder().decode(texture), StandardCharsets.UTF_8);
			int at = json.indexOf("/texture/");
			if (at < 0) {
				return "";
			}
			int start = at + "/texture/".length();
			int end = start;
			while (end < json.length() && json.charAt(end) != '"' && json.charAt(end) != '\\'
				&& !Character.isWhitespace(json.charAt(end))) {
				end++;
			}
			return json.substring(start, end);
		} catch (IllegalArgumentException ignored) {
			return "";
		}
	}
}
