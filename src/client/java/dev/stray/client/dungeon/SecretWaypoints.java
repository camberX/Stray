package dev.stray.client.dungeon;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.map.RoomData;
import dev.stray.client.dungeon.map.RoomState;
import dev.stray.client.dungeon.map.Rooms;
import dev.stray.client.dungeon.map.Scanner;
import dev.stray.client.dungeon.map.UniqueRoom;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.render.GlowBox;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Boxes on the secrets of the room you stand in that you have not taken yet. The spots come with
 * NoammAddons' room list and what counts as taken follows its Secret Waypoints (used with
 * noamm's permission). Visual only.
 */
public final class SecretWaypoints {
	public enum Type {
		CHEST("Chests", "chest", "secretColorChest", "secretBlurChest"),
		ITEM("Items", "item", "secretColorItem", "secretBlurItem"),
		BAT("Bats", "bat", "secretColorBat", "secretBlurBat"),
		ESSENCE("Wither essence", "wither", "secretColorEssence", "secretBlurEssence"),
		KEY("Redstone keys", "redstoneKey", "secretColorKey", "secretBlurKey"),
		LEVER("Levers", "lever", "secretColorLever", "secretBlurLever");

		public final String label;
		/** Its name in the room list. */
		public final String json;
		/** The config field with its colour. */
		public final String color;
		/** The config field with the colour of its blur. */
		public final String blur;

		Type(String label, String json, String color, String blur) {
			this.label = label;
			this.json = json;
			this.color = color;
			this.blur = blur;
		}

		public boolean on() {
			return (StrayConfig.get().secretWaypointTypes & 1 << ordinal()) != 0;
		}
	}

	public record Spot(Type type, BlockPos pos) {
	}

	private static final Set<String> ITEMS = Set.of(
		"Health Potion VIII Splash Potion", "Healing Potion 8 Splash Potion", "Healing Potion VIII Splash Potion",
		"Healing VIII Splash Potion", "Healing 8 Splash Potion", "Decoy", "Inflatable Jerry", "Spirit Leap", "Trap",
		"Training Weights", "Defuse Kit", "Dungeon Chest Key", "Treasure Talisman", "Revive Stone",
		"Architect's First Draft", "Secret Dye", "Candycomb"
	);
	private static final double ITEM_REACH = 25;
	private static final double BAT_REACH = 144;

	private static DungeonRooms.Room room;
	private static List<Spot> spots = List.of();
	/** Taken this run, in the world. */
	private static final Set<BlockPos> TAKEN = new HashSet<>();

	private SecretWaypoints() {
	}

	public static void init() {
		GlowBox.register(SecretWaypoints::boxes);
	}

	public static void reset() {
		room = null;
		spots = List.of();
		TAKEN.clear();
	}

	private static boolean active() {
		return StrayConfig.get().secretWaypoints && SkyblockLocation.inDungeon && !SkyblockLocation.inBoss;
	}

	public static void tick(Minecraft client) {
		if (!active()) {
			room = null;
			spots = List.of();
			return;
		}
		DungeonRooms.update(client);
		DungeonRooms.Room now = DungeonRooms.current();
		if (now == null || !now.rotated() || now.equals(room)) {
			return;
		}
		room = now;
		spots = spots(now);
	}

	/** The room's secrets in the world. */
	public static List<Spot> spots(DungeonRooms.Room room) {
		RoomData data = Rooms.byName(room.name());
		List<Spot> out = new ArrayList<>();
		if (data != null) {
			for (Type type : Type.values()) {
				for (BlockPos pos : data.secretCoords().getOrDefault(type.json, List.of())) {
					out.add(new Spot(type, room.toWorld(pos)));
				}
			}
		}
		return out;
	}

	private static void boxes(List<GlowBox.Box> out) {
		Minecraft client = Minecraft.getInstance();
		if (spots.isEmpty() || !active() || client.player == null || client.level == null) {
			return;
		}
		// Between rooms the old one's spots stay out of view.
		UniqueRoom in = Scanner.roomAt(client.player.getX(), client.player.getZ());
		if (in == null || !in.name.equals(room.name()) || in.mainRoom.state() == RoomState.GREEN) {
			return;
		}
		for (Spot spot : spots) {
			if (!spot.type.on() || TAKEN.contains(spot.pos)
				|| spot.type == Type.KEY && !client.level.getBlockState(spot.pos).is(Blocks.PLAYER_HEAD)) {
				continue;
			}
			out.add(box(spot));
		}
	}

	/** The secret's own shape: the block there, or about the size of the item or bat. */
	private static AABB shape(Spot spot) {
		Minecraft client = Minecraft.getInstance();
		if (spot.type == Type.ITEM || spot.type == Type.BAT) {
			double half = 0.25;
			double height = spot.type == Type.ITEM ? 0.5 : 0.9;
			return new AABB(spot.pos.getX() + 0.5 - half, spot.pos.getY(), spot.pos.getZ() + 0.5 - half,
				spot.pos.getX() + 0.5 + half, spot.pos.getY() + height, spot.pos.getZ() + 0.5 + half);
		}
		if (client.level != null) {
			VoxelShape shape = client.level.getBlockState(spot.pos).getShape(client.level, spot.pos);
			if (!shape.isEmpty()) {
				return shape.bounds().move(spot.pos);
			}
		}
		return new AABB(spot.pos);
	}

	public static GlowBox.Box box(Spot spot) {
		StrayConfig config = StrayConfig.get();
		int color = config.argbField(spot.type.color);
		int tint = config.argbField(spot.type.blur);
		return new GlowBox.Box(shape(spot), color, tint, GlowBox.strength(tint, config.secretWaypointTint),
			config.secretWaypointBlur, config.secretWaypointHaze, config.secretWaypointWidth, config.secretWaypointThroughWalls);
	}

	/** You used the block at {@code pos}. */
	public static void onUse(BlockPos pos) {
		if (!active()) {
			return;
		}
		for (Spot spot : spots) {
			if (spot.type != Type.ITEM && spot.type != Type.BAT && spot.pos.equals(pos)) {
				TAKEN.add(spot.pos);
			}
		}
	}

	public static void onSound(SoundEvent sound, double x, double y, double z) {
		if (active() && sound == SoundEvents.BAT_DEATH) {
			takeNearest(Type.BAT, BlockPos.containing(x, y, z), BAT_REACH);
		}
	}

	/** An item entity was picked up or removed. */
	public static void onItemGone(int id) {
		Minecraft client = Minecraft.getInstance();
		if (!active() || client.level == null || client.player == null || !(client.level.getEntity(id) instanceof ItemEntity item)
			|| item.distanceToSqr(client.player) > 36 || !ITEMS.contains(Text.strip(item.getItem().getHoverName().getString()))) {
			return;
		}
		takeNearest(Type.ITEM, item.blockPosition(), ITEM_REACH);
	}

	private static void takeNearest(Type type, BlockPos at, double reach) {
		BlockPos best = null;
		for (Spot spot : spots) {
			double dist = spot.pos.distSqr(at);
			if (spot.type == type && dist <= reach && !TAKEN.contains(spot.pos)) {
				best = spot.pos;
				reach = dist;
			}
		}
		if (best != null) {
			TAKEN.add(best);
		}
	}
}
